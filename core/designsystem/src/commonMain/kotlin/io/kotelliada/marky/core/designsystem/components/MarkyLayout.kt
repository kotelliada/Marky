package io.kotelliada.marky.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.kotelliada.marky.core.designsystem.icons.MarkyIcons
import io.kotelliada.marky.core.designsystem.preview.MarkyPreviewPanels
import io.kotelliada.marky.core.designsystem.theme.MarkyDimens
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme

/** Phone: the note fills the screen. Desktop: the note sits in a centered column in the pane. */
enum class MarkyNoteLayout { Phone, Desktop }

/**
 * The note's title, meta and body. Phone (`.mk-note`): 8 dp top, 20 dp gutters, 32 dp bottom.
 * Desktop (`.mk-pane__col`): at most 680 dp wide including 40 dp gutters, centered, 36 dp top and
 * 64 dp bottom.
 */
@Composable
fun MarkyNoteColumn(
    layout: MarkyNoteLayout,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (layout) {
        MarkyNoteLayout.Phone -> Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(start = MarkyDimens.gutterPhone, top = 8.dp, end = MarkyDimens.gutterPhone, bottom = 32.dp),
            content = content,
        )
        MarkyNoteLayout.Desktop -> Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = MarkyDimens.measure)
                    .fillMaxWidth()
                    .padding(start = MarkyDimens.gutterDesktop, top = 36.dp, end = MarkyDimens.gutterDesktop, bottom = 64.dp),
                content = content,
            )
        }
    }
}

/**
 * The line under the note title (`.mk-meta`): "Edited 3 h ago · 41 words" in caption, text-3.
 * 6 dp below the title; the body starts 20 dp (phone) or 24 dp (desktop) below it.
 */
@Composable
fun MarkyNoteMeta(text: String, layout: MarkyNoteLayout, modifier: Modifier = Modifier) {
    MarkyText(
        text = text,
        style = MarkyTheme.typography.caption,
        color = MarkyTheme.colors.text3,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = if (layout == MarkyNoteLayout.Phone) 20.dp else 24.dp),
    )
}

/**
 * The desktop sidebar (`.mk-sidebar`): 320 dp, page background, a hairline on its end edge.
 * Holds the sidebar header, the search entry and the list.
 */
@Composable
fun MarkySidebar(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = MarkyTheme.colors
    Column(
        modifier = modifier
            .width(MarkyDimens.sidebarWidth)
            .fillMaxHeight()
            .background(colors.bg)
            .drawBehind {
                val x = size.width - MarkyDimens.hairline.toPx() / 2f
                drawLine(colors.border, Offset(x, 0f), Offset(x, size.height), MarkyDimens.hairline.toPx())
            },
        content = content,
    )
}

/** Spacing of the list screens' pieces, from components.css. */
object MarkyLayoutDefaults {
    /** Phone search entry under the app bar (`.mk-list-search`). */
    val ListSearchPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 8.dp)

    /** Desktop sidebar search entry (`.mk-sidebar__search`). */
    val SidebarSearchPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 8.dp)

    /** Desktop sidebar list (`.mk-sidebar__list`). */
    val SidebarListPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 12.dp)

    /** Between desktop rows. */
    val SidebarRowSpacing = Arrangement.spacedBy(2.dp)

    /** Phone snackbar: 12 dp from the sides and from the bottom bar or screen edge. */
    val PhoneSnackbarPadding = PaddingValues(12.dp)

    /** Desktop snackbar: bottom left of the note pane, 20 dp in. */
    val DesktopSnackbarPadding = PaddingValues(20.dp)

    /** Desktop snackbars are at most this wide. */
    val DesktopSnackbarMaxWidth = 440.dp
}

// ---------- Previews ----------

@Composable
private fun NoteColumnSample(layout: MarkyNoteLayout, title: String) {
    MarkyNoteColumn(layout = layout, modifier = Modifier.background(MarkyTheme.colors.bg)) {
        MarkyTitleField(title = title, onTitleChange = {})
        MarkyNoteMeta(text = "Edited 3 h ago · 41 words", layout = layout)
        MarkyText(text = "Flights booked for 12 Dec. Hotel is near Príncipe Real.")
    }
}

@Preview(name = "Note column · phone, title and meta", widthDp = 760)
@Composable
private fun NoteColumnPhonePreview() {
    MarkyPreviewPanels(padding = 0.dp) { NoteColumnSample(MarkyNoteLayout.Phone, "Lisbon trip") }
}

@Preview(name = "Note column · phone, untitled", widthDp = 760)
@Composable
private fun NoteColumnUntitledPreview() {
    MarkyPreviewPanels(padding = 0.dp) { NoteColumnSample(MarkyNoteLayout.Phone, "") }
}

@Preview(name = "Note column · desktop, centered at most 680 wide", widthDp = 1600)
@Composable
private fun NoteColumnDesktopPreview() {
    MarkyPreviewPanels(panelWidth = 780.dp, padding = 0.dp) { NoteColumnSample(MarkyNoteLayout.Desktop, "Lisbon trip") }
}

@Preview(name = "Note meta · long text wraps", widthDp = 560)
@Composable
private fun NoteMetaLongPreview() {
    MarkyPreviewPanels(panelWidth = 260.dp) {
        MarkyNoteMeta(text = "Edited on 12 Oct · 12,480 words", layout = MarkyNoteLayout.Phone)
    }
}

@Preview(name = "Sidebar · header, search and rows", widthDp = 760)
@Composable
private fun SidebarPreview() {
    MarkyPreviewPanels(panelWidth = 360.dp, padding = 0.dp) {
        MarkySidebar(modifier = Modifier.height(320.dp)) {
            MarkyAppBar(contentPadding = MarkyAppBarDefaults.SidebarHeaderPadding, windowInsets = WindowInsets(0)) {
                MarkySidebarTitle("Notes")
                MarkyIconButton(icon = MarkyIcons.Import, contentDescription = "Import .md file", onClick = {})
                MarkyIconButton(icon = MarkyIcons.Plus, contentDescription = "New note", onClick = {})
            }
            Box(Modifier.padding(MarkyLayoutDefaults.SidebarSearchPadding)) { MarkySearchEntry(onClick = {}, shortcut = MarkyShortcut.ctrl('f')) }
            Column(Modifier.padding(MarkyLayoutDefaults.SidebarListPadding), verticalArrangement = MarkyLayoutDefaults.SidebarRowSpacing) {
                MarkySectionLabel("Pinned", contentPadding = MarkySectionLabelDefaults.SidebarPadding)
                MarkyNoteRow("Welcome to Marky", "Marky keeps your notes as plain Markdown.", "2m", onClick = {}, isPinned = true, layout = MarkyNoteRowLayout.Desktop, isSelected = true)
                MarkyNoteRow("Groceries", "Oat milk Lemons Sourdough", "Yesterday", onClick = {}, isPinned = true, layout = MarkyNoteRowLayout.Desktop)
            }
        }
    }
}
