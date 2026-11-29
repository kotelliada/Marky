package io.kotelliada.marky.feature.notes.presentation.list

import androidx.compose.runtime.Stable
import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.filepicker.OpenFileResult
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
 * @property justImportedId the note imported a moment ago: its row highlights and the list
 *   scrolls to it. Cleared once the highlight has faded.
 */
@Stable
data class NotesListState(
    val isLoading: Boolean = true,
    val pinned: List<NoteRowUi> = emptyList(),
    val recent: List<NoteRowUi> = emptyList(),
    val justImportedId: Long? = null,
) {
    val isEmpty: Boolean get() = !isLoading && pinned.isEmpty() && recent.isEmpty()

    /**
     * The index of note [id] among the list's lazy items, counting the "Pinned" and "Recent"
     * labels (shown only when something is pinned). Null when the note isn't in the list.
     */
    fun lazyIndexOf(id: Long): Int? {
        val labelled = pinned.isNotEmpty()
        val pinnedIndex = pinned.indexOfFirst { it.id == id }
        if (pinnedIndex >= 0) return pinnedIndex + 1
        val recentIndex = recent.indexOfFirst { it.id == id }
        if (recentIndex < 0) return null
        return if (labelled) pinned.size + 2 + recentIndex else recentIndex
    }

    /** True when note [id] is in the list, pinned or not. */
    fun contains(id: Long): Boolean = pinned.any { it.id == id } || recent.any { it.id == id }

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
    val isJustImported: Boolean = false,
)

sealed interface NotesListAction {
    data object OnNewNoteClick : NotesListAction

    /** Import .md file: opens the system file picker. */
    data object OnImportClick : NotesListAction

    /** The file picker closed. */
    data class OnImportResult(val result: OpenFileResult) : NotesListAction

    /** Try again after the imported note couldn't be saved. */
    data object OnRetryImport : NotesListAction
}

sealed interface NotesListEvent {
    /** A new note was created; open it for writing. */
    data class NoteCreated(val noteId: Long) : NotesListEvent

    /** Open the file picker for one `.md` file. */
    data object LaunchImportPicker : NotesListEvent

    data class ShowMessage(val message: NotesListMessage) : NotesListEvent
}

/** Snackbars on the notes list ("Writing for Marky"). */
sealed interface NotesListMessage {
    data class ImportFailed(val fileName: String, val reason: ImportFailure) : NotesListMessage
}

enum class ImportFailure {
    /** Not a `.md` file. Comes with Choose file. */
    NOT_MARKDOWN,

    /** A `.md` file that can't be read as text. Comes with Choose file. */
    UNREADABLE,

    /** The note couldn't be saved. Comes with Try again. */
    STORAGE_FAILED,

    /** The device is out of space. No action. */
    DEVICE_FULL,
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
