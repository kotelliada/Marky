package io.kotelliada.marky.core.designsystem.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.kotelliada.marky.core.designsystem.components.MarkyText
import io.kotelliada.marky.core.designsystem.theme.MarkyColors
import io.kotelliada.marky.core.designsystem.theme.MarkyDimens
import io.kotelliada.marky.core.designsystem.theme.MarkyTheme

internal const val InlineCodeTag = "marky-inline-code"
internal const val ImageTag = "marky-image"

/**
 * The 4 dp inset inside an inline frame (CSS `padding: 0 4px`), as a thin space in the
 * surrounding font, so neighbouring words move aside for the frame.
 */
private const val FramePadding = " "

/** Appends inline code (`.mk-md-ic`): Plex Mono at 0.86 em in a surface box with a hairline border. */
fun AnnotatedString.Builder.appendMarkyInlineCode(code: String, styles: MarkyMarkdownStyles) {
    appendFramed(InlineCodeTag, code, styles.inlineCode)
}

/**
 * Appends an image (`.mk-md-img`). Images are not loaded: only [alt] shows, in Plex Mono text-3
 * inside a dashed frame. Pass the localized "Image" when the alt text is empty.
 */
fun AnnotatedString.Builder.appendMarkyImage(alt: String, styles: MarkyMarkdownStyles) {
    appendFramed(ImageTag, alt, styles.imageAlt)
}

private fun AnnotatedString.Builder.appendFramed(tag: String, text: String, style: androidx.compose.ui.text.SpanStyle) {
    pushStringAnnotation(tag, "")
    append(FramePadding)
    withStyle(style) { append(text) }
    append(FramePadding)
    pop()
}

/**
 * Markdown text that draws the inline frames added by [appendMarkyInlineCode] and
 * [appendMarkyImage] behind the glyphs. Every Markdown node renders its text through this.
 */
@Composable
internal fun MarkyMarkdownText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val framed = remember(text) { text.hasStringAnnotations(InlineCodeTag, 0, text.length) || text.hasStringAnnotations(ImageTag, 0, text.length) }
    if (!framed) {
        MarkyText(text = text, style = style, color = color, modifier = modifier, textAlign = textAlign, softWrap = softWrap, maxLines = maxLines, overflow = overflow)
        return
    }
    val colors = MarkyTheme.colors
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    MarkyText(
        text = text,
        style = style,
        color = color,
        textAlign = textAlign,
        softWrap = softWrap,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { layout = it },
        modifier = modifier.drawBehind {
            val result = layout ?: return@drawBehind
            if (result.layoutInput.text != text) return@drawBehind
            // Plex Mono's content box at 0.86 em of the surrounding text: ascent 1.025, descent 0.275.
            val fontPx = style.fontSize.toPx() * 0.86f
            text.getStringAnnotations(0, text.length).forEach { annotation ->
                val kind = when (annotation.tag) {
                    InlineCodeTag -> FrameKind.Code
                    ImageTag -> FrameKind.Image
                    else -> return@forEach
                }
                inlineFrameRects(result, annotation.start, annotation.end, fontPx).forEach { drawFrame(it, kind, colors) }
            }
        },
    )
}

private enum class FrameKind { Code, Image }

/** One rectangle per line the range covers. */
internal fun inlineFrameRects(layout: TextLayoutResult, start: Int, end: Int, fontPx: Float): List<Rect> {
    if (end <= start) return emptyList()
    val textLength = layout.layoutInput.text.length
    val safeStart = start.coerceIn(0, textLength)
    val safeEnd = end.coerceIn(safeStart, textLength)
    if (safeEnd == safeStart) return emptyList()
    val firstLine = layout.getLineForOffset(safeStart)
    val lastLine = layout.getLineForOffset(safeEnd - 1)
    return (firstLine..lastLine).mapNotNull { line ->
        val segmentStart = maxOf(safeStart, layout.getLineStart(line))
        val segmentEnd = minOf(safeEnd, layout.getLineEnd(line, visibleEnd = true))
        if (segmentEnd <= segmentStart) return@mapNotNull null
        val left = layout.getHorizontalPosition(segmentStart, usePrimaryDirection = true)
        val right = layout.getHorizontalPosition(segmentEnd, usePrimaryDirection = true)
        val baseline = layout.getLineBaseline(line)
        Rect(
            left = minOf(left, right),
            top = baseline - fontPx * 1.025f,
            right = maxOf(left, right),
            bottom = baseline + fontPx * 0.275f,
        )
    }
}

private fun DrawScope.drawFrame(rect: Rect, kind: FrameKind, colors: MarkyColors) {
    val stroke = MarkyDimens.hairline.toPx()
    val inset = stroke / 2f
    // The 1 dp border sits outside the content box, as in CSS.
    val box = Rect(rect.left, rect.top - stroke, rect.right, rect.bottom + stroke)
    val radius = CornerRadius(MarkyDimens.radiusXs.toPx())
    if (kind == FrameKind.Code) drawRoundRect(colors.surface, box.topLeft, box.size, radius)
    drawRoundRect(
        color = if (kind == FrameKind.Code) colors.border else colors.borderStrong,
        topLeft = Offset(box.left + inset, box.top + inset),
        size = Size(box.width - stroke, box.height - stroke),
        cornerRadius = CornerRadius(radius.x - inset),
        style = Stroke(
            width = stroke,
            pathEffect = if (kind == FrameKind.Image) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())) else null,
        ),
    )
}
