package io.kotelliada.marky.core.markdown

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode

/** What the formatting toolbar can apply, in toolbar order. */
enum class MarkdownFormat { Heading, Bold, Italic, BulletedList, NumberedList, Checklist, Quote, CodeBlock, Link }

/** Text and selection after a formatting change. A collapsed selection is the caret. */
data class FormattedText(val text: String, val selectionStart: Int, val selectionEnd: Int)

/**
 * The formatting toolbar's edits. Each types the same Markdown a person could type by hand:
 *
 * - **Bold / Italic** wrap the selection in `**` / `*` (each selected line separately, without
 *   surrounding spaces) and unwrap it when it already has that format. With no selection they
 *   insert the pair with the caret between.
 * - **Heading / Bulleted / Numbered / Checklist / Quote** toggle `## `, `- `, `1. ` (counting per
 *   line), `- [ ] ` or `> ` on every selected line. A list marker replaces another list or heading
 *   marker rather than stacking on it.
 * - **Code block** puts fences on their own lines around the selected lines, or removes the
 *   fences of the block the selection is in. On an empty line it inserts an empty block with the
 *   caret inside.
 * - **Link** turns the selection into `[selection](https://)` with the caret after `https://`,
 *   or inserts `[](https://)` with the caret between the brackets. Inside a link it removes the
 *   link and keeps its text.
 *
 * Selections may be reversed or out of range; they are ordered and clamped first.
 */
object MarkdownFormatting {

    fun apply(format: MarkdownFormat, text: String, selectionStart: Int, selectionEnd: Int): FormattedText {
        val selection = Selection.of(text, selectionStart, selectionEnd)
        return when (format) {
            MarkdownFormat.Bold -> toggleInline(text, selection, MarkdownElementTypes.STRONG, "**")
            MarkdownFormat.Italic -> toggleInline(text, selection, MarkdownElementTypes.EMPH, "*")
            MarkdownFormat.Link -> toggleLink(text, selection)
            MarkdownFormat.CodeBlock -> toggleCodeBlock(text, selection)
            MarkdownFormat.Heading,
            MarkdownFormat.BulletedList,
            MarkdownFormat.NumberedList,
            MarkdownFormat.Checklist,
            MarkdownFormat.Quote,
            -> toggleLines(text, selection, format)
        }
    }

    /** The formats the selection already has: the toolbar shows these tools as active. */
    fun activeFormats(text: String, selectionStart: Int, selectionEnd: Int): Set<MarkdownFormat> {
        val selection = Selection.of(text, selectionStart, selectionEnd)
        val root = parseMarkdownTree(text)
        val active = mutableSetOf<MarkdownFormat>()
        if (innermost(root, selection, MarkdownElementTypes.STRONG) != null) active += MarkdownFormat.Bold
        if (innermost(root, selection, MarkdownElementTypes.EMPH) != null) active += MarkdownFormat.Italic
        if (link(root, selection) != null) active += MarkdownFormat.Link
        if (codeFence(root, selection) != null) active += MarkdownFormat.CodeBlock
        val lines = targetLines(text, selection).map { parseLine(text, it) }.filterNot { it.isBlank }
        if (lines.isNotEmpty()) {
            if (lines.all { it.quote.isNotEmpty() }) active += MarkdownFormat.Quote
            if (lines.all { it.marker is Marker.Heading }) active += MarkdownFormat.Heading
            if (lines.all { it.marker is Marker.Bullet }) active += MarkdownFormat.BulletedList
            if (lines.all { it.marker is Marker.Numbered }) active += MarkdownFormat.NumberedList
            if (lines.all { it.marker is Marker.Task }) active += MarkdownFormat.Checklist
        }
        return active
    }

    // ---------- Bold and italic ----------

    private fun toggleInline(text: String, selection: Selection, type: IElementType, delimiter: String): FormattedText {
        val node = innermost(parseMarkdownTree(text), selection, type)
        if (node != null) {
            val (contentStart, contentEnd) = contentRange(node)
            return remove(text, selection, listOf(node.startOffset until contentStart, contentEnd until node.endOffset))
        }
        if (selection.isEmpty) {
            val inserted = text.substring(0, selection.start) + delimiter + delimiter + text.substring(selection.start)
            val caret = selection.start + delimiter.length
            return FormattedText(inserted, caret, caret)
        }
        // Wrap each selected line's text on its own, leaving surrounding spaces outside the markers:
        // `** word **` and a pair spanning a blank line are not emphasis.
        val segments = lineSegments(text, selection)
        if (segments.isEmpty()) return FormattedText(text, selection.start, selection.end)
        val insertions = segments.flatMap { listOf(it.first to delimiter, it.last + 1 to delimiter) }
        val result = insert(text, insertions)
        val first = segments.first().first
        val last = segments.last().last + 1
        val before = insertions.count { it.first <= first } * delimiter.length
        val beforeEnd = insertions.count { it.first < last } * delimiter.length
        return FormattedText(result, first + before, last + beforeEnd)
    }

