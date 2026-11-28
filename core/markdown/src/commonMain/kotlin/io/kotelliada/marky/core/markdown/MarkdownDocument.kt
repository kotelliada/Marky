package io.kotelliada.marky.core.markdown

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

/**
 * Turns a note's raw Markdown (GFM) into the blocks the preview renders. Offsets in the result
 * ([TaskItem.checkboxOffset]) refer to the string passed in, whatever its line endings.
 */
object MarkdownDocument {

    fun parse(markdown: String): List<MarkdownBlock> {
        if (markdown.isBlank()) return emptyList()
        val root = parseMarkdownTree(markdown)
        return DocumentBuilder(markdown, collectLinkDefinitions(root, markdown)).build(root)
    }
}

private class DocumentBuilder(
    private val source: String,
    private val linkDefinitions: Map<String, String>,
) {

    private val inlines = InlineBuilder(source, linkDefinitions)

    fun build(root: ASTNode): List<MarkdownBlock> {
        val entries = mutableListOf<Entry>()
        root.children.forEach { collect(it, entries) }
        return group(entries)
    }

    /** A block, or one list item waiting to be grouped with its neighbours. */
    private sealed interface Entry {
        class Block(val block: MarkdownBlock) : Entry
        class Item(val item: ListItem) : Entry
        class Task(val item: TaskItem) : Entry
    }

    private fun collect(node: ASTNode, out: MutableList<Entry>) {
        val block: MarkdownBlock? = when (node.type) {
            in ATX_LEVELS -> MarkdownBlock.Heading(ATX_LEVELS.getValue(node.type), inlines.of(node.child(MarkdownTokenTypes.ATX_CONTENT)))
            MarkdownElementTypes.SETEXT_1 -> MarkdownBlock.Heading(1, inlines.of(node.child(MarkdownTokenTypes.SETEXT_CONTENT)))
            MarkdownElementTypes.SETEXT_2 -> MarkdownBlock.Heading(2, inlines.of(node.child(MarkdownTokenTypes.SETEXT_CONTENT)))
            MarkdownElementTypes.PARAGRAPH -> inlines.of(node).takeIf { it.isNotEmpty() }?.let { MarkdownBlock.Paragraph(it) }
            MarkdownElementTypes.UNORDERED_LIST, MarkdownElementTypes.ORDERED_LIST -> {
                collectList(node, depth = 0, out)
                null
            }
            MarkdownElementTypes.BLOCK_QUOTE -> quote(node).takeIf { it.isNotEmpty() }?.let { MarkdownBlock.Quote(it) }
            MarkdownElementTypes.CODE_FENCE -> codeFence(node)
            MarkdownElementTypes.CODE_BLOCK -> MarkdownBlock.CodeBlock(language = "", code = indentedCode(node))
            GFMElementTypes.TABLE -> table(node)
            MarkdownTokenTypes.HORIZONTAL_RULE -> MarkdownBlock.HorizontalRule
            MarkdownElementTypes.HTML_BLOCK -> MarkdownBlock.Html(lines(node.text(source)).joinToString("\n").trimEnd())
            MarkdownElementTypes.LINK_DEFINITION, MarkdownTokenTypes.EOL, MarkdownTokenTypes.WHITE_SPACE -> null
            // Anything else (math, stray tokens) shows as written rather than disappearing.
            else -> node.text(source).trim().takeIf { it.isNotEmpty() }?.let {
                MarkdownBlock.Paragraph(listOf(MarkdownInline.Text(it)))
            }
        }
        if (block != null) out += Entry.Block(block)
    }

    private fun collectList(list: ASTNode, depth: Int, out: MutableList<Entry>) {
        val ordered = list.type == MarkdownElementTypes.ORDERED_LIST
        val items = list.children.filter { it.type == MarkdownElementTypes.LIST_ITEM }
        val start = if (ordered) items.firstOrNull()?.child(MarkdownTokenTypes.LIST_NUMBER)?.let(::listNumber) ?: 1 else 1
        items.forEachIndexed { index, item ->
            val paragraphs = item.children.filter { it.type == MarkdownElementTypes.PARAGRAPH }
            val content = joinLines(paragraphs.map { inlines.of(it) }.filter { it.isNotEmpty() })
            val checkBox = item.child(GFMTokenTypes.CHECK_BOX)
            out += when {
                checkBox != null -> Entry.Task(
                    TaskItem(
                        depth = depth,
                        checked = checkBox.text(source).trimStart().startsWith("[x", ignoreCase = true),
                        content = content,
                        checkboxOffset = checkBox.startOffset + checkBox.text(source).indexOf('['),
                    ),
                )
                ordered -> Entry.Item(ListItem.Numbered(depth, number = start.saturatingPlus(index), content = content))
                else -> Entry.Item(ListItem.Bullet(depth, content))
            }
            // Nested lists follow their item one level deeper; other blocks inside the item
            // (code, quotes, tables) follow it as blocks of their own.
            item.children.forEach { child ->
                when (child.type) {
                    MarkdownElementTypes.UNORDERED_LIST, MarkdownElementTypes.ORDERED_LIST -> collectList(child, depth + 1, out)
                    MarkdownElementTypes.PARAGRAPH -> Unit
                    // Markers belong to the item itself; only blocks follow it.
                    else -> if (child.children.isNotEmpty() || child.type == MarkdownTokenTypes.HORIZONTAL_RULE) collect(child, out)
                }
            }
        }
    }

    private fun listNumber(marker: ASTNode): Int =
        marker.text(source).takeWhile { it.isDigit() }.toIntOrNull() ?: 1

    private fun Int.saturatingPlus(other: Int): Int =
        if (this > Int.MAX_VALUE - other) Int.MAX_VALUE else this + other

    /** Groups consecutive items into lists: plain items and task items never share a block. */
    private fun group(entries: List<Entry>): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        val items = mutableListOf<ListItem>()
        val tasks = mutableListOf<TaskItem>()
        fun flush() {
            if (items.isNotEmpty()) blocks += MarkdownBlock.ItemList(items.toList()).also { items.clear() }
            if (tasks.isNotEmpty()) blocks += MarkdownBlock.TaskList(tasks.toList()).also { tasks.clear() }
        }
        entries.forEach { entry ->
            when (entry) {
                is Entry.Item -> {
                    if (tasks.isNotEmpty()) flush()
                    items += entry.item
                }
                is Entry.Task -> {
                    if (items.isNotEmpty()) flush()
                    tasks += entry.item
                }
                is Entry.Block -> {
                    flush()
                    blocks += entry.block
                }
            }
        }
        flush()
        return blocks
    }

    /** The quote's paragraphs, items and nested quotes as lines. */
    private fun quote(node: ASTNode): List<MarkdownInline> {
        val lines = mutableListOf<List<MarkdownInline>>()
        fun walk(container: ASTNode) {
            container.children.forEach { child ->
                when (child.type) {
                    MarkdownElementTypes.PARAGRAPH -> lines += inlines.of(child)
                    in ATX_LEVELS -> lines += inlines.of(child.child(MarkdownTokenTypes.ATX_CONTENT))
                    MarkdownElementTypes.SETEXT_1, MarkdownElementTypes.SETEXT_2 ->
                        lines += inlines.of(child.child(MarkdownTokenTypes.SETEXT_CONTENT))
                    MarkdownElementTypes.CODE_FENCE -> (codeFence(child) as MarkdownBlock.CodeBlock).code
                        .split('\n').forEach { lines += listOf(MarkdownInline.Code(it)) }
                    MarkdownElementTypes.BLOCK_QUOTE,
                    MarkdownElementTypes.UNORDERED_LIST,
                    MarkdownElementTypes.ORDERED_LIST,
                    MarkdownElementTypes.LIST_ITEM,
                    -> walk(child)
                    MarkdownElementTypes.HTML_BLOCK -> lines += listOf(MarkdownInline.Html(child.text(source).trim()))
                    else -> Unit
                }
            }
        }
        walk(node)
        return joinLines(lines.filter { it.isNotEmpty() })
    }

    private fun codeFence(node: ASTNode): MarkdownBlock {
        val language = node.child(MarkdownTokenTypes.FENCE_LANG)?.text(source)?.trim()
            ?.substringBefore(' ')?.let(::decodeMarkdownText).orEmpty()
        val lines = mutableListOf<String>()
        val line = StringBuilder()
        var started = false
        for (child in node.children) {
            when (child.type) {
                // With CRLF the parser may emit `\r` and `\n` as two line ends; count the pair once.
                MarkdownTokenTypes.EOL -> when {
                    child.text(source) == "\r" -> Unit
                    started -> {
                        lines += line.toString()
                        line.clear()
                    }
                    else -> started = true
                }
                MarkdownTokenTypes.CODE_FENCE_CONTENT -> line.append(child.text(source))
                MarkdownTokenTypes.CODE_FENCE_END -> break
                else -> Unit
            }
        }
        if (line.isNotEmpty()) lines += line.toString()
        return MarkdownBlock.CodeBlock(language, lines.joinToString("\n") { it.trimEnd('\r') })
    }

    /** Indented code: each line loses its 4-space (or tab) indent. */
    private fun indentedCode(node: ASTNode): String =
        lines(node.text(source)).joinToString("\n") { line ->
            when {
                line.startsWith("\t") -> line.substring(1)
                else -> line.removePrefix(line.take(4).takeWhile { it == ' ' })
            }
        }.trimEnd('\n')

    private fun table(node: ASTNode): MarkdownBlock.Table {
        val header = node.child(GFMElementTypes.HEADER)?.let(::cells).orEmpty()
        val separator = node.children.firstOrNull { it.type == GFMTokenTypes.TABLE_SEPARATOR && '-' in it.text(source) }
        val alignments = separator?.text(source)?.trim()?.removePrefix("|")?.removeSuffix("|")
            ?.split('|')?.map(::alignment).orEmpty()
        val columns = header.size
        val rows = node.children.filter { it.type == GFMElementTypes.ROW }.map { row ->
            val cells = cells(row)
            List(columns) { cells.getOrElse(it) { emptyList() } }
        }
        return MarkdownBlock.Table(
            alignments = List(columns) { alignments.getOrElse(it) { ColumnAlignment.Start } },
            header = header,
            rows = rows,
        )
    }

    private fun cells(row: ASTNode): List<List<MarkdownInline>> =
        row.children.filter { it.type == GFMTokenTypes.CELL }.map { inlines.of(it) }

    private fun alignment(spec: String): ColumnAlignment {
        val s = spec.trim()
        return when {
            s.startsWith(':') && s.endsWith(':') && s.length > 1 -> ColumnAlignment.Center
            s.endsWith(':') -> ColumnAlignment.End
            else -> ColumnAlignment.Start
        }
    }

    private fun lines(text: String): List<String> = text.split('\n').map { it.trimEnd('\r') }

    private fun joinLines(lines: List<List<MarkdownInline>>): List<MarkdownInline> =
        lines.flatMapIndexed { index, line -> if (index == 0) line else listOf(MarkdownInline.LineBreak) + line }
}

