package io.kotelliada.marky.feature.notes.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.kotelliada.marky.feature.notes.presentation.list.NotesListLayout
import io.kotelliada.marky.feature.notes.presentation.list.NotesListRoot
import kotlinx.serialization.Serializable

/** The notes list, the phone home screen. */
@Serializable
data object NotesListRoute

/**
 * The phone notes list. Opening and creating notes leave this feature through the callbacks.
 *
 * @param snackbarHost shown 12 dp above the bottom bar (for example "Note deleted").
 */
fun NavGraphBuilder.notesGraph(
    onNoteClick: (Long) -> Unit,
    onNoteCreated: (Long) -> Unit,
    onSearchClick: () -> Unit,
    snackbarHost: @Composable () -> Unit,
) {
    composable<NotesListRoute> {
        NotesListRoot(
            layout = NotesListLayout.Phone,
            onNoteClick = onNoteClick,
            onNoteCreated = onNoteCreated,
            onSearchClick = onSearchClick,
            snackbarHost = snackbarHost,
        )
    }
}
