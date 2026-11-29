package io.kotelliada.marky

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.window.core.layout.WindowSizeClass
import io.kotelliada.marky.core.designsystem.components.MarkyLayoutDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyShortcut
import io.kotelliada.marky.core.designsystem.components.MarkySnackbarHost
import io.kotelliada.marky.core.designsystem.components.matches
import io.kotelliada.marky.core.designsystem.components.rememberMarkySnackbarHostState
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme
import io.kotelliada.marky.feature.note.presentation.navigation.NoteRoute
import io.kotelliada.marky.feature.note.presentation.navigation.noteGraph
import io.kotelliada.marky.feature.note.presentation.note.NoteLayout
import io.kotelliada.marky.feature.notes.presentation.list.NotesListAction
import io.kotelliada.marky.feature.notes.presentation.list.NotesListLayout
import io.kotelliada.marky.feature.notes.presentation.list.NotesListRoot
import io.kotelliada.marky.feature.notes.presentation.list.NotesListViewModel
import io.kotelliada.marky.feature.notes.presentation.list.NotesPaneRoot
import io.kotelliada.marky.feature.notes.presentation.navigation.NotesListRoute
import io.kotelliada.marky.feature.notes.presentation.navigation.notesGraph
import io.kotelliada.marky.feature.search.presentation.navigation.SearchRoute
import io.kotelliada.marky.feature.search.presentation.navigation.searchGraph
import io.kotelliada.marky.feature.search.presentation.search.SearchLayout
import io.kotelliada.marky.feature.search.presentation.search.SearchRoot
import io.kotelliada.marky.resources.Res
import io.kotelliada.marky.resources.note_deleted
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Root of the app on every platform. Phones get the notes list and the note as separate screens;
 * wide windows (desktop) get the sidebar next to the note pane.
 */
@Composable
fun App() {
    MarkyTheme {
        val wide = currentWindowAdaptiveInfoV2().windowSizeClass
            .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
        if (wide) SidebarLayout() else PhoneLayout()
    }
}

/** The design has no screen transitions: screens swap in place. */
private val NoEnter: EnterTransition = EnterTransition.None
private val NoExit: ExitTransition = ExitTransition.None

@Composable
private fun PhoneLayout() {
    val navController = rememberNavController()
    val snackbars = rememberMarkySnackbarHostState()
    val scope = rememberCoroutineScope()
    val noteDeleted = stringResource(Res.string.note_deleted)
    val backToList = { navController.popBackStack(NotesListRoute, inclusive = false) }

    NavHost(
        navController = navController,
        startDestination = NotesListRoute,
        enterTransition = { NoEnter },
        exitTransition = { NoExit },
        popEnterTransition = { NoEnter },
        popExitTransition = { NoExit },
    ) {
        notesGraph(
            onNoteClick = { navController.navigate(NoteRoute(it)) { launchSingleTop = true } },
            onNoteCreated = { navController.navigate(NoteRoute(it, isNew = true)) { launchSingleTop = true } },
            onSearchClick = { navController.navigate(SearchRoute) { launchSingleTop = true } },
            snackbars = snackbars,
        )
        // Back from a note opened here returns to the results.
        searchGraph(
            onNoteClick = { navController.navigate(NoteRoute(it)) { launchSingleTop = true } },
            onBackClick = { navController.navigateUp() },
        )
        noteGraph(
            layout = NoteLayout.Phone,
            onBackClick = { navController.navigateUp() },
            onNoteDeleted = {
                backToList()
                scope.launch { snackbars.showSnackbar(noteDeleted) }
            },
            onNoteMissing = { backToList() },
        )
    }
}

/** The desktop pane while no note is selected. */
@Serializable
internal data object PaneEmptyRoute

/**
 * Sidebar and note pane. The pane has its own back stack holding only the open note, so opening
 * another note clears the previous note's ViewModel and its last change is saved. Search
 * replaces the list in the sidebar while the open note stays in view.
 */
