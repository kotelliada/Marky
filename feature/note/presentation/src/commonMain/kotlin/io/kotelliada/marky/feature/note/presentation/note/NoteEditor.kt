package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import io.kotelliada.marky.core.designsystem.components.MarkyFormattingTool
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownStyles
import io.kotelliada.marky.core.markdown.MarkdownFormat
import io.kotelliada.marky.core.markdown.MarkdownSyntax
import io.kotelliada.marky.core.markdown.SyntaxKind

/**
 * Tints the raw Markdown in the editor (`.mk-editor .mk-syn*`): markers in the accent, heading and
 * bold text in SemiBold, and so on. Only styles are added, so offsets stay 1:1. The last result is
 * kept, because the editor asks again on every recomposition with the same text.
 */
internal class MarkdownSyntaxTint(private val styles: MarkyMarkdownStyles) : VisualTransformation {

    private var lastText: String? = null
    private var lastResult: TransformedText? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        lastResult?.takeIf { lastText == raw }?.let { return it }
        val tinted = AnnotatedString(raw, spanStyles = tintSpans(raw, styles))
        return TransformedText(tinted, OffsetMapping.Identity).also {
            lastText = raw
            lastResult = it
        }
    }

    override fun equals(other: Any?): Boolean = other is MarkdownSyntaxTint && other.styles == styles

    override fun hashCode(): Int = styles.hashCode()
}

internal fun tintSpans(markdown: String, styles: MarkyMarkdownStyles): List<AnnotatedString.Range<SpanStyle>> =
    MarkdownSyntax.spans(markdown).map { span ->
        val style = when (span.kind) {
            SyntaxKind.Syntax -> styles.editorSyntax
            SyntaxKind.Heading -> styles.editorHeading
            SyntaxKind.Strong -> styles.editorStrong
            SyntaxKind.Emphasis -> styles.editorEmphasis
            SyntaxKind.Strikethrough -> styles.editorStrikethrough
            SyntaxKind.LinkText -> styles.editorLinkText
            SyntaxKind.Url -> styles.editorUrl
            SyntaxKind.Fence -> styles.editorFence
            SyntaxKind.Html -> styles.editorHtml
        }
        AnnotatedString.Range(style, span.range.first, span.range.last + 1)
    }

internal fun MarkyFormattingTool.toFormat(): MarkdownFormat = when (this) {
    MarkyFormattingTool.Heading -> MarkdownFormat.Heading
    MarkyFormattingTool.Bold -> MarkdownFormat.Bold
    MarkyFormattingTool.Italic -> MarkdownFormat.Italic
    MarkyFormattingTool.BulletedList -> MarkdownFormat.BulletedList
    MarkyFormattingTool.NumberedList -> MarkdownFormat.NumberedList
    MarkyFormattingTool.Checklist -> MarkdownFormat.Checklist
    MarkyFormattingTool.Quote -> MarkdownFormat.Quote
    MarkyFormattingTool.CodeBlock -> MarkdownFormat.CodeBlock
    MarkyFormattingTool.Link -> MarkdownFormat.Link
}

internal fun MarkdownFormat.toTool(): MarkyFormattingTool = when (this) {
    MarkdownFormat.Heading -> MarkyFormattingTool.Heading
    MarkdownFormat.Bold -> MarkyFormattingTool.Bold
    MarkdownFormat.Italic -> MarkyFormattingTool.Italic
    MarkdownFormat.BulletedList -> MarkyFormattingTool.BulletedList
    MarkdownFormat.NumberedList -> MarkyFormattingTool.NumberedList
    MarkdownFormat.Checklist -> MarkyFormattingTool.Checklist
    MarkdownFormat.Quote -> MarkyFormattingTool.Quote
    MarkdownFormat.CodeBlock -> MarkyFormattingTool.CodeBlock
    MarkdownFormat.Link -> MarkyFormattingTool.Link
}
