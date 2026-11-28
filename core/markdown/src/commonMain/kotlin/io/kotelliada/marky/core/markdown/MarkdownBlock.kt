package io.kotelliada.marky.core.markdown

/**
 * One block of a note's preview, in reading order. Built by [MarkdownDocument.parse]; the
 * preview renders each block with the matching Margin node.
 */
sealed interface MarkdownBlock {

    /** `#` to `######`, or a Setext heading (`===` is level 1, `---` level 2). */
    data class Heading(val level: Int, val content: List<MarkdownInline>) : MarkdownBlock

    data class Paragraph(val content: List<MarkdownInline>) : MarkdownBlock

    /**
     * Consecutive bulleted and numbered items, nested ones included (see [ListItem.depth]).
     * Task items never appear here; they form a [TaskList].
     */
    data class ItemList(val items: List<ListItem>) : MarkdownBlock

    /** Consecutive task items (`- [ ]`, `- [x]`). */
    data class TaskList(val items: List<TaskItem>) : MarkdownBlock

    /** Everything inside the quote, one line per paragraph or item, joined by [MarkdownInline.LineBreak]. */
    data class Quote(val content: List<MarkdownInline>) : MarkdownBlock

    /** A fenced or indented code block. [language] is the fence's first word, or empty. */
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock

    /** Every row has exactly as many cells as [header]. */
    data class Table(
        val alignments: List<ColumnAlignment>,
        val header: List<List<MarkdownInline>>,
        val rows: List<List<List<MarkdownInline>>>,
    ) : MarkdownBlock

    data object HorizontalRule : MarkdownBlock

    /** Raw HTML, shown as written and never interpreted. */
    data class Html(val source: String) : MarkdownBlock
}

sealed interface ListItem {
    /** 0 is top level; each nested list adds one. */
    val depth: Int
    val content: List<MarkdownInline>

    data class Bullet(override val depth: Int, override val content: List<MarkdownInline>) : ListItem

    data class Numbered(override val depth: Int, val number: Int, override val content: List<MarkdownInline>) : ListItem
}

/**
 * @property checkboxOffset index of the `[` of this item's checkbox in the parsed source; pass it
 *   to [MarkdownTasks.toggle] to tick or untick the item.
 */
data class TaskItem(
    val depth: Int,
    val checked: Boolean,
    val content: List<MarkdownInline>,
    val checkboxOffset: Int,
)

enum class ColumnAlignment { Start, Center, End }

/** Inline content: text with formatting nested inside it. */
sealed interface MarkdownInline {
    data class Text(val text: String) : MarkdownInline

    data class Strong(val children: List<MarkdownInline>) : MarkdownInline

    data class Emphasis(val children: List<MarkdownInline>) : MarkdownInline

    data class Strikethrough(val children: List<MarkdownInline>) : MarkdownInline

    data class Code(val code: String) : MarkdownInline

    data class Link(val url: String, val children: List<MarkdownInline>) : MarkdownInline

    /** Images are not loaded; only [alt] shows. An empty [alt] is shown as a placeholder word. */
    data class Image(val alt: String) : MarkdownInline

    /** An inline HTML tag, shown as written. */
    data class Html(val source: String) : MarkdownInline

    /** A hard line break (two trailing spaces or a backslash), or a line inside a quote. */
    data object LineBreak : MarkdownInline
}
