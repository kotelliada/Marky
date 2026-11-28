package io.kotelliada.marky.feature.notes.presentation.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.kotelliada.marky.core.domain.note.NoteRepository
import io.kotelliada.marky.core.domain.util.onSuccess
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class NotesListViewModel(
    private val noteRepository: NoteRepository,
    private val clock: Clock,
    private val timeZone: TimeZone,
) : ViewModel() {

    private val _events = Channel<NotesListEvent>()
    val events: Flow<NotesListEvent> = _events.receiveAsFlow()

    /** Time labels ("3m", "Yesterday") move on once a minute while the list is shown. */
    private val minuteTicks: Flow<Instant> = flow {
        while (true) {
            emit(clock.now())
            delay(1.minutes)
        }
    }

    val state: StateFlow<NotesListState> =
        combine(noteRepository.observeNotes(), minuteTicks) { notes, _ ->
            val now = clock.now()
            val rows = notes.map { it.toNoteRowUi(now, timeZone) }
            NotesListState(
                isLoading = false,
                pinned = rows.filter { it.isPinned },
                recent = rows.filterNot { it.isPinned },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesListState())

    private var isCreatingNote = false

    fun onAction(action: NotesListAction) {
        when (action) {
            NotesListAction.OnNewNoteClick -> createNote()
            NotesListAction.OnImportClick -> Unit
        }
    }

    /** A double tap creates one note, not two. */
    private fun createNote() {
        if (isCreatingNote) return
        isCreatingNote = true
        viewModelScope.launch {
            try {
                noteRepository.createNote().onSuccess { id -> _events.send(NotesListEvent.NoteCreated(id)) }
            } finally {
                isCreatingNote = false
            }
        }
    }
}
