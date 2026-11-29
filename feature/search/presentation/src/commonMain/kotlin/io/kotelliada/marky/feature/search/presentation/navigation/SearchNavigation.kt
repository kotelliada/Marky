package io.kotelliada.marky.feature.search.presentation.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.kotelliada.marky.feature.search.presentation.search.SearchLayout
import io.kotelliada.marky.feature.search.presentation.search.SearchRoot
import kotlinx.serialization.Serializable

/** The phone Search screen. */
@Serializable
data object SearchRoute

/** The phone Search screen. Opening a result and going back leave this feature through the callbacks. */
fun NavGraphBuilder.searchGraph(
    onNoteClick: (Long) -> Unit,
    onBackClick: () -> Unit,
) {
    composable<SearchRoute> {
        SearchRoot(
            layout = SearchLayout.Phone,
            onNoteClick = onNoteClick,
            onClose = onBackClick,
        )
    }
}
