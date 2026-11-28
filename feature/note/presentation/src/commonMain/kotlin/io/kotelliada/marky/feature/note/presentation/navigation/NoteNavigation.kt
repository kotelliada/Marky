package io.kotelliada.marky.feature.note.presentation.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.kotelliada.marky.feature.note.presentation.note.NoteLayout
import io.kotelliada.marky.feature.note.presentation.note.NoteRoot
import kotlinx.serialization.Serializable

/** One note. [isNew]: just created, so it opens in Edit with the title focused. */
@Serializable
data class NoteRoute(val noteId: Long, val isNew: Boolean = false)

/** The note screen, as a phone screen or in the desktop note pane ([layout]). */
fun NavGraphBuilder.noteGraph(
    layout: NoteLayout,
    onBackClick: () -> Unit,
    onNoteDeleted: () -> Unit,
    onNoteMissing: () -> Unit,
) {
    composable<NoteRoute> { entry ->
        val route = entry.toRoute<NoteRoute>()
        NoteRoot(
            noteId = route.noteId,
            isNew = route.isNew,
            layout = layout,
            onBackClick = onBackClick,
            onNoteDeleted = onNoteDeleted,
            onNoteMissing = onNoteMissing,
        )
    }
}
