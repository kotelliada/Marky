package io.kotelliada.marky.core.designsystem.markdown

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.kotelliada.marky.core.designsystem.resources.Res
import io.kotelliada.marky.core.designsystem.resources.table
import io.kotelliada.marky.core.designsystem.theme.MarkyDimens
import io.kotelliada.marky.core.designsystem.theme.MarkyShapes
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme
import org.jetbrains.compose.resources.stringResource

/** How a table column lines up, from the `:--`, `:-:` and `--:` separators. */
enum class MarkyTableAlignment { Start, Center, End }

/**
 * A Markdown table (`.mk-md-table`): hairline grid in a radius-sm frame, a surface header row in
 * SemiBold, body-m cells with 8 × 12 padding that never wrap. Columns are as wide as their widest
 * cell and share any spare width in proportion; a table wider than the column scrolls sideways.
 * End-aligned columns use tabular numerals. Rows shorter than [header] leave their last cells empty.
 */
@Composable
fun MarkyMarkdownTable(
    header: List<AnnotatedString>,
    rows: List<List<AnnotatedString>>,
    alignments: List<MarkyTableAlignment>,
    modifier: Modifier = Modifier,
) {
    val columns = header.size
    if (columns == 0) return
    val colors = MarkyTheme.colors
    val typography = MarkyTheme.typography
    val label = stringResource(Res.string.table)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(MarkyShapes.sm)
            .border(MarkyDimens.hairline, colors.border, MarkyShapes.sm)
            .semantics { contentDescription = label },
    ) {
        val inner = maxWidth - MarkyDimens.hairline * 2
        Box(Modifier.padding(MarkyDimens.hairline).horizontalScroll(rememberScrollState())) {
            val cells: List<List<AnnotatedString>> = listOf(header) + rows.map { row -> List(columns) { row.getOrElse(it) { AnnotatedString("") } } }
            TableLayout(columns = columns, minWidthPx = with(LocalDensity.current) { inner.roundToPx() }) {
                cells.forEachIndexed { rowIndex, row ->
                    row.forEachIndexed { column, cell ->
                        val alignment = alignments.getOrElse(column) { MarkyTableAlignment.Start }
                        val base = if (rowIndex == 0) typography.bodyM.copy(fontWeight = FontWeight.SemiBold) else typography.bodyM
                        MarkyMarkdownText(
                            text = cell,
                            style = if (alignment == MarkyTableAlignment.End) base.copy(fontFeatureSettings = "tnum") else base,
                            color = colors.text,
                            textAlign = when (alignment) {
                                MarkyTableAlignment.Start -> TextAlign.Start
                                MarkyTableAlignment.Center -> TextAlign.Center
                                MarkyTableAlignment.End -> TextAlign.End
                            },
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Lays the cells out row by row and draws the header fill and the grid lines between cells. */
@Composable
private fun TableLayout(columns: Int, minWidthPx: Int, content: @Composable () -> Unit) {
    val colors = MarkyTheme.colors
    var columnEdges = IntArray(0)
    var rowEdges = IntArray(0)
    Layout(
        content = content,
        modifier = Modifier.drawBehind {
            if (rowEdges.size < 2) return@drawBehind
            val line = MarkyDimens.hairline.toPx()
            drawRect(colors.surface, Offset.Zero, Size(size.width, rowEdges[1].toFloat()))
            for (i in 1 until rowEdges.size - 1) drawRect(colors.border, Offset(0f, rowEdges[i].toFloat()), Size(size.width, line))
            for (i in 1 until columnEdges.size - 1) drawRect(colors.border, Offset(columnEdges[i].toFloat(), 0f), Size(line, size.height))
        },
    ) { measurables, constraints ->
        val line = MarkyDimens.hairline.roundToPx()
        val rows = measurables.size / columns
        // Cells never wrap: a column is as wide as its widest cell's single line.
        val natural = IntArray(columns) { column -> (0 until rows).maxOf { measurables[it * columns + column].maxIntrinsicWidth(Constraints.Infinity) } }
        val gridLines = line * (columns - 1)
        val target = maxOf(natural.sum() + gridLines, minWidthPx, constraints.minWidth)
        val widths = tableColumnWidths(natural, target - gridLines)
        val heights = IntArray(rows) { row -> (0 until columns).maxOf { measurables[row * columns + it].maxIntrinsicHeight(widths[it]) } }
        columnEdges = IntArray(columns + 1).also { edges ->
            for (i in 0 until columns) edges[i + 1] = edges[i] + widths[i] + if (i < columns - 1) line else 0
        }
        rowEdges = IntArray(rows + 1).also { edges ->
            for (i in 0 until rows) edges[i + 1] = edges[i] + heights[i] + if (i < rows - 1) line else 0
        }
        // Each cell fills its column, so its text alignment applies across the whole cell.
        val sized = measurables.mapIndexed { index, measurable ->
            measurable.measure(Constraints.fixed(widths[index % columns], heights[index / columns]))
        }
        layout(columnEdges.last(), rowEdges.last()) {
            sized.forEachIndexed { index, placeable ->
                placeable.place(columnEdges[index % columns], rowEdges[index / columns])
            }
        }
    }
}

/**
 * Column widths that fill [total]: each column keeps its natural width and gets a share of the
 * spare width in proportion to it (CSS auto table layout with `min-width: 100%`). The widths sum
 * to exactly [total] when it is at least the natural sum.
 */
internal fun tableColumnWidths(natural: IntArray, total: Int): IntArray {
    val sum = natural.sum()
    if (natural.isEmpty() || total <= sum) return natural.copyOf()
    val spare = total - sum
    val widths = IntArray(natural.size)
    var given = 0
    natural.forEachIndexed { i, width ->
        val share = if (sum == 0) spare / natural.size else (spare.toLong() * width / sum).toInt()
        widths[i] = width + share
        given += share
    }
    // Rounding leftovers go to the last column, so the table meets the frame exactly.
    widths[widths.lastIndex] += spare - given
    return widths
}
