package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownStyles

/** Markdown styles where every entry is different, so tests can tell which one was applied. */
internal fun testMarkdownStyles(): MarkyMarkdownStyles {
    fun tint(n: Int) = SpanStyle(color = Color(red = n, green = 0, blue = 0))
    return MarkyMarkdownStyles(
        strong = SpanStyle(fontWeight = FontWeight.SemiBold),
        emphasis = SpanStyle(fontStyle = FontStyle.Italic),
        strongEmphasis = SpanStyle(fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic),
        inlineCode = SpanStyle(fontFamily = FontFamily.Monospace),
        strikethrough = SpanStyle(textDecoration = TextDecoration.LineThrough),
        imageAlt = tint(1),
        inlineHtml = SpanStyle(fontFamily = FontFamily.Monospace, color = Color(red = 2, green = 0, blue = 0)),
        link = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.Underline)),
        searchHighlight = tint(3),
        codeKeyword = tint(4),
        codeString = tint(5),
        codeComment = tint(6),
        codeNumber = tint(7),
        editorSyntax = tint(8),
        editorHeading = tint(9),
        editorStrong = tint(10),
        editorEmphasis = tint(11),
        editorLinkText = tint(12),
        editorUrl = tint(13),
        editorFence = tint(14),
        editorStrikethrough = tint(15),
        editorHtml = tint(16),
    )
}
