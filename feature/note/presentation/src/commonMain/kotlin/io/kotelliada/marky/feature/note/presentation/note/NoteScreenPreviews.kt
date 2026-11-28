package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.kotelliada.marky.core.designsystem.components.MarkySnackbar
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme
import io.kotelliada.marky.core.markdown.MarkdownDocument
import io.kotelliada.marky.core.markdown.MarkdownFormat
import io.kotelliada.marky.core.presentation.time.TimeSince

private const val LISBON = """Flights booked for **12 Dec**. Hotel is near *Príncipe Real*.

## To sort
- [x] Book flights
- [ ] Tram 28 pass
- [ ] Sintra day trip

> Pastéis de Belém opens at 8am. Go early.

Metro map: [metrolisboa.pt](https://www.metrolisboa.pt)"""

private fun noteState(
    mode: NoteMode = NoteMode.Preview,
    body: String = LISBON,
    selection: TextRange = TextRange(body.length),
    title: String = "Lisbon trip",
) = NoteState(
    isLoaded = true,
    mode = mode,
    title = title,
    body = TextFieldValue(body, selection),
    editedAt = TimeSince.Hours(3),
    wordCount = 41,
    blocks = if (mode == NoteMode.Preview) MarkdownDocument.parse(body) else emptyList(),
)

@Composable
private fun Phone(state: NoteState, darkTheme: Boolean = false, snackbar: String? = null) {
    MarkyTheme(darkTheme = darkTheme) {
        Box(Modifier.height(780.dp)) {
            NoteScreen(
                state = state,
                layout = NoteLayout.Phone,
                onAction = {},
                onBackClick = {},
                snackbarHost = { if (snackbar != null) MarkySnackbar(message = snackbar) },
            )
        }
    }
}

@Composable
private fun Pane(state: NoteState, darkTheme: Boolean = false) {
    MarkyTheme(darkTheme = darkTheme) {
        Box(Modifier.height(720.dp)) {
            NoteScreen(state = state, layout = NoteLayout.Pane, onAction = {}, onBackClick = {})
        }
    }
}

@Preview(name = "Phone · preview", widthDp = 360)
@Composable
private fun PhonePreviewMode() = Phone(noteState())

@Preview(name = "Phone · preview, dark", widthDp = 360)
@Composable
private fun PhonePreviewModeDark() = Phone(noteState(), darkTheme = true)

@Preview(name = "Phone · preview, pinned", widthDp = 360)
@Composable
private fun PhonePreviewPinned() = Phone(noteState().copy(isPinned = true))

@Preview(name = "Phone · edit", widthDp = 360)
@Composable
private fun PhoneEdit() = Phone(noteState(NoteMode.Edit))

@Preview(name = "Phone · edit, dark", widthDp = 360)
@Composable
private fun PhoneEditDark() = Phone(noteState(NoteMode.Edit), darkTheme = true)

@Preview(name = "Phone · edit with selection, italic active", widthDp = 360)
@Composable
private fun PhoneEditSelection() {
    val start = LISBON.indexOf("Príncipe Real")
    Phone(noteState(NoteMode.Edit, selection = TextRange(start, start + "Príncipe Real".length)).copy(activeFormats = setOf(MarkdownFormat.Italic)))
}

@Preview(name = "Phone · new note, title focused, toolbar disabled", widthDp = 360)
@Composable
private fun PhoneNewNote() = Phone(noteState(NoteMode.Edit, body = "", title = "").copy(isNew = true, isTitleFocused = true, editedAt = TimeSince.JustNow, wordCount = 0))

@Preview(name = "Phone · empty preview", widthDp = 360)
@Composable
private fun PhoneEmptyPreview() = Phone(noteState(body = "", title = "Ideas").copy(wordCount = 0))

@Preview(name = "Phone · more actions open", widthDp = 360)
@Composable
private fun PhoneMenu() = Phone(noteState().copy(isMenuOpen = true))

@Preview(name = "Phone · delete confirmation", widthDp = 360)
@Composable
private fun PhoneDelete() = Phone(noteState().copy(isDeleteDialogVisible = true))

@Preview(name = "Phone · exported", widthDp = 360)
@Composable
private fun PhoneExported() = Phone(noteState(), snackbar = "Exported “Lisbon trip.md”")

@Preview(name = "Phone · loading", widthDp = 360)
@Composable
private fun PhoneLoading() = Phone(NoteState())

@Preview(name = "Desktop pane · preview", widthDp = 800)
@Composable
private fun PanePreviewMode() = Pane(noteState())

@Preview(name = "Desktop pane · preview, dark", widthDp = 800)
@Composable
private fun PanePreviewModeDark() = Pane(noteState(), darkTheme = true)

@Preview(name = "Desktop pane · edit, toolbar on top", widthDp = 800)
@Composable
private fun PaneEdit() = Pane(noteState(NoteMode.Edit))

@Preview(name = "Desktop pane · edit, dark", widthDp = 800)
@Composable
private fun PaneEditDark() = Pane(noteState(NoteMode.Edit), darkTheme = true)
