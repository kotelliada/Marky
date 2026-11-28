package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.runtime.Stable
import androidx.compose.ui.text.input.TextFieldValue
import io.kotelliada.marky.core.domain.file.ExportedNote
import io.kotelliada.marky.core.filepicker.SaveFileResult
import io.kotelliada.marky.core.markdown.MarkdownBlock
import io.kotelliada.marky.core.markdown.MarkdownFormat
import io.kotelliada.marky.core.presentation.time.TimeSince

enum class NoteMode { Edit, Preview }

/** Phone: a screen of its own with Back. Pane: the desktop note pane next to the sidebar. */
enum class NoteLayout { Phone, Pane }

/**
 * @property isLoaded false until the note is first read; nothing is shown or editable before.
 * @property isNew the note was just created: it opens in Edit with the title focused.
 * @property body raw Markdown with the editor's selection, so the toolbar can wrap it.
 * @property blocks the preview of [body]; kept up to date only in [NoteMode.Preview].
 * @property activeFormats the formats the selection already has (toolbar tools shown active).
 * @property editedAt time since the last saved edit, for the note meta; null before loading.
 */
@Stable
data class NoteState(
    val isLoaded: Boolean = false,
    val isNew: Boolean = false,
    val mode: NoteMode = NoteMode.Preview,
    val title: String = "",
    val body: TextFieldValue = TextFieldValue(),
    val isPinned: Boolean = false,
    val editedAt: TimeSince? = null,
    val wordCount: Int = 0,
    val blocks: List<MarkdownBlock> = emptyList(),
    val activeFormats: Set<MarkdownFormat> = emptySet(),
    val isTitleFocused: Boolean = false,
    val isMenuOpen: Boolean = false,
    val isDeleteDialogVisible: Boolean = false,
) {
    /** Formatting applies to the body only, so the toolbar is off while the title has focus. */
    val isToolbarEnabled: Boolean get() = !isTitleFocused
}

sealed interface NoteAction {
    data class OnTitleChange(val title: String) : NoteAction
    data class OnBodyChange(val value: TextFieldValue) : NoteAction
    data class OnTitleFocusChange(val isFocused: Boolean) : NoteAction
    data class OnModeChange(val mode: NoteMode) : NoteAction

    /** Ctrl E: switch between Edit and Preview. */
    data object OnToggleMode : NoteAction
    data class OnToolClick(val format: MarkdownFormat) : NoteAction

    /** A checklist item was ticked in the preview; [checkboxOffset] is its `[` in the body. */
    data class OnTaskToggle(val checkboxOffset: Int) : NoteAction
    data object OnPinClick : NoteAction
    data object OnMenuClick : NoteAction
    data object OnMenuDismiss : NoteAction

    /** [untitled] is the localized "Untitled", used as the file name when the title gives none. */
    data class OnExportClick(val untitled: String) : NoteAction
    data class OnExportResult(val result: SaveFileResult) : NoteAction
    data object OnDeleteClick : NoteAction
    data object OnDeleteConfirm : NoteAction
    data object OnDeleteDismiss : NoteAction
}

sealed interface NoteEvent {
    /** Ask the user where to save [file] (the platform's save dialog). */
    data class SaveFile(val file: ExportedNote) : NoteEvent

    /** The note was deleted after the user confirmed. */
    data object NoteDeleted : NoteEvent

    /** The note doesn't exist (any more): close the screen. */
    data object NoteMissing : NoteEvent
    data class ShowMessage(val message: NoteMessage) : NoteEvent
}

/** Snackbar messages. Note names are as typed; an empty title reads "Untitled". */
sealed interface NoteMessage {
    data class Exported(val fileName: String) : NoteMessage

    /** Comes with a Try again action that exports again. */
    data class ExportFailed(val fileName: String) : NoteMessage
    data class SaveFailed(val title: String, val isDeviceFull: Boolean) : NoteMessage
    data class PinFailed(val title: String, val wasPinning: Boolean) : NoteMessage
    data class DeleteFailed(val title: String) : NoteMessage
}
