package io.kotelliada.marky.feature.notes.presentation.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.kotelliada.marky.core.designsystem.theme.MarkyMotion
import io.kotelliada.marky.core.domain.file.ImportedNote
import io.kotelliada.marky.core.domain.file.NoteFileCodec
import io.kotelliada.marky.core.domain.file.NoteImportError
import io.kotelliada.marky.core.domain.note.NoteRepository
import io.kotelliada.marky.core.domain.util.DataError
import io.kotelliada.marky.core.domain.util.Result
import io.kotelliada.marky.core.domain.util.onSuccess
import io.kotelliada.marky.core.filepicker.OpenFileResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class NotesListViewModel(
    private val noteRepository: NoteRepository,
    private val noteFileCodec: NoteFileCodec,
    private val clock: Clock,
    private val timeZone: TimeZone,
) : ViewModel() {

    // Buffered so a message waiting for the screen never stalls an import.
    private val _events = Channel<NotesListEvent>(Channel.BUFFERED)
    val events: Flow<NotesListEvent> = _events.receiveAsFlow()

    /** Time labels ("3m", "Yesterday") move on once a minute while the list is shown. */
    private val minuteTicks: Flow<Instant> = flow {
        while (true) {
            emit(clock.now())
            delay(1.minutes)
        }
    }

    private val justImportedId = MutableStateFlow<Long?>(null)

    val state: StateFlow<NotesListState> =
        combine(noteRepository.observeNotes(), minuteTicks, justImportedId) { notes, _, importedId ->
            val now = clock.now()
            val rows = notes.map { it.toNoteRowUi(now, timeZone).copy(isJustImported = it.id == importedId) }
            NotesListState(
                isLoading = false,
                pinned = rows.filter { it.isPinned },
                recent = rows.filterNot { it.isPinned },
                justImportedId = importedId,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesListState())

    private var isCreatingNote = false
    private var isImporting = false

    /** The last import that couldn't be saved, for Try again. */
    private var failedImport: PendingImport? = null
    private var highlightJob: Job? = null

    fun onAction(action: NotesListAction) {
        when (action) {
            NotesListAction.OnNewNoteClick -> createNote()
            NotesListAction.OnImportClick -> viewModelScope.launch { _events.send(NotesListEvent.LaunchImportPicker) }
            is NotesListAction.OnImportResult -> onImportResult(action.result)
            NotesListAction.OnRetryImport -> failedImport?.let(::import)
        }
    }

    /**
     * A double tap creates one note, not two. The note opens only once the list shows it: the
     * desktop sidebar moves a selection it can't find in the list to the first note.
     */
    private fun createNote() {
        if (isCreatingNote) return
        isCreatingNote = true
        clearHighlight()
        viewModelScope.launch {
            try {
                noteRepository.createNote().onSuccess { id ->
                    state.first { it.contains(id) }
                    _events.send(NotesListEvent.NoteCreated(id))
                }
            } finally {
                isCreatingNote = false
            }
        }
    }

    private fun onImportResult(result: OpenFileResult) {
        when (result) {
            OpenFileResult.Cancelled -> Unit
            is OpenFileResult.Unreadable -> fail(result.name, ImportFailure.UNREADABLE)
            is OpenFileResult.Picked -> when (val decoded = noteFileCodec.decode(result.name, result.bytes)) {
                is Result.Success -> import(PendingImport(result.name, decoded.data))
                is Result.Error -> fail(
                    result.name,
                    when (decoded.error) {
                        NoteImportError.NOT_MARKDOWN -> ImportFailure.NOT_MARKDOWN
                        NoteImportError.UNREADABLE -> ImportFailure.UNREADABLE
                    },
                )
            }
        }
    }

    /** One import at a time: a second result or Try again while saving is dropped. */
    private fun import(pending: PendingImport) {
        if (isImporting) return
        isImporting = true
        failedImport = null
        clearHighlight()
        viewModelScope.launch {
            try {
                when (val created = noteRepository.createNote(pending.note.title, pending.note.body)) {
                    is Result.Success -> highlight(created.data)
                    is Result.Error -> {
                        val reason = if (created.error == DataError.Local.DISK_FULL) {
                            ImportFailure.DEVICE_FULL
                        } else {
                            failedImport = pending
                            ImportFailure.STORAGE_FAILED
                        }
                        fail(pending.fileName, reason)
                    }
                }
            } finally {
                isImporting = false
            }
        }
    }

    /** The row highlights while the design's fade runs, then the list forgets it. */
    private fun highlight(noteId: Long) {
        justImportedId.value = noteId
        highlightJob = viewModelScope.launch {
            delay(MarkyMotion.ROW_HIGHLIGHT_MS.milliseconds)
            justImportedId.value = null
        }
    }

    private fun clearHighlight() {
        highlightJob?.cancel()
        justImportedId.value = null
    }

    private fun fail(fileName: String, reason: ImportFailure) {
        viewModelScope.launch {
            _events.send(NotesListEvent.ShowMessage(NotesListMessage.ImportFailed(fileName, reason)))
        }
    }

    private class PendingImport(val fileName: String, val note: ImportedNote)
}