@Composable
private fun SidebarLayout() {
    // One list ViewModel for the sidebar, the empty pane and Ctrl N.
    val notesViewModel: NotesListViewModel = koinViewModel()
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var selectedIsNew by remember { mutableStateOf(false) }
    val select = { id: Long?, isNew: Boolean ->
        if (id != selectedId) {
            selectedId = id
            selectedIsNew = isNew
        }
    }
    val paneNavController = rememberNavController()
    val snackbars = rememberMarkySnackbarHostState()
    val scope = rememberCoroutineScope()
    val noteDeleted = stringResource(Res.string.note_deleted)
    val rootFocus = remember { FocusRequester() }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    val closeSearch: () -> Unit = {
        isSearching = false
        rootFocus.requestFocus()
    }

    LaunchedEffect(Unit) { rootFocus.requestFocus() }
    LaunchedEffect(selectedId, selectedIsNew) {
        val destination: Any = selectedId?.let { NoteRoute(it, selectedIsNew) } ?: PaneEmptyRoute
        paneNavController.navigate(destination) {
            popUpTo(paneNavController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MarkyTheme.colors.bg)
            .onPreviewKeyEvent { event ->
                val action = when {
                    event.matches(NewNoteShortcut) -> NotesListAction.OnNewNoteClick
                    event.matches(ImportShortcut) -> NotesListAction.OnImportClick
                    event.matches(SearchShortcut) -> {
                        isSearching = true
                        return@onPreviewKeyEvent true
                    }
                    // Esc closes search even while the note opened from it has focus.
                    isSearching && event.matches(CloseSearchShortcut) -> {
                        closeSearch()
                        return@onPreviewKeyEvent true
                    }
                    else -> null
                } ?: return@onPreviewKeyEvent false
                notesViewModel.onAction(action)
                true
            }
            // Keeps window-wide shortcuts working while nothing else has focus.
            .focusRequester(rootFocus)
            .focusable(),
    ) {
        NotesListRoot(
            layout = NotesListLayout.Sidebar,
            onNoteClick = { select(it, false) },
            onNoteCreated = { select(it, true) },
            onSearchClick = { isSearching = true },
            selectedNoteId = selectedId,
            onSelectedNoteChange = { select(it, false) },
            snackbars = snackbars,
            sidebarContent = if (isSearching) {
                {
                    SearchRoot(
                        layout = SearchLayout.Sidebar,
                        onNoteClick = { select(it, false) },
                        onClose = closeSearch,
                        selectedNoteId = selectedId,
                    )
                }
            } else {
                null
            },
            viewModel = notesViewModel,
        )
        Box(Modifier.weight(1f).fillMaxHeight()) {
            NavHost(
                navController = paneNavController,
                startDestination = PaneEmptyRoute,
                enterTransition = { NoEnter },
                exitTransition = { NoExit },
                popEnterTransition = { NoEnter },
                popExitTransition = { NoExit },
            ) {
                composable<PaneEmptyRoute> { NotesPaneRoot(viewModel = notesViewModel) }
                noteGraph(
                    layout = NoteLayout.Pane,
                    onBackClick = {},
                    // The sidebar moves the selection on once the note leaves the list.
                    onNoteDeleted = { scope.launch { snackbars.showSnackbar(noteDeleted) } },
                    onNoteMissing = {},
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(MarkyLayoutDefaults.DesktopSnackbarPadding)
                    .widthIn(max = MarkyLayoutDefaults.DesktopSnackbarMaxWidth),
            ) { MarkySnackbarHost(snackbars) }
        }
    }
}

private val NewNoteShortcut = MarkyShortcut.ctrl('n')
private val ImportShortcut = MarkyShortcut.ctrl('o')
private val SearchShortcut = MarkyShortcut.ctrl('f')
private val CloseSearchShortcut = MarkyShortcut(MarkyShortcut.Key.Escape)
