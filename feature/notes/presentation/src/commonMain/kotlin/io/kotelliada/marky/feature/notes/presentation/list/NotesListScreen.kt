package io.kotelliada.marky.feature.notes.presentation.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.kotelliada.marky.core.designsystem.components.MarkyAppBar
import io.kotelliada.marky.core.designsystem.components.MarkyAppBarDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyAppBarTitle
import io.kotelliada.marky.core.designsystem.components.MarkyBottomBar
import io.kotelliada.marky.core.designsystem.components.MarkyButton
import io.kotelliada.marky.core.designsystem.components.MarkyButtonSize
import io.kotelliada.marky.core.designsystem.components.MarkyButtonVariant
import io.kotelliada.marky.core.designsystem.components.MarkyEmptyState
import io.kotelliada.marky.core.designsystem.components.MarkyEmptyStateSize
import io.kotelliada.marky.core.designsystem.components.MarkyIconButton
import io.kotelliada.marky.core.designsystem.components.MarkyLayoutDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyNoteRow
import io.kotelliada.marky.core.designsystem.components.MarkyNoteRowLayout
import io.kotelliada.marky.core.designsystem.components.MarkySearchEntry
import io.kotelliada.marky.core.designsystem.components.MarkySectionLabel
import io.kotelliada.marky.core.designsystem.components.MarkySectionLabelDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyShortcut
import io.kotelliada.marky.core.designsystem.components.MarkySidebar
import io.kotelliada.marky.core.designsystem.components.MarkySidebarTitle
import io.kotelliada.marky.core.designsystem.icons.MarkyIcons
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme
import io.kotelliada.marky.core.presentation.time.TimeSince
import io.kotelliada.marky.core.presentation.time.compactText
import io.kotelliada.marky.core.presentation.util.ObserveAsEvents
import io.kotelliada.marky.feature.notes.presentation.resources.Res
import io.kotelliada.marky.feature.notes.presentation.resources.import_md_file
import io.kotelliada.marky.feature.notes.presentation.resources.new_note
import io.kotelliada.marky.feature.notes.presentation.resources.no_notes_body_phone
import io.kotelliada.marky.feature.notes.presentation.resources.no_notes_body_sidebar
import io.kotelliada.marky.feature.notes.presentation.resources.no_notes_title
import io.kotelliada.marky.feature.notes.presentation.resources.notes
import io.kotelliada.marky.feature.notes.presentation.resources.section_pinned
import io.kotelliada.marky.feature.notes.presentation.resources.section_recent
import kotlinx.datetime.Month
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The notes list: the phone home screen, or the desktop sidebar.
 *
 * @param selectedNoteId sidebar only: the note open in the pane. While it is null or no longer
 *   exists, [onSelectedNoteChange] is called with the first note (or null when there are none).
 * @param onNoteCreated a new note was created; open it for writing.
 * @param snackbarHost phone only: shown 12 dp above the bottom bar.
 */
@Composable
fun NotesListRoot(
    layout: NotesListLayout,
    onNoteClick: (Long) -> Unit,
    onNoteCreated: (Long) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedNoteId: Long? = null,
    onSelectedNoteChange: (Long?) -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    viewModel: NotesListViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is NotesListEvent.NoteCreated -> onNoteCreated(event.noteId)
        }
    }

    if (layout == NotesListLayout.Sidebar) {
        val resolved = state.resolveSelection(selectedNoteId)
        LaunchedEffect(resolved, selectedNoteId) {
            if (resolved != selectedNoteId) onSelectedNoteChange(resolved)
        }
    }

    NotesListScreen(
        state = state,
        layout = layout,
        onAction = viewModel::onAction,
        onNoteClick = onNoteClick,
        onSearchClick = onSearchClick,
        modifier = modifier,
        selectedNoteId = selectedNoteId,
        snackbarHost = snackbarHost,
    )
}

@Composable
fun NotesListScreen(
    state: NotesListState,
    layout: NotesListLayout,
    onAction: (NotesListAction) -> Unit,
    onNoteClick: (Long) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedNoteId: Long? = null,
    snackbarHost: @Composable () -> Unit = {},
) {
    when (layout) {
        NotesListLayout.Phone -> PhoneList(state, onAction, onNoteClick, onSearchClick, snackbarHost, modifier)
        NotesListLayout.Sidebar -> SidebarList(state, onAction, onNoteClick, onSearchClick, selectedNoteId, modifier)
    }
}