    /** The trimmed, non-blank part of the selection on each line it touches. */
    private fun lineSegments(text: String, selection: Selection): List<IntRange> {
        val segments = mutableListOf<IntRange>()
        var lineStart = selection.start
        while (lineStart <= selection.end) {
            val newline = text.indexOf('\n', lineStart).let { if (it == -1 || it > selection.end) selection.end else it }
            var start = lineStart
            var end = newline
            while (start < end && text[start].isWhitespace()) start++
            while (end > start && text[end - 1].isWhitespace()) end--
            if (end > start) segments += start until end
            lineStart = newline + 1
        }
        return segments
    }

    private fun contentRange(node: ASTNode): Pair<Int, Int> {
        val children = node.children
        val first = children.indexOfFirst { it.type != MarkdownTokenTypes.EMPH }
        val last = children.indexOfLast { it.type != MarkdownTokenTypes.EMPH }
        if (first == -1) return node.startOffset to node.startOffset
        return children[first].startOffset to children[last].endOffset
    }

    // ---------- Link ----------

    private fun toggleLink(text: String, selection: Selection): FormattedText {
        val node = link(parseMarkdownTree(text), selection)
        if (node != null) {
            val label = node.children.first { it.type == MarkdownElementTypes.LINK_TEXT }
            val inner = (label.startOffset + 1) until (label.endOffset - 1)
            val unwrapped = text.substring(0, node.startOffset) + text.substring(inner.first, inner.last + 1) + text.substring(node.endOffset)
            return FormattedText(unwrapped, node.startOffset, node.startOffset + (inner.last + 1 - inner.first))
        }
        val segment = lineSegments(text, selection).let { segments ->
            if (segments.isEmpty()) null else segments.first().first until segments.last().last + 1
        }
        if (selection.isEmpty || segment == null) {
            val at = selection.start
            val inserted = text.substring(0, at) + "[]($LinkPlaceholder)" + text.substring(at)
            return FormattedText(inserted, at + 1, at + 1)
        }
        val label = text.substring(segment.first, segment.last + 1)
        val replaced = text.substring(0, segment.first) + "[$label]($LinkPlaceholder)" + text.substring(segment.last + 1)
        val caret = segment.first + 1 + label.length + 2 + LinkPlaceholder.length
        return FormattedText(replaced, caret, caret)
    }

    private const val LinkPlaceholder = "https://"

    // ---------- Code block ----------

    private fun toggleCodeBlock(text: String, selection: Selection): FormattedText {
        val fence = codeFence(parseMarkdownTree(text), selection)
        if (fence != null) {
            val removals = mutableListOf<IntRange>()
            val startLine = lineAt(text, fence.startOffset)
            removals += startLine.first until minOf(startLine.last + 2, text.length) // the line and its newline
            val end = fence.children.lastOrNull { it.type == MarkdownTokenTypes.CODE_FENCE_END }
            if (end != null) {
                val endLine = lineAt(text, end.startOffset)
                removals += (endLine.first - 1).coerceAtLeast(startLine.last + 2) until endLine.last + 1 // its newline and the line
            }
            return remove(text, selection, removals)
        }
        val lines = targetLines(text, selection)
        val first = lines.first()
        val last = lines.last()
        if (lines.size == 1 && text.substring(first.first, first.last + 1).isBlank()) {
            val replaced = text.substring(0, first.first) + "```\n\n```" + text.substring(first.last + 1)
            val caret = first.first + 4
            return FormattedText(replaced, caret, caret)
        }
        val result = text.substring(0, first.first) + "```\n" + text.substring(first.first, last.last + 1) + "\n```" + text.substring(last.last + 1)
        return FormattedText(result, selection.start + 4, minOf(selection.end, last.last + 1) + 4)
    }

    // ---------- Line prefixes ----------

