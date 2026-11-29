package io.kotelliada.marky.feature.notes.presentation.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.kotelliada.marky.core.designsystem.components.MarkySnackbarHostState
import io.kotelliada.marky.feature.notes.presentation.list.NotesListLayout
import io.kotelliada.marky.feature.notes.presentation.list.NotesListRoot
import kotlinx.serialization.Serializable

/** The notes list, the phone home screen. */
@Serializable
data object NotesListRoute

/**
 * The phone notes list. Opening and creating notes leave this feature through the callbacks.
 *
 * @param snackbars shown 12 dp above the bottom bar ("Note deleted", import failures).
 */
fun NavGraphBuilder.notesGraph(
    onNoteClick: (Long) -> Unit,
    onNoteCreated: (Long) -> Unit,
    onSearchClick: () -> Unit,
    snackbars: MarkySnackbarHostState,
) {
    composable<NotesListRoute> {
        NotesListRoot(
            layout = NotesListLayout.Phone,
            onNoteClick = onNoteClick,
            onNoteCreated = onNoteCreated,
            onSearchClick = onSearchClick,
            snackbars = snackbars,
        )
    }
}