@Composable
private fun PhoneList(
    state: NotesListState,
    onAction: (NotesListAction) -> Unit,
    onNoteClick: (Long) -> Unit,
    onSearchClick: () -> Unit,
    snackbarHost: @Composable () -> Unit,
    modifier: Modifier,
) {
    val listState = rememberLazyListState()
    // The hairline under the app bar appears only once rows scroll beneath it.
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 } }
    Column(modifier.fillMaxSize().background(MarkyTheme.colors.bg)) {
        MarkyAppBar(showDivider = scrolled) {
            MarkyAppBarTitle(stringResource(Res.string.notes))
            ImportButton(onAction)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.isLoading -> Unit
                state.isEmpty -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MarkyEmptyState(
                        glyph = "#",
                        title = stringResource(Res.string.no_notes_title),
                        body = stringResource(Res.string.no_notes_body_phone),
                        actions = {
                            MarkyButton(
                                text = stringResource(Res.string.import_md_file),
                                onClick = { onAction(NotesListAction.OnImportClick) },
                                variant = MarkyButtonVariant.Secondary,
                                icon = MarkyIcons.Import,
                            )
                        },
                    )
                }
                else -> Column(Modifier.fillMaxSize()) {
                    Box(Modifier.padding(MarkyLayoutDefaults.ListSearchPadding)) { MarkySearchEntry(onClick = onSearchClick) }
                    LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                        noteRows(state, MarkyNoteRowLayout.Phone, selectedNoteId = null, onNoteClick = onNoteClick)
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(MarkyLayoutDefaults.PhoneSnackbarPadding)) { snackbarHost() }
        }
        MarkyBottomBar {
            MarkyButton(
                text = stringResource(Res.string.new_note),
                onClick = { onAction(NotesListAction.OnNewNoteClick) },
                size = MarkyButtonSize.Large,
                icon = MarkyIcons.Plus,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SidebarList(
    state: NotesListState,
    onAction: (NotesListAction) -> Unit,
    onNoteClick: (Long) -> Unit,
    onSearchClick: () -> Unit,
    selectedNoteId: Long?,
    modifier: Modifier,
) {
    MarkySidebar(modifier) {
        MarkyAppBar(contentPadding = MarkyAppBarDefaults.SidebarHeaderPadding, windowInsets = WindowInsets(0)) {
            MarkySidebarTitle(stringResource(Res.string.notes))
            ImportButton(onAction)
            MarkyIconButton(
                icon = MarkyIcons.Plus,
                contentDescription = stringResource(Res.string.new_note),
                onClick = { onAction(NotesListAction.OnNewNoteClick) },
                shortcut = MarkyShortcut.ctrl('n'),
            )
        }
        when {
            state.isLoading -> Unit
            state.isEmpty -> CenteredEmpty {
                MarkyEmptyState(
                    glyph = "#",
                    title = stringResource(Res.string.no_notes_title),
                    body = stringResource(Res.string.no_notes_body_sidebar),
                    size = MarkyEmptyStateSize.Small,
                )
            }
            else -> {
                Box(Modifier.padding(MarkyLayoutDefaults.SidebarSearchPadding)) {
                    MarkySearchEntry(onClick = onSearchClick, shortcut = MarkyShortcut.ctrl('f'))
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = MarkyLayoutDefaults.SidebarListPadding,
                    verticalArrangement = MarkyLayoutDefaults.SidebarRowSpacing,
                ) {
                    noteRows(state, MarkyNoteRowLayout.Desktop, selectedNoteId, onNoteClick)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.CenteredEmpty(content: @Composable () -> Unit) {
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun ImportButton(onAction: (NotesListAction) -> Unit) {
    MarkyIconButton(
        icon = MarkyIcons.Import,
        contentDescription = stringResource(Res.string.import_md_file),
        onClick = { onAction(NotesListAction.OnImportClick) },
        shortcut = MarkyShortcut.ctrl('o'),
    )
}

/** "Pinned" and "Recent" sections when something is pinned; otherwise one unlabelled list. */
private fun LazyListScope.noteRows(
    state: NotesListState,
    layout: MarkyNoteRowLayout,
    selectedNoteId: Long?,
    onNoteClick: (Long) -> Unit,
) {
    val labelPadding = if (layout == MarkyNoteRowLayout.Desktop) MarkySectionLabelDefaults.SidebarPadding else MarkySectionLabelDefaults.PhonePadding
    val labelled = state.pinned.isNotEmpty()
    if (labelled) {
        item(key = "label-pinned", contentType = "label") { MarkySectionLabel(stringResource(Res.string.section_pinned), contentPadding = labelPadding) }
        items(state.pinned, key = { it.id }, contentType = { "row" }) { NoteRow(it, layout, it.id == selectedNoteId, onNoteClick) }
    }
    if (labelled && state.recent.isNotEmpty()) {
        item(key = "label-recent", contentType = "label") { MarkySectionLabel(stringResource(Res.string.section_recent), contentPadding = labelPadding) }
    }
    items(state.recent, key = { it.id }, contentType = { "row" }) { NoteRow(it, layout, it.id == selectedNoteId, onNoteClick) }
}

@Composable
private fun NoteRow(row: NoteRowUi, layout: MarkyNoteRowLayout, isSelected: Boolean, onNoteClick: (Long) -> Unit) {
    MarkyNoteRow(
        title = row.title,
        preview = row.preview,
        timeLabel = row.timeSince.compactText(),
        onClick = { onNoteClick(row.id) },
        isPinned = row.isPinned,
        layout = layout,
        isSelected = isSelected,
    )
}

// ---------- Previews ----------

private val sampleRows = listOf(
    NoteRowUi(1, "Welcome to Marky", "Marky keeps your notes as plain Markdown. Type the syntax yourself, or use the toolbar above the keyboard.", TimeSince.Minutes(2), isPinned = true),
    NoteRowUi(2, "Groceries", "Oat milk Lemons Sourdough Coffee beans Feta Cherry tomatoes", TimeSince.Yesterday, isPinned = true),
    NoteRowUi(3, "Lisbon trip", "Flights booked for 12 Dec. Hotel is near Príncipe Real. To sort Book flights Tram 28 pass Sintra day trip", TimeSince.Hours(3), isPinned = false),
    NoteRowUi(4, "", "", TimeSince.JustNow, isPinned = false),
    NoteRowUi(5, "Reading list", "The Pragmatic Programmer A Philosophy of Software Design Thinking in Systems", TimeSince.OnDate(12, Month.OCTOBER), isPinned = false),
)

private val withPinned = NotesListState(isLoading = false, pinned = sampleRows.filter { it.isPinned }, recent = sampleRows.filterNot { it.isPinned })
private val nothingPinned = NotesListState(isLoading = false, recent = sampleRows.map { it.copy(isPinned = false) })
private val empty = NotesListState(isLoading = false)

@Composable
private fun PhonePreview(state: NotesListState, darkTheme: Boolean = false) {
    MarkyTheme(darkTheme = darkTheme) {
        Box(Modifier.height(720.dp)) {
            NotesListScreen(state = state, layout = NotesListLayout.Phone, onAction = {}, onNoteClick = {}, onSearchClick = {})
        }
    }
}

@Composable
private fun SidebarPreview(state: NotesListState, darkTheme: Boolean = false, selected: Long? = 1) {
    MarkyTheme(darkTheme = darkTheme) {
        Box(Modifier.height(640.dp)) {
            NotesListScreen(state = state, layout = NotesListLayout.Sidebar, onAction = {}, onNoteClick = {}, onSearchClick = {}, selectedNoteId = selected)
        }
    }
}

@Preview(name = "Phone · default", widthDp = 360)
@Composable
private fun PhoneDefaultPreview() = PhonePreview(withPinned)

@Preview(name = "Phone · default, dark", widthDp = 360)
@Composable
private fun PhoneDefaultDarkPreview() = PhonePreview(withPinned, darkTheme = true)

@Preview(name = "Phone · nothing pinned", widthDp = 360)
@Composable
private fun PhoneNothingPinnedPreview() = PhonePreview(nothingPinned)

@Preview(name = "Phone · no notes", widthDp = 360)
@Composable
private fun PhoneEmptyPreview() = PhonePreview(empty)

@Preview(name = "Phone · no notes, dark", widthDp = 360)
@Composable
private fun PhoneEmptyDarkPreview() = PhonePreview(empty, darkTheme = true)

@Preview(name = "Phone · loading (nothing yet)", widthDp = 360)
@Composable
private fun PhoneLoadingPreview() = PhonePreview(NotesListState())

@Preview(name = "Sidebar · default, first note selected", widthDp = 320)
@Composable
private fun SidebarDefaultPreview() = SidebarPreview(withPinned)

@Preview(name = "Sidebar · default, dark", widthDp = 320)
@Composable
private fun SidebarDarkPreview() = SidebarPreview(withPinned, darkTheme = true)

@Preview(name = "Sidebar · nothing pinned", widthDp = 320)
@Composable
private fun SidebarNothingPinnedPreview() = SidebarPreview(nothingPinned, selected = 3)

@Preview(name = "Sidebar · no notes", widthDp = 320)
@Composable
private fun SidebarEmptyPreview() = SidebarPreview(empty, selected = null)

@Preview(name = "Sidebar · no notes, dark", widthDp = 320)
@Composable
private fun SidebarEmptyDarkPreview() = SidebarPreview(empty, darkTheme = true, selected = null)
