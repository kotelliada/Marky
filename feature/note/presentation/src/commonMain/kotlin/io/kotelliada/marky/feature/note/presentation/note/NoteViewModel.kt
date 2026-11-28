package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.kotelliada.marky.core.domain.file.ExportedNote
import io.kotelliada.marky.core.domain.file.NoteFileCodec
import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.domain.note.NoteRepository
import io.kotelliada.marky.core.domain.util.DataError
import io.kotelliada.marky.core.domain.util.Result
import io.kotelliada.marky.core.filepicker.SaveFileResult
import io.kotelliada.marky.core.markdown.MarkdownDocument
import io.kotelliada.marky.core.markdown.MarkdownFormatting
import io.kotelliada.marky.core.markdown.MarkdownTasks
import io.kotelliada.marky.core.presentation.time.timeSince
import io.kotelliada.marky.core.presentation.util.ApplicationScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * One note, read and written in place. Changes save automatically [AUTOSAVE_DELAY] after the last
 * keystroke, and the last change still saves when the screen closes (on [applicationScope]).
 */
class NoteViewModel(
    private val noteId: Long,
    isNew: Boolean,
    private val noteRepository: NoteRepository,
    private val noteFileCodec: NoteFileCodec,
    private val clock: Clock,
    private val timeZone: TimeZone,
    private val applicationScope: ApplicationScope,
) : ViewModel() {

    private val _state = MutableStateFlow(NoteState(isNew = isNew, mode = if (isNew) NoteMode.Edit else NoteMode.Preview))
    private val editedAt = MutableStateFlow<Instant?>(null)

    private val minuteTicks: Flow<Instant> = flow {
        while (true) {
            emit(clock.now())
            delay(1.minutes)
        }
    }

    /** The note meta's "Edited 3 min ago" moves on once a minute while the note is shown. */
    val state: StateFlow<NoteState> =
        combine(_state, editedAt, minuteTicks) { state, edited, _ ->
            state.copy(editedAt = edited?.let { timeSince(it, clock.now(), timeZone) })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), _state.value)

    // Buffered: sending must never hold up reading the note while the screen isn't collecting.
    private val _events = Channel<NoteEvent>(Channel.BUFFERED)
    val events: Flow<NoteEvent> = _events.receiveAsFlow()

    private var saveJob: Job? = null

    /** The title or body changed since the last save that went through. */
    private var hasUnsavedChanges = false

    /** A failed save shows one message until a save succeeds again, not one per keystroke. */
    private var saveFailureShown = false

    /** Set once deleting starts: nothing is saved any more and the missing note is expected. */
    private var isDeleting = false
    private var lastExport: ExportedNote? = null

    init {
        viewModelScope.launch {
            noteRepository.observeNote(noteId).collect { note ->
                if (note == null) {
                    if (!isDeleting) _events.send(NoteEvent.NoteMissing)
                } else {
                    onNoteRead(note)
                }
            }
        }
    }

    fun onAction(action: NoteAction) {
        if (!_state.value.isLoaded) return
        when (action) {
            is NoteAction.OnTitleChange -> changeTitle(action.title)
            is NoteAction.OnBodyChange -> changeBody(action.value)
            is NoteAction.OnTitleFocusChange -> _state.update { it.copy(isTitleFocused = action.isFocused) }
            is NoteAction.OnModeChange -> setMode(action.mode)
            NoteAction.OnToggleMode -> setMode(if (_state.value.mode == NoteMode.Edit) NoteMode.Preview else NoteMode.Edit)
            is NoteAction.OnToolClick -> applyFormat(action.format)
            is NoteAction.OnTaskToggle -> toggleTask(action.checkboxOffset)
            NoteAction.OnPinClick -> togglePin()
            NoteAction.OnMenuClick -> _state.update { it.copy(isMenuOpen = !it.isMenuOpen) }
            NoteAction.OnMenuDismiss -> _state.update { it.copy(isMenuOpen = false) }
            is NoteAction.OnExportClick -> export(action.untitled)
            is NoteAction.OnExportResult -> onExportResult(action.result)
            NoteAction.OnDeleteClick -> _state.update { it.copy(isMenuOpen = false, isDeleteDialogVisible = true) }
            NoteAction.OnDeleteDismiss -> _state.update { it.copy(isDeleteDialogVisible = false) }
            NoteAction.OnDeleteConfirm -> delete()
        }
    }

    /** The first read fills the editor; later reads (after saving, pinning) only refresh what was saved. */
    private fun onNoteRead(note: Note) {
        editedAt.value = note.editedAt
        _state.update { state ->
            val refreshed = state.copy(isPinned = note.pinned, wordCount = countWords(note.plainText))
            if (state.isLoaded) {
                refreshed
            } else {
                val body = TextFieldValue(note.body, TextRange(note.body.length))
                refreshed.copy(
                    isLoaded = true,
                    title = note.title,
                    body = body,
                    blocks = if (state.mode == NoteMode.Preview) MarkdownDocument.parse(note.body) else emptyList(),
                    activeFormats = if (state.mode == NoteMode.Edit) activeFormats(body) else emptySet(),
                )
            }
        }
    }

    private fun changeTitle(title: String) {
        // The title is one line: pasted line breaks become spaces.
        val singleLine = title.replace(LineBreaks, " ")
        if (singleLine == _state.value.title) return
        _state.update { it.copy(title = singleLine) }
        scheduleSave()
    }

    private fun changeBody(value: TextFieldValue) {
        val textChanged = value.text != _state.value.body.text
        _state.update { it.copy(body = value, activeFormats = activeFormats(value)) }
        if (textChanged) scheduleSave()
    }

    private fun setMode(mode: NoteMode) {
        _state.update { state ->
            state.copy(
                mode = mode,
                isMenuOpen = false,
                blocks = if (mode == NoteMode.Preview) MarkdownDocument.parse(state.body.text) else emptyList(),
                activeFormats = if (mode == NoteMode.Edit) activeFormats(state.body) else emptySet(),
            )
        }
    }

    private fun applyFormat(format: io.kotelliada.marky.core.markdown.MarkdownFormat) {
        val state = _state.value
        if (state.mode != NoteMode.Edit || !state.isToolbarEnabled) return
        val selection = state.body.selection
        val result = MarkdownFormatting.apply(format, state.body.text, selection.start, selection.end)
        changeBody(TextFieldValue(result.text, TextRange(result.selectionStart, result.selectionEnd)))
    }

    private fun toggleTask(checkboxOffset: Int) {
        val state = _state.value
        val toggled = MarkdownTasks.toggle(state.body.text, checkboxOffset)
        if (toggled == state.body.text) return
        // Toggling swaps one character, so the selection stays valid.
        _state.update { it.copy(body = it.body.copy(text = toggled), blocks = MarkdownDocument.parse(toggled)) }
        scheduleSave()
    }

    private fun togglePin() {
        val pin = !_state.value.isPinned
        _state.update { it.copy(isPinned = pin, isMenuOpen = false) }
        viewModelScope.launch {
            val result = noteRepository.setPinned(noteId, pin)
            if (result is Result.Error) {
                _state.update { it.copy(isPinned = !pin) }
                _events.send(NoteEvent.ShowMessage(NoteMessage.PinFailed(_state.value.title, wasPinning = pin)))
            }
        }
    }

    private fun export(untitled: String) {
        val state = _state.value
        _state.update { it.copy(isMenuOpen = false) }
        val file = noteFileCodec.encode(state.title, state.body.text, untitled)
        lastExport = file
        viewModelScope.launch { _events.send(NoteEvent.SaveFile(file)) }
    }

    private fun onExportResult(result: SaveFileResult) {
        val message = when (result) {
            is SaveFileResult.Saved -> NoteMessage.Exported(result.name)
            SaveFileResult.Failed -> NoteMessage.ExportFailed(lastExport?.fileName.orEmpty())
            SaveFileResult.Cancelled -> return
        }
        viewModelScope.launch { _events.send(NoteEvent.ShowMessage(message)) }
    }

    private fun delete() {
        _state.update { it.copy(isDeleteDialogVisible = false) }
        isDeleting = true
        saveJob?.cancel()
        viewModelScope.launch {
            when (val result = noteRepository.deleteNote(noteId)) {
                is Result.Success -> _events.send(NoteEvent.NoteDeleted)
                is Result.Error -> if (result.error == DataError.Local.NOT_FOUND) {
                    _events.send(NoteEvent.NoteDeleted)
                } else {
                    isDeleting = false
                    if (hasUnsavedChanges) scheduleSave()
                    _events.send(NoteEvent.ShowMessage(NoteMessage.DeleteFailed(_state.value.title)))
                }
            }
        }
    }

    private fun scheduleSave() {
        hasUnsavedChanges = true
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(AUTOSAVE_DELAY)
            save()
        }
    }

    private suspend fun save() {
        if (isDeleting || !hasUnsavedChanges) return
        val state = _state.value
        hasUnsavedChanges = false
        when (val result = noteRepository.updateNote(noteId, state.title, state.body.text)) {
            is Result.Success -> saveFailureShown = false
            is Result.Error -> {
                // A note deleted elsewhere is reported by observeNote; there is nothing to save to.
                if (result.error == DataError.Local.NOT_FOUND) return
                hasUnsavedChanges = true
                if (!saveFailureShown) {
                    saveFailureShown = true
                    val deviceFull = result.error == DataError.Local.DISK_FULL
                    _events.send(NoteEvent.ShowMessage(NoteMessage.SaveFailed(state.title, deviceFull)))
                }
            }
        }
    }

    override fun onCleared() {
        saveJob?.cancel()
        if (hasUnsavedChanges && !isDeleting) {
            val state = _state.value
            applicationScope.launch { noteRepository.updateNote(noteId, state.title, state.body.text) }
        }
    }

    private fun activeFormats(value: TextFieldValue) =
        MarkdownFormatting.activeFormats(value.text, value.selection.start, value.selection.end)

    companion object {
        val AUTOSAVE_DELAY = 500.milliseconds
        private val LineBreaks = Regex("[\\r\\n]+")

        internal fun countWords(plainText: String): Int = plainText.split(Whitespace).count { it.isNotEmpty() }
        private val Whitespace = Regex("\\s+")
    }
}