/** Builds inline content from a node's children. */
private class InlineBuilder(
    private val source: String,
    private val linkDefinitions: Map<String, String>,
) {

    /** The inline content of [node], with whitespace collapsed and trimmed at both ends. */
    fun of(node: ASTNode?): List<MarkdownInline> {
        if (node == null) return emptyList()
        return normalize(children(node), trimStart = true, trimEnd = true)
    }

    private fun children(node: ASTNode): List<MarkdownInline> {
        val out = mutableListOf<MarkdownInline>()
        var afterBreak = false
        node.children.forEach { child ->
            // The line end after a hard break is part of the break.
            if (afterBreak && child.type == MarkdownTokenTypes.EOL) {
                afterBreak = false
                return@forEach
            }
            afterBreak = child.type == MarkdownTokenTypes.HARD_LINE_BREAK
            out += inline(child, node.type)
        }
        return out
    }

    private fun inline(node: ASTNode, parent: IElementType): List<MarkdownInline> = when (node.type) {
        MarkdownTokenTypes.WHITE_SPACE, MarkdownTokenTypes.EOL -> listOf(MarkdownInline.Text(" "))
        MarkdownTokenTypes.HARD_LINE_BREAK -> listOf(MarkdownInline.LineBreak)
        MarkdownTokenTypes.EMPH -> if (parent == MarkdownElementTypes.EMPH || parent == MarkdownElementTypes.STRONG) emptyList() else raw(node)
        GFMTokenTypes.TILDE -> if (parent == GFMElementTypes.STRIKETHROUGH) emptyList() else raw(node)
        // Quote markers on continuation lines, and closing `##` sequences, are syntax only.
        MarkdownTokenTypes.BLOCK_QUOTE, MarkdownTokenTypes.ATX_HEADER -> emptyList()
        MarkdownElementTypes.EMPH -> listOf(MarkdownInline.Emphasis(nested(node)))
        MarkdownElementTypes.STRONG -> listOf(MarkdownInline.Strong(nested(node)))
        GFMElementTypes.STRIKETHROUGH -> listOf(MarkdownInline.Strikethrough(nested(node)))
        MarkdownElementTypes.CODE_SPAN -> listOf(MarkdownInline.Code(codeSpan(node)))
        MarkdownElementTypes.INLINE_LINK -> listOf(
            MarkdownInline.Link(
                url = inlineDestination(node),
                children = linkText(node.child(MarkdownElementTypes.LINK_TEXT)),
            ),
        )
        MarkdownElementTypes.FULL_REFERENCE_LINK, MarkdownElementTypes.SHORT_REFERENCE_LINK -> referenceLink(node)
        MarkdownElementTypes.IMAGE -> listOf(MarkdownInline.Image(alt = plain(imageText(node))))
        MarkdownElementTypes.AUTOLINK -> {
            val url = node.children.firstOrNull { it.type != MarkdownTokenTypes.LT && it.type != MarkdownTokenTypes.GT }
                ?.text(source).orEmpty()
            listOf(MarkdownInline.Link(autolinkUrl(url), listOf(MarkdownInline.Text(url))))
        }
        GFMTokenTypes.GFM_AUTOLINK -> {
            val url = node.text(source)
            listOf(MarkdownInline.Link(autolinkUrl(url), listOf(MarkdownInline.Text(url))))
        }
        MarkdownTokenTypes.HTML_TAG -> listOf(MarkdownInline.Html(node.text(source)))
        else -> if (node.children.isEmpty()) raw(node) else children(node)
    }

    private fun nested(node: ASTNode): List<MarkdownInline> = normalize(children(node), trimStart = false, trimEnd = false)

    private fun raw(node: ASTNode): List<MarkdownInline> = listOf(MarkdownInline.Text(decodeMarkdownText(node.text(source))))

    /** Between the opening and closing backticks; one space is stripped from each side when both have one. */
    private fun codeSpan(node: ASTNode): String {
        val ticks = node.children.filter { it.type == MarkdownTokenTypes.BACKTICK }
        if (ticks.size < 2) return node.text(source)
        val content = source.substring(ticks.first().endOffset, ticks.last().startOffset)
            .replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        return if (content.length >= 2 && content.first() == ' ' && content.last() == ' ' && content.isNotBlank()) {
            content.substring(1, content.length - 1)
        } else {
            content
        }
    }

    private fun linkText(node: ASTNode?): List<MarkdownInline> {
        if (node == null) return emptyList()
        val inner = node.children.filterNot { it.type == MarkdownTokenTypes.LBRACKET || it.type == MarkdownTokenTypes.RBRACKET }
        val out = mutableListOf<MarkdownInline>()
        inner.forEach { out += inline(it, node.type) }
        return normalize(out, trimStart = false, trimEnd = false)
    }

    private fun imageText(node: ASTNode): List<MarkdownInline> {
        val link = node.children.firstOrNull { it.type != MarkdownTokenTypes.EXCLAMATION_MARK } ?: return emptyList()
        val label = link.child(MarkdownElementTypes.LINK_TEXT) ?: link.child(MarkdownElementTypes.LINK_LABEL)
        return linkText(label)
    }

    private fun referenceLink(node: ASTNode): List<MarkdownInline> {
        val label = node.child(MarkdownElementTypes.LINK_LABEL)
        val url = label?.let { linkDefinitions[normalizeLabel(it.text(source))] }
            ?: return raw(node)
        val text = node.child(MarkdownElementTypes.LINK_TEXT) ?: label
        return listOf(MarkdownInline.Link(url, linkText(text)))
    }

    /** The destination node, or, for `<…>` destinations the parser leaves as tokens, the text between the parentheses. */
    private fun inlineDestination(link: ASTNode): String {
        link.child(MarkdownElementTypes.LINK_DESTINATION)?.let { return decodeMarkdownText(it.text(source).trim().removePrefix("<").removeSuffix(">")) }
        val open = link.child(MarkdownTokenTypes.LPAREN) ?: return ""
        val close = link.children.lastOrNull { it.type == MarkdownTokenTypes.RPAREN } ?: return ""
        val inside = source.substring(open.endOffset, close.startOffset).trim()
        val url = if (inside.startsWith("<")) inside.substring(1).substringBefore('>') else inside.substringBefore(' ')
        return decodeMarkdownText(url)
    }

    private fun plain(content: List<MarkdownInline>): String = buildString {
        fun walk(items: List<MarkdownInline>) {
            items.forEach {
                when (it) {
                    is MarkdownInline.Text -> append(it.text)
                    is MarkdownInline.Code -> append(it.code)
                    is MarkdownInline.Strong -> walk(it.children)
                    is MarkdownInline.Emphasis -> walk(it.children)
                    is MarkdownInline.Strikethrough -> walk(it.children)
                    is MarkdownInline.Link -> walk(it.children)
                    is MarkdownInline.Image -> append(it.alt)
                    is MarkdownInline.Html -> append(it.source)
                    MarkdownInline.LineBreak -> append(' ')
                }
            }
        }
        walk(content)
    }.trim()
}

