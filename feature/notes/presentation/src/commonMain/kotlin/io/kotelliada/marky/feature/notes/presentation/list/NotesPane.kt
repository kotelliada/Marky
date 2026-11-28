package io.kotelliada.marky.feature.notes.presentation.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.kotelliada.marky.core.designsystem.components.MarkyButton
import io.kotelliada.marky.core.designsystem.components.MarkyButtonVariant
import io.kotelliada.marky.core.designsystem.components.MarkyEmptyState
import io.kotelliada.marky.core.designsystem.icons.MarkyIcons
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme
import io.kotelliada.marky.feature.notes.presentation.resources.Res
import io.kotelliada.marky.feature.notes.presentation.resources.import_md_file
import io.kotelliada.marky.feature.notes.presentation.resources.new_note
import io.kotelliada.marky.feature.notes.presentation.resources.no_note_open_body
import io.kotelliada.marky.feature.notes.presentation.resources.no_note_open_title
import io.kotelliada.marky.feature.notes.presentation.resources.no_notes_body_desktop
import io.kotelliada.marky.feature.notes.presentation.resources.no_notes_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The desktop note pane while no note is open: "No notes yet" with New note and Import when there
 * are no notes, otherwise "No note open". It shares the sidebar's [NotesListViewModel]; the
 * sidebar's [NotesListRoot] opens a note created from here.
 */
@Composable
fun NotesPaneRoot(
    modifier: Modifier = Modifier,
    viewModel: NotesListViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NotesPaneScreen(state = state, onAction = viewModel::onAction, modifier = modifier)
}

@Composable
fun NotesPaneScreen(
    state: NotesListState,
    onAction: (NotesListAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(MarkyTheme.colors.bg), contentAlignment = Alignment.Center) {
        when {
            state.isLoading -> Unit
            state.isEmpty -> MarkyEmptyState(
                glyph = "#",
                title = stringResource(Res.string.no_notes_title),
                body = stringResource(Res.string.no_notes_body_desktop),
                actions = {
                    MarkyButton(
                        text = stringResource(Res.string.new_note),
                        onClick = { onAction(NotesListAction.OnNewNoteClick) },
                        icon = MarkyIcons.Plus,
                    )
                    MarkyButton(
                        text = stringResource(Res.string.import_md_file),
                        onClick = { onAction(NotesListAction.OnImportClick) },
                        variant = MarkyButtonVariant.Secondary,
                        icon = MarkyIcons.Import,
                    )
                },
            )
            else -> MarkyEmptyState(
                glyph = "↵",
                title = stringResource(Res.string.no_note_open_title),
                body = stringResource(Res.string.no_note_open_body),
            )
        }
    }
}

// ---------- Previews ----------

@Preview(name = "Pane · no notes", widthDp = 800, heightDp = 500)
@Composable
private fun PaneNoNotesPreview() {
    MarkyTheme { NotesPaneScreen(state = NotesListState(isLoading = false), onAction = {}) }
}

@Preview(name = "Pane · no notes, dark", widthDp = 800, heightDp = 500)
@Composable
private fun PaneNoNotesDarkPreview() {
    MarkyTheme(darkTheme = true) { NotesPaneScreen(state = NotesListState(isLoading = false), onAction = {}) }
}

@Preview(name = "Pane · no note open", widthDp = 800, heightDp = 500)
@Composable
private fun PaneNoNoteOpenPreview() {
    val state = NotesListState(
        isLoading = false,
        recent = listOf(NoteRowUi(1, "Lisbon trip", "", io.kotelliada.marky.core.presentation.time.TimeSince.JustNow, isPinned = false)),
    )
    MarkyTheme { NotesPaneScreen(state = state, onAction = {}) }
}
