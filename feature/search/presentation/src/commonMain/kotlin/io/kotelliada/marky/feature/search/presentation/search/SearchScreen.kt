package io.kotelliada.marky.feature.search.presentation.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.kotelliada.marky.core.designsystem.components.MarkyAppBar
import io.kotelliada.marky.core.designsystem.components.MarkyAppBarDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyEmptyState
import io.kotelliada.marky.core.designsystem.components.MarkyEmptyStateSize
import io.kotelliada.marky.core.designsystem.components.MarkyIconButton
import io.kotelliada.marky.core.designsystem.components.MarkyLayoutDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyNoteRow
import io.kotelliada.marky.core.designsystem.components.MarkyNoteRowLayout
import io.kotelliada.marky.core.designsystem.components.MarkySearchField
import io.kotelliada.marky.core.designsystem.components.MarkySectionLabel
import io.kotelliada.marky.core.designsystem.components.MarkySectionLabelDefaults
import io.kotelliada.marky.core.designsystem.components.MarkyShortcut
import io.kotelliada.marky.core.designsystem.components.MarkySidebar
import io.kotelliada.marky.core.designsystem.components.markyHighlight
import io.kotelliada.marky.core.designsystem.components.matches
import io.kotelliada.marky.core.designsystem.icons.MarkyIcons
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme
import io.kotelliada.marky.core.domain.note.HighlightedText
import io.kotelliada.marky.core.presentation.time.TimeSince
import io.kotelliada.marky.core.presentation.time.compactText
import io.kotelliada.marky.feature.search.presentation.resources.Res
import io.kotelliada.marky.feature.search.presentation.resources.back_to_notes
import io.kotelliada.marky.feature.search.presentation.resources.close_search
import io.kotelliada.marky.feature.search.presentation.resources.search_none_body
import io.kotelliada.marky.feature.search.presentation.resources.search_none_title
import io.kotelliada.marky.feature.search.presentation.resources.search_results
import io.kotelliada.marky.feature.search.presentation.resources.search_start_body
import io.kotelliada.marky.feature.search.presentation.resources.search_start_title
import kotlinx.datetime.Month
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Search: the field, focused as search opens, and the results.
 *
 * Phone: its own screen. Sidebar: the desktop sidebar's content while searching, next to the
 * open note; opening a result keeps search open.
 *
 * @param onClose Back, or Esc while the field has focus. Search opens empty next time.
 * @param selectedNoteId sidebar only: the note open in the pane, shown selected.
 */
@Composable
fun SearchRoot(
    layout: SearchLayout,
    onNoteClick: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    selectedNoteId: Long? = null,
    viewModel: SearchViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Search opens empty, however it was closed last time (the desktop ViewModel outlives the
    // sidebar). Coming back to it (from a note, after rotation or process death) keeps the query.
    var isOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!isOpened) {
            isOpened = true
            viewModel.onAction(SearchAction.OnClearClick)
        }
    }

    SearchScreen(
        state = state,
        layout = layout,
        onAction = viewModel::onAction,
        onNoteClick = onNoteClick,
        onClose = {
            viewModel.onAction(SearchAction.OnClearClick)
            onClose()
        },
        modifier = modifier,
        selectedNoteId = selectedNoteId,
    )
}

/** Phone: a full screen. Sidebar: content for the sidebar's column (see [SearchRoot]). */
@Composable
fun SearchScreen(
    state: SearchState,
    layout: SearchLayout,
    onAction: (SearchAction) -> Unit,
    onNoteClick: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    selectedNoteId: Long? = null,
) {
    val phone = layout == SearchLayout.Phone
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val inspecting = LocalInspectionMode.current
    val listState = rememberLazyListState()
    // The hairline under the phone app bar appears only once results scroll beneath it.
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 } }

    LaunchedEffect(Unit) {
        if (inspecting) return@LaunchedEffect
        fieldFocus.requestFocus()
        keyboard?.show()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (phone) Modifier.background(MarkyTheme.colors.bg).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)) else Modifier)
            .onPreviewKeyEvent { event ->
                if (event.matches(CloseShortcut)) {
                    onClose()
                    true
                } else {
                    false
                }
            },
    ) {
        MarkyAppBar(
            showDivider = phone && scrolled,
            contentPadding = if (phone) MarkyAppBarDefaults.SearchPadding else MarkyAppBarDefaults.SidebarSearchPadding,
            windowInsets = if (phone) WindowInsets.statusBars else WindowInsets(0),
        ) {
            MarkyIconButton(
                icon = MarkyIcons.Back,
                contentDescription = stringResource(if (phone) Res.string.back_to_notes else Res.string.close_search),
                onClick = onClose,
                shortcut = if (phone) null else CloseShortcut,
            )
            MarkySearchField(
                query = state.query,
                onQueryChange = { onAction(SearchAction.OnQueryChange(it)) },
                onClearClick = { onAction(SearchAction.OnClearClick) },
                modifier = Modifier.weight(1f).focusRequester(fieldFocus),
            )
        }
        Results(state, layout, listState, onNoteClick, selectedNoteId)
    }
}

