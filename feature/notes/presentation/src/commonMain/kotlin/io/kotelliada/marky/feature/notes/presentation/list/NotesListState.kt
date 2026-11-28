package io.kotelliada.marky.feature.notes.presentation.list

import androidx.compose.runtime.Stable
import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.presentation.time.TimeSince
import io.kotelliada.marky.core.presentation.time.timeSince
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** Phone: the notes list is the home screen. Sidebar: it sits next to the note pane (desktop). */
enum class NotesListLayout { Phone, Sidebar }

/**
 * @property isLoading true until the notes are first read, so the empty state doesn't flash.
 * @property pinned shown under "Pinned"; when empty there are no section labels at all.
 * @property recent every unpinned note, most recently edited first.
 */
@Stable
data class NotesListState(
    val isLoading: Boolean = true,
    val pinned: List<NoteRowUi> = emptyList(),
    val recent: List<NoteRowUi> = emptyList(),
) {
    val isEmpty: Boolean get() = !isLoading && pinned.isEmpty() && recent.isEmpty()

    /**
     * The note the sidebar should have selected given [selectedNoteId]: that note while it exists,
     * otherwise the first note in list order, or null when there are no notes.
     */
    fun resolveSelection(selectedNoteId: Long?): Long? {
        if (isLoading) return selectedNoteId
        val all = pinned + recent
        return all.firstOrNull { it.id == selectedNoteId }?.id ?: all.firstOrNull()?.id
    }
}

/**
 * One row: [preview] is the note's plain text, cut to what two lines can show.
 * An empty [title] or [preview] reads "Untitled" or "No text yet" in the row.
 */
data class NoteRowUi(
    val id: Long,
    val title: String,
    val preview: String,
    val timeSince: TimeSince,
    val isPinned: Boolean,
)

sealed interface NotesListAction {
    data object OnNewNoteClick : NotesListAction

    /** Importing comes later; the button is in place as designed. */
    data object OnImportClick : NotesListAction
}

sealed interface NotesListEvent {
    /** A new note was created; open it for writing. */
    data class NoteCreated(val noteId: Long) : NotesListEvent
}

/** Rows show at most two lines of preview; more text than this is never visible. */
internal const val PREVIEW_MAX_CHARS = 240

internal fun Note.toNoteRowUi(now: Instant, timeZone: TimeZone): NoteRowUi = NoteRowUi(
    id = id,
    title = title,
    preview = plainText.cutAt(PREVIEW_MAX_CHARS),
    timeSince = timeSince(editedAt, now, timeZone),
    isPinned = pinned,
)

/** At most [max] characters, never ending between the halves of a surrogate pair. */
internal fun String.cutAt(max: Int): String {
    if (length <= max) return this
    val end = if (this[max - 1].isHighSurrogate()) max - 1 else max
    return substring(0, end)
}