    private fun toggleLines(text: String, selection: Selection, format: MarkdownFormat): FormattedText {
        val ranges = targetLines(text, selection)
        val parsed = ranges.map { parseLine(text, it) }
        val content = parsed.filterNot { it.isBlank }
        val onlyBlank = content.isEmpty()
        val active = !onlyBlank && when (format) {
            MarkdownFormat.Quote -> content.all { it.quote.isNotEmpty() }
            MarkdownFormat.Heading -> content.all { it.marker is Marker.Heading }
            MarkdownFormat.BulletedList -> content.all { it.marker is Marker.Bullet }
            MarkdownFormat.NumberedList -> content.all { it.marker is Marker.Numbered }
            MarkdownFormat.Checklist -> content.all { it.marker is Marker.Task }
            else -> error("$format is not a line format")
        }
        var number = 0
        val updated = parsed.map { line ->
            // In a multi-line selection blank lines stay as they are, except inside a quote.
            if (line.isBlank && !onlyBlank) {
                return@map when {
                    format != MarkdownFormat.Quote -> line
                    active -> line.copy(quote = "")
                    parsed.size > 1 -> line.copy(quote = ">")
                    else -> line
                }
            }
            when (format) {
                MarkdownFormat.Quote -> line.copy(quote = if (active) "" else line.quote.ifEmpty { "> " })
                MarkdownFormat.Heading -> if (active) line.copy(marker = null) else line.copy(indent = "", marker = Marker.Heading("## "))
                MarkdownFormat.BulletedList -> line.copy(marker = if (active) null else Marker.Bullet("- "))
                MarkdownFormat.NumberedList -> line.copy(marker = if (active) null else Marker.Numbered("${++number}. "))
                MarkdownFormat.Checklist -> line.copy(marker = if (active) null else line.marker as? Marker.Task ?: Marker.Task("- [ ] "))
                else -> line
            }
        }
        return replaceLines(text, selection, ranges, parsed, updated)
    }

    /** Replaces each line's prefix and maps the selection: positions in the text keep their place, positions in a prefix move after it. */
    private fun replaceLines(
        text: String,
        selection: Selection,
        ranges: List<IntRange>,
        before: List<Line>,
        after: List<Line>,
    ): FormattedText {
        val out = StringBuilder()
        var cursor = 0
        var shift = 0
        var start = selection.start
        var end = selection.end
        val selStart = selection.start
        val selEnd = selection.end
        ranges.forEachIndexed { index, range ->
            out.append(text, cursor, range.first)
            val oldPrefix = before[index].prefix.length
            val newPrefix = after[index].prefix
            out.append(newPrefix).append(before[index].content)
            fun map(position: Int): Int {
                val column = position - range.first
                return range.first + shift + if (column >= oldPrefix) column - oldPrefix + newPrefix.length else newPrefix.length
            }
            if (selStart in range.first..range.last + 1) start = map(selStart)
            if (selEnd in range.first..range.last + 1) end = map(selEnd)
            shift += newPrefix.length - oldPrefix
            cursor = range.last + 1
        }
        out.append(text, cursor, text.length)
        if (selEnd > ranges.last().last + 1) end = selEnd + shift
        return FormattedText(out.toString(), start, maxOf(start, end))
    }

    /** One line split into its Markdown prefix and its text. */
    private data class Line(val quote: String, val indent: String, val marker: Marker?, val content: String) {
        val prefix: String get() = quote + indent + (marker?.text ?: "")
        val isBlank: Boolean get() = marker == null && content.isBlank()
    }

    private sealed interface Marker {
        val text: String

        data class Heading(override val text: String) : Marker
        data class Bullet(override val text: String) : Marker
        data class Numbered(override val text: String) : Marker
        data class Task(override val text: String) : Marker
    }

    private fun parseLine(text: String, range: IntRange): Line {
        val line = text.substring(range.first, range.last + 1)
        var i = 0
        val quote = QuotePrefix.find(line)?.value.orEmpty()
        i += quote.length
        val indent = line.substring(i).takeWhile { it == ' ' || it == '\t' }
        i += indent.length
        val rest = line.substring(i)
        val marker = HeadingMarker.find(rest)?.let { Marker.Heading(it.value) }
            ?: TaskMarker.find(rest)?.let { Marker.Task(it.value) }
            ?: BulletMarker.find(rest)?.let { Marker.Bullet(it.value) }
            ?: NumberedMarker.find(rest)?.let { Marker.Numbered(it.value) }
        return Line(quote, indent, marker, rest.substring(marker?.text?.length ?: 0))
    }

    private val QuotePrefix = Regex("^ {0,3}> ?")
    private val HeadingMarker = Regex("^#{1,6}(?: |$)")
    private val TaskMarker = Regex("^(?:[-*+]|\\d{1,9}[.)]) \\[[ xX]\\](?: |$)")
    private val BulletMarker = Regex("^[-*+](?: |$)")
    private val NumberedMarker = Regex("^\\d{1,9}[.)](?: |$)")

    // ---------- Selection and lines ----------

    private class Selection(val start: Int, val end: Int) {
        val isEmpty: Boolean get() = start == end

