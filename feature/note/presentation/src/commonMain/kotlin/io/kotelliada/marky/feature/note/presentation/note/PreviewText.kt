package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownStyles
import io.kotelliada.marky.core.designsystem.markdown.appendMarkyImage
import io.kotelliada.marky.core.designsystem.markdown.appendMarkyInlineCode
import io.kotelliada.marky.core.markdown.MarkdownInline

/**
 * Inline Markdown as styled text for the preview. Web links (http, https, mailto) open in the
 * browser; other destinations can't be opened from a note and read as plain text. An image with
 * no alt text shows [imageFallback].
 */
internal fun List<MarkdownInline>.toAnnotatedString(styles: MarkyMarkdownStyles, imageFallback: String): AnnotatedString =
    buildAnnotatedString { appendInlines(this@toAnnotatedString, styles, imageFallback) }

private fun AnnotatedString.Builder.appendInlines(items: List<MarkdownInline>, styles: MarkyMarkdownStyles, imageFallback: String) {
    items.forEach { item ->
        when (item) {
            is MarkdownInline.Text -> append(item.text)
            is MarkdownInline.Strong -> withStyle(styles.strong) { appendInlines(item.children, styles, imageFallback) }
            is MarkdownInline.Emphasis -> withStyle(styles.emphasis) { appendInlines(item.children, styles, imageFallback) }
            is MarkdownInline.Strikethrough -> withStyle(styles.strikethrough) { appendInlines(item.children, styles, imageFallback) }
            is MarkdownInline.Code -> appendMarkyInlineCode(item.code, styles)
            is MarkdownInline.Link -> if (isWebLink(item.url)) {
                withLink(LinkAnnotation.Url(item.url, styles.link)) { appendInlines(item.children, styles, imageFallback) }
            } else {
                appendInlines(item.children, styles, imageFallback)
            }
            is MarkdownInline.Image -> appendMarkyImage(item.alt.ifBlank { imageFallback }, styles)
            is MarkdownInline.Html -> withStyle(styles.inlineHtml) { append(item.source) }
            MarkdownInline.LineBreak -> append('\n')
        }
    }
}

internal fun isWebLink(url: String): Boolean {
    val lower = url.trim().lowercase()
    return lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("mailto:")
}

/** What a span of code is, for the code block's token colors. */
internal enum class CodeTokenKind { Keyword, String, Comment, Number }

/**
 * Colors code the way the design's prototype does, whatever the language: double-quoted
 * strings, the keywords below, `//` comments to the end of the line, and whole numbers.
 */
internal fun codeTokens(code: String): List<Pair<CodeTokenKind, IntRange>> =
    CodeTokenPattern.findAll(code).map { match ->
        val kind = when {
            match.groups[1] != null -> CodeTokenKind.String
            match.groups[2] != null -> CodeTokenKind.Keyword
            match.groups[3] != null -> CodeTokenKind.Comment
            else -> CodeTokenKind.Number
        }
        kind to match.range
    }.toList()

private val CodeTokenPattern = Regex(
    """("[^"\n]*")|\b(fun|val|var|return|class|data|if|else|null|true|false)\b|(//[^\n]*)|\b(\d+)\b""",
)

internal fun highlightedCode(code: String, styles: MarkyMarkdownStyles): AnnotatedString = buildAnnotatedString {
    append(code)
    codeTokens(code).forEach { (kind, range) ->
        val style: SpanStyle = when (kind) {
            CodeTokenKind.Keyword -> styles.codeKeyword
            CodeTokenKind.String -> styles.codeString
            CodeTokenKind.Comment -> styles.codeComment
            CodeTokenKind.Number -> styles.codeNumber
        }
        addStyle(style, range.first, range.last + 1)
    }
}