/**
 * Merges neighbouring text, collapses runs of whitespace to one space, and trims the ends of the
 * content and the text around line breaks.
 */
private fun normalize(items: List<MarkdownInline>, trimStart: Boolean, trimEnd: Boolean): List<MarkdownInline> {
    val merged = mutableListOf<MarkdownInline>()
    items.forEach { item ->
        val last = merged.lastOrNull()
        if (item is MarkdownInline.Text && last is MarkdownInline.Text) {
            merged[merged.lastIndex] = MarkdownInline.Text(last.text + item.text)
        } else {
            merged += item
        }
    }
    val collapsed = merged.mapIndexed { index, item ->
        if (item !is MarkdownInline.Text) return@mapIndexed item
        var text = item.text.replace(Whitespace, " ")
        if ((trimStart && index == 0) || merged.getOrNull(index - 1) == MarkdownInline.LineBreak) text = text.trimStart()
        if ((trimEnd && index == merged.lastIndex) || merged.getOrNull(index + 1) == MarkdownInline.LineBreak) text = text.trimEnd()
        MarkdownInline.Text(text)
    }
    return collapsed.filterNot { it is MarkdownInline.Text && it.text.isEmpty() }
}

private val Whitespace = Regex("[ \\t\\r\\n\\u000B\\u000C]+")