@Composable
private fun ColumnScope.Results(
    state: SearchState,
    layout: SearchLayout,
    listState: LazyListState,
    onNoteClick: (Long) -> Unit,
    selectedNoteId: Long?,
) {
    val phone = layout == SearchLayout.Phone
    val emptySize = if (phone) MarkyEmptyStateSize.Regular else MarkyEmptyStateSize.Small
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        when (state.status) {
            SearchStatus.Start -> MarkyEmptyState(
                glyph = MarkyIcons.Search,
                title = stringResource(Res.string.search_start_title),
                body = stringResource(Res.string.search_start_body),
                size = emptySize,
            )
            SearchStatus.Searching -> Unit
            SearchStatus.NoResults -> MarkyEmptyState(
                glyph = "0",
                title = stringResource(Res.string.search_none_title, state.query.trim()),
                body = stringResource(Res.string.search_none_body),
                size = emptySize,
            )
            SearchStatus.Results -> {
                val results = state.results.orEmpty()
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = if (phone) PaddingValues(0.dp) else MarkyLayoutDefaults.SidebarListPadding,
                    verticalArrangement = if (phone) Arrangement.Top else MarkyLayoutDefaults.SidebarRowSpacing,
                ) {
                    item(key = "count", contentType = "label") {
                        MarkySectionLabel(
                            text = pluralStringResource(Res.plurals.search_results, results.size, results.size),
                            contentPadding = if (phone) MarkySectionLabelDefaults.PhonePadding else MarkySectionLabelDefaults.SidebarPadding,
                        )
                    }
                    items(results, key = { it.id }, contentType = { "row" }) { result ->
                        ResultRow(result, layout, isSelected = !phone && result.id == selectedNoteId, onNoteClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(result: SearchResultUi, layout: SearchLayout, isSelected: Boolean, onNoteClick: (Long) -> Unit) {
    MarkyNoteRow(
        title = markyHighlight(result.title.text, result.title.highlights),
        preview = markyHighlight(result.snippet.text, result.snippet.highlights),
        timeLabel = result.timeSince.compactText(),
        onClick = { onNoteClick(result.id) },
        isPinned = result.isPinned,
        layout = if (layout == SearchLayout.Phone) MarkyNoteRowLayout.Phone else MarkyNoteRowLayout.Desktop,
        isSelected = isSelected,
    )
}

private val CloseShortcut = MarkyShortcut(MarkyShortcut.Key.Escape)

// ---------- Previews ----------

private fun hl(text: String, vararg words: String) = HighlightedText(
    text = text,
    highlights = words.map { word -> text.indexOf(word).let { it until it + word.length } },
)

/** Query "notes" over the sample notes, as in the prototype's Results state. */
private val sampleResults = SearchState(
    query = "notes",
    results = listOf(
        SearchResultUi(4, hl("Book notes: Deep Work", "notes"), hl("Key ideas Deep work is focused, cognitively demanding work."), TimeSince.Days(2), isPinned = false),
        SearchResultUi(1, hl("Welcome to Marky"), hl("…to Marky. Your notes stay on this device unless you export them.", "notes"), TimeSince.Minutes(2), isPinned = true),
        SearchResultUi(5, hl("Standup 18 Nov"), hl("…Release notes draft for v1.2 is ready for review.", "notes"), TimeSince.Days(5), isPinned = false),
        SearchResultUi(9, hl(""), hl(""), TimeSince.OnDate(12, Month.OCTOBER), isPinned = false),
    ),
)
private val start = SearchState()
private val none = SearchState(query = "bananas", results = emptyList())

@Composable
private fun PhonePreview(state: SearchState, darkTheme: Boolean = false) {
    MarkyTheme(darkTheme = darkTheme) {
        Box(Modifier.height(720.dp)) {
            SearchScreen(state = state, layout = SearchLayout.Phone, onAction = {}, onNoteClick = {}, onClose = {})
        }
    }
}

@Composable
private fun SidebarPreview(state: SearchState, darkTheme: Boolean = false) {
    MarkyTheme(darkTheme = darkTheme) {
        MarkySidebar(Modifier.height(640.dp)) {
            SearchScreen(state = state, layout = SearchLayout.Sidebar, onAction = {}, onNoteClick = {}, onClose = {}, selectedNoteId = 1)
        }
    }
}

@Preview(name = "Phone · start typing", widthDp = 360)
@Composable
private fun PhoneStartPreview() = PhonePreview(start)

@Preview(name = "Phone · start typing, dark", widthDp = 360)
@Composable
private fun PhoneStartDarkPreview() = PhonePreview(start, darkTheme = true)

@Preview(name = "Phone · results", widthDp = 360)
@Composable
private fun PhoneResultsPreview() = PhonePreview(sampleResults)

@Preview(name = "Phone · results, dark", widthDp = 360)
@Composable
private fun PhoneResultsDarkPreview() = PhonePreview(sampleResults, darkTheme = true)

@Preview(name = "Phone · no results", widthDp = 360)
@Composable
private fun PhoneNonePreview() = PhonePreview(none)

@Preview(name = "Phone · no results, dark", widthDp = 360)
@Composable
private fun PhoneNoneDarkPreview() = PhonePreview(none, darkTheme = true)

@Preview(name = "Phone · searching (nothing yet)", widthDp = 360)
@Composable
private fun PhoneSearchingPreview() = PhonePreview(SearchState(query = "lisbon"))

@Preview(name = "Sidebar · start typing", widthDp = 320)
@Composable
private fun SidebarStartPreview() = SidebarPreview(start)

@Preview(name = "Sidebar · start typing, dark", widthDp = 320)
@Composable
private fun SidebarStartDarkPreview() = SidebarPreview(start, darkTheme = true)

@Preview(name = "Sidebar · results, first selected", widthDp = 320)
@Composable
private fun SidebarResultsPreview() = SidebarPreview(sampleResults)

@Preview(name = "Sidebar · results, dark", widthDp = 320)
@Composable
private fun SidebarResultsDarkPreview() = SidebarPreview(sampleResults, darkTheme = true)

@Preview(name = "Sidebar · no results", widthDp = 320)
@Composable
private fun SidebarNonePreview() = SidebarPreview(none)

@Preview(name = "Sidebar · no results, dark", widthDp = 320)
@Composable
private fun SidebarNoneDarkPreview() = SidebarPreview(none, darkTheme = true)
