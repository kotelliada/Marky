package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import io.kotelliada.marky.core.designsystem.components.MarkyChecklistItem
import io.kotelliada.marky.core.designsystem.markdown.MarkyCodeBlock
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownBulletItem
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownColumn
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownHeading
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownHtmlBlock
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownList
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownNumberedItem
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownParagraph
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownQuote
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownRule
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownStyles
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownTable
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownTaskList
import io.kotelliada.marky.core.designsystem.markdown.MarkyTableAlignment
import io.kotelliada.marky.core.designsystem.markdown.markyMarkdownStyles
import io.kotelliada.marky.core.designsystem.markdown.taskIndent
import io.kotelliada.marky.core.markdown.ColumnAlignment
import io.kotelliada.marky.core.markdown.ListItem
import io.kotelliada.marky.core.markdown.MarkdownBlock
import io.kotelliada.marky.core.markdown.MarkdownInline
import io.kotelliada.marky.feature.note.presentation.resources.Res
import io.kotelliada.marky.feature.note.presentation.resources.image
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The note body in Preview: each block as its Margin node. Ticking a task calls [onTaskToggle]
 * with its checkbox offset; links open in the browser; code blocks copy to the clipboard.
 */
@Composable
internal fun MarkdownPreview(
    blocks: List<MarkdownBlock>,
    onTaskToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val styles = markyMarkdownStyles()
    val imageFallback = stringResource(Res.string.image)
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    MarkyMarkdownColumn(modifier) {
        blocks.forEachIndexed { index, block ->
            key(index) {
                Block(
                    block = block,
                    isFirst = index == 0,
                    text = { remember(it, styles, imageFallback) { it.toAnnotatedString(styles, imageFallback) } },
                    styles = styles,
                    onTaskToggle = onTaskToggle,
                    onCopy = { code -> scope.launch { clipboard.setClipEntry(plainTextClipEntry(code)) } },
                )
            }
        }
    }
}

@Composable
private fun Block(
    block: MarkdownBlock,
    isFirst: Boolean,
    text: @Composable (List<MarkdownInline>) -> androidx.compose.ui.text.AnnotatedString,
    styles: MarkyMarkdownStyles,
    onTaskToggle: (Int) -> Unit,
    onCopy: (String) -> Unit,
) {
    when (block) {
        is MarkdownBlock.Heading -> MarkyMarkdownHeading(block.level, text(block.content), isFirst = isFirst)
        is MarkdownBlock.Paragraph -> MarkyMarkdownParagraph(text(block.content))
        is MarkdownBlock.ItemList -> MarkyMarkdownList {
            block.items.forEach { item ->
                when (item) {
                    is ListItem.Bullet -> MarkyMarkdownBulletItem(text(item.content), depth = item.depth)
                    is ListItem.Numbered -> MarkyMarkdownNumberedItem(item.number, text(item.content), depth = item.depth)
                }
            }
        }
        is MarkdownBlock.TaskList -> MarkyMarkdownTaskList {
            block.items.forEach { task ->
                key(task.checkboxOffset) {
                    MarkyChecklistItem(
                        text = text(task.content),
                        checked = task.checked,
                        onCheckedChange = { onTaskToggle(task.checkboxOffset) },
                        modifier = Modifier.padding(start = taskIndent(task.depth)),
                    )
                }
            }
        }
        is MarkdownBlock.Quote -> MarkyMarkdownQuote(text(block.content))
        is MarkdownBlock.CodeBlock -> MarkyCodeBlock(
            code = remember(block.code, styles) { highlightedCode(block.code, styles) },
            language = block.language,
            onCopyClick = { onCopy(block.code) },
        )
        is MarkdownBlock.Table -> MarkyMarkdownTable(
            header = block.header.map { text(it) },
            rows = block.rows.map { row -> row.map { text(it) } },
            alignments = block.alignments.map { it.toMarky() },
        )
        MarkdownBlock.HorizontalRule -> MarkyMarkdownRule()
        is MarkdownBlock.Html -> MarkyMarkdownHtmlBlock(block.source)
    }
}

private fun ColumnAlignment.toMarky(): MarkyTableAlignment = when (this) {
    ColumnAlignment.Start -> MarkyTableAlignment.Start
    ColumnAlignment.Center -> MarkyTableAlignment.Center
    ColumnAlignment.End -> MarkyTableAlignment.End
}