/** `www.` links get http, bare emails become mailto links. */
private fun autolinkUrl(url: String): String = when {
    "://" in url || url.startsWith("mailto:", ignoreCase = true) -> url
    url.startsWith("www.", ignoreCase = true) -> "http://$url"
    '@' in url -> "mailto:$url"
    else -> url
}

internal fun collectLinkDefinitions(root: ASTNode, source: String): Map<String, String> {
    val definitions = mutableMapOf<String, String>()
    fun walk(node: ASTNode) {
        if (node.type == MarkdownElementTypes.LINK_DEFINITION) {
            val label = node.child(MarkdownElementTypes.LINK_LABEL)?.text(source)
            val url = node.child(MarkdownElementTypes.LINK_DESTINATION)?.text(source)
                ?.trim()?.removePrefix("<")?.removeSuffix(">")
            if (label != null && url != null) definitions.getOrPut(normalizeLabel(label)) { decodeMarkdownText(url) }
        } else {
            node.children.forEach(::walk)
        }
    }
    walk(root)
    return definitions
}

/** Reference labels match case-insensitively with whitespace collapsed (CommonMark). */
internal fun normalizeLabel(label: String): String =
    label.trim().removePrefix("[").removeSuffix("]").trim().replace(Whitespace, " ").lowercase()

private fun ASTNode.child(type: IElementType): ASTNode? = children.firstOrNull { it.type == type }

private val ATX_LEVELS: Map<IElementType, Int> = mapOf(
    MarkdownElementTypes.ATX_1 to 1,
    MarkdownElementTypes.ATX_2 to 2,
    MarkdownElementTypes.ATX_3 to 3,
    MarkdownElementTypes.ATX_4 to 4,
    MarkdownElementTypes.ATX_5 to 5,
    MarkdownElementTypes.ATX_6 to 6,
)