        companion object {
            fun of(text: String, a: Int, b: Int): Selection {
                val start = snap(text, minOf(a, b).coerceIn(0, text.length), forward = false)
                val end = snap(text, maxOf(a, b).coerceIn(0, text.length), forward = true)
                return Selection(start, end)
            }

            /** Never between the two halves of a surrogate pair: the selection widens to the whole character. */
            private fun snap(text: String, index: Int, forward: Boolean): Int {
                val splitsPair = index in 1 until text.length && text[index].isLowSurrogate() && text[index - 1].isHighSurrogate()
                return if (!splitsPair) index else if (forward) index + 1 else index - 1
            }
        }
    }

    /** The line containing [offset], without its newline. */
    private fun lineAt(text: String, offset: Int): IntRange {
        val start = text.lastIndexOf('\n', (offset - 1).coerceAtLeast(0)).let { if (offset == 0 || it == -1) 0 else it + 1 }
        val end = text.indexOf('\n', offset).let { if (it == -1) text.length else it }
        return start until end
    }

    /** Lines the selection touches. A selection ending at the very start of a line doesn't include that line. */
    private fun targetLines(text: String, selection: Selection): List<IntRange> {
        val lines = mutableListOf<IntRange>()
        var line = lineAt(text, selection.start)
        val lastOffset = if (!selection.isEmpty && selection.end > 0 && text[selection.end - 1] == '\n') selection.end - 1 else selection.end
        while (true) {
            lines += line
            if (line.last + 1 >= lastOffset || line.last + 1 >= text.length) break
            line = lineAt(text, line.last + 2)
        }
        return lines
    }

    // ---------- Tree lookups ----------

    /** The smallest [type] node the selection is in: strictly inside for a caret, within for a selection. */
    private fun innermost(root: ASTNode, selection: Selection, type: IElementType, excludeUnder: IElementType? = null): ASTNode? {
        var found: ASTNode? = null
        fun walk(node: ASTNode, parent: ASTNode?) {
            if (!encloses(node, selection)) return
            if (node.type == type && (excludeUnder == null || parent?.type != excludeUnder)) found = node
            node.children.forEach { walk(it, node) }
        }
        walk(root, null)
        return found
    }

    private fun encloses(node: ASTNode, selection: Selection): Boolean =
        if (selection.isEmpty) {
            node.startOffset < selection.start && selection.start < node.endOffset || node.type == MarkdownElementTypes.MARKDOWN_FILE
        } else {
            node.startOffset <= selection.start && selection.end <= node.endOffset
        }

    /** An inline link the selection is in; the link inside an image doesn't count. */
    private fun link(root: ASTNode, selection: Selection): ASTNode? =
        innermost(root, selection, MarkdownElementTypes.INLINE_LINK, excludeUnder = MarkdownElementTypes.IMAGE)
            ?.takeIf { node -> node.children.any { it.type == MarkdownElementTypes.LINK_TEXT } }

    private fun codeFence(root: ASTNode, selection: Selection): ASTNode? {
        // A caret on the fence line itself counts as inside the block.
        var found: ASTNode? = null
        fun walk(node: ASTNode) {
            if (node.type == MarkdownElementTypes.CODE_FENCE &&
                node.startOffset <= selection.start && selection.end <= node.endOffset
            ) {
                found = node
                return
            }
            if (node.startOffset <= selection.start && selection.end <= node.endOffset) node.children.forEach(::walk)
        }
        walk(root)
        return found
    }

    // ---------- Editing helpers ----------

    private fun insert(text: String, insertions: List<Pair<Int, String>>): String {
        val sorted = insertions.sortedBy { it.first }
        val out = StringBuilder(text.length + sorted.sumOf { it.second.length })
        var cursor = 0
        sorted.forEach { (at, value) ->
            out.append(text, cursor, at).append(value)
            cursor = at
        }
        return out.append(text, cursor, text.length).toString()
    }

    /** Removes non-overlapping [ranges]; selection ends inside a removed range move to where it was. */
    private fun remove(text: String, selection: Selection, ranges: List<IntRange>): FormattedText {
        val sorted = ranges.filter { !it.isEmpty() }.sortedBy { it.first }
        val out = StringBuilder(text.length)
        var cursor = 0
        sorted.forEach { range ->
            out.append(text, cursor, range.first)
            cursor = range.last + 1
        }
        out.append(text, cursor, text.length)
        fun map(position: Int): Int = position - sorted.sumOf { range ->
            when {
                position > range.last -> range.last + 1 - range.first
                position > range.first -> position - range.first
                else -> 0
            }
        }
        return FormattedText(out.toString(), map(selection.start), map(selection.end))
    }
}
