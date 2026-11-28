package io.kotelliada.marky.core.markdown

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

/** What a range of raw Markdown is, for tinting the editor (design: `.mk-editor .mk-syn*`). */
enum class SyntaxKind {
    /** Markers: `#`, `-`, `1.`, `[ ]`, `>`, `*`, `**`, `~~`, backticks, link brackets, fences, rules, table pipes. */
    Syntax,

    /** Heading text after the `#` marker. */
    Heading,
    Strong,
    Emphasis,
    Strikethrough,

    /** The text of a link or image, between the brackets. */
    LinkText,

    /** A link destination or bare URL. */
    Url,

    /** The lines inside a code block. */
    Fence,

    /** Raw HTML tags and blocks. */
    Html,
}

/** [range] indexes the source passed to [MarkdownSyntax.spans]; ranges of different kinds may nest. */
data class SyntaxSpan(val kind: SyntaxKind, val range: IntRange)

object MarkdownSyntax {

    /**
     * Every syntax range in [markdown], sorted by start. Offsets are 1:1 with [markdown], so the
     * spans can style the editor's text directly.
     */
    fun spans(markdown: String): List<SyntaxSpan> {
        if (markdown.isEmpty()) return emptyList()
        val out = mutableListOf<SyntaxSpan>()
        val root = parseMarkdownTree(markdown)
        SpanCollector(markdown, collectLinkDefinitions(root, markdown).keys, out).visit(root, parent = null)
        return out.sortedWith(compareBy<SyntaxSpan> { it.range.first }.thenByDescending { it.range.last })
    }
}

private class SpanCollector(
    private val source: String,
    private val definedLabels: Set<String>,
    private val out: MutableList<SyntaxSpan>,
) {

    fun visit(node: ASTNode, parent: IElementType?) {
        when (node.type) {
            // `[word]` with no matching definition is plain text, as in the preview.
            MarkdownElementTypes.SHORT_REFERENCE_LINK, MarkdownElementTypes.FULL_REFERENCE_LINK -> {
                val label = node.children.firstOrNull { it.type == MarkdownElementTypes.LINK_LABEL }
                if (label == null || normalizeLabel(label.text(source)) !in definedLabels) return
            }
            MarkdownTokenTypes.ATX_HEADER,
            MarkdownTokenTypes.SETEXT_1,
            MarkdownTokenTypes.SETEXT_2,
            MarkdownTokenTypes.LIST_BULLET,
            MarkdownTokenTypes.LIST_NUMBER,
            GFMTokenTypes.CHECK_BOX,
            MarkdownTokenTypes.BLOCK_QUOTE,
            MarkdownTokenTypes.HORIZONTAL_RULE,
            GFMTokenTypes.TABLE_SEPARATOR,
            MarkdownTokenTypes.CODE_FENCE_START,
            MarkdownTokenTypes.FENCE_LANG,
            MarkdownTokenTypes.CODE_FENCE_END,
            MarkdownTokenTypes.BACKTICK,
            MarkdownTokenTypes.EXCLAMATION_MARK,
            -> add(SyntaxKind.Syntax, node, trim = true)

            MarkdownTokenTypes.LBRACKET, MarkdownTokenTypes.RBRACKET,
            MarkdownTokenTypes.LPAREN, MarkdownTokenTypes.RPAREN,
            -> if (parent in LINK_PARTS) add(SyntaxKind.Syntax, node)

            MarkdownTokenTypes.EMPH -> if (parent == MarkdownElementTypes.EMPH || parent == MarkdownElementTypes.STRONG) add(SyntaxKind.Syntax, node)
            GFMTokenTypes.TILDE -> if (parent == GFMElementTypes.STRIKETHROUGH) add(SyntaxKind.Syntax, node)

            MarkdownTokenTypes.ATX_CONTENT, MarkdownTokenTypes.SETEXT_CONTENT -> add(SyntaxKind.Heading, node, trim = true)
            MarkdownElementTypes.EMPH -> addInner(SyntaxKind.Emphasis, node, MarkdownTokenTypes.EMPH)
            MarkdownElementTypes.STRONG -> addInner(SyntaxKind.Strong, node, MarkdownTokenTypes.EMPH)
            GFMElementTypes.STRIKETHROUGH -> addInner(SyntaxKind.Strikethrough, node, GFMTokenTypes.TILDE)
            MarkdownElementTypes.LINK_TEXT, MarkdownElementTypes.LINK_LABEL ->
                addInner(SyntaxKind.LinkText, node, MarkdownTokenTypes.LBRACKET, MarkdownTokenTypes.RBRACKET)
            MarkdownElementTypes.LINK_DESTINATION, GFMTokenTypes.GFM_AUTOLINK -> {
                add(SyntaxKind.Url, node)
                return
            }
            MarkdownTokenTypes.AUTOLINK, MarkdownTokenTypes.EMAIL_AUTOLINK -> add(SyntaxKind.Url, node)
            MarkdownTokenTypes.LT, MarkdownTokenTypes.GT -> if (parent == MarkdownElementTypes.AUTOLINK) add(SyntaxKind.Syntax, node)
            MarkdownTokenTypes.CODE_FENCE_CONTENT, MarkdownTokenTypes.CODE_LINE -> add(SyntaxKind.Fence, node)
            MarkdownTokenTypes.HTML_TAG, MarkdownTokenTypes.HTML_BLOCK_CONTENT -> add(SyntaxKind.Html, node)
        }
        node.children.forEach { visit(it, node.type) }
    }

    private fun add(kind: SyntaxKind, node: ASTNode, trim: Boolean = false) {
        var start = node.startOffset
        var end = node.endOffset
        if (trim) {
            while (start < end && source[start].isWhitespace()) start++
            while (end > start && source[end - 1].isWhitespace()) end--
        }
        if (end > start) out += SyntaxSpan(kind, start until end)
    }

    /** The node without its leading and trailing delimiter tokens. */
    private fun addInner(kind: SyntaxKind, node: ASTNode, vararg delimiters: IElementType) {
        val children = node.children
        if (children.isEmpty()) {
            if (node.endOffset > node.startOffset) out += SyntaxSpan(kind, node.startOffset until node.endOffset)
            return
        }
        val first = children.indexOfFirst { it.type !in delimiters }
        val last = children.indexOfLast { it.type !in delimiters }
        if (first == -1 || last < first) return
        val start = children[first].startOffset
        val end = children[last].endOffset
        if (end > start) out += SyntaxSpan(kind, start until end)
    }

    private companion object {
        val LINK_PARTS: Set<IElementType?> = setOf(
            MarkdownElementTypes.INLINE_LINK,
            MarkdownElementTypes.LINK_TEXT,
            MarkdownElementTypes.LINK_LABEL,
            MarkdownElementTypes.FULL_REFERENCE_LINK,
        )
    }
}
