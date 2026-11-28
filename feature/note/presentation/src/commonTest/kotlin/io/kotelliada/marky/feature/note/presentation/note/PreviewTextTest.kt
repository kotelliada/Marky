package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import io.kotelliada.marky.core.designsystem.components.MarkyFormattingTool
import io.kotelliada.marky.core.designsystem.markdown.MarkyMarkdownStyles
import io.kotelliada.marky.core.markdown.MarkdownFormat
import io.kotelliada.marky.core.markdown.MarkdownInline
import kotlin.test.Test

class PreviewTextTest {

    // Break vectors:
    // - links: only web destinations become links (javascript:, relative paths, files don't),
    //   scheme case, link text kept either way
    // - nesting: bold inside italic styles exactly the bold range; emoji and line breaks intact
    // - images: alt text, or the fallback word when there is none
    // - code tokens: // inside a string, keywords only as whole words, digits inside names,
    //   comments end at the line end, an unclosed quote doesn't swallow the next line
    // - editor tint: each syntax kind gets its editor style; toolbar tools map both ways

    private val styles: MarkyMarkdownStyles = testMarkdownStyles()

    private fun text(vararg items: MarkdownInline) = items.toList().toAnnotatedString(styles, imageFallback = "Image")

    @Test
    fun `only web links become links and the text is kept for the rest`() {
        listOf("https://commonmark.org", "HTTP://x.y", "mailto:me@e.f").forEach { url ->
            val result = text(MarkdownInline.Link(url, listOf(MarkdownInline.Text("site"))))
            val link = result.getLinkAnnotations(0, result.length).single().item as LinkAnnotation.Url
            assertThat(link.url, name = url).isEqualTo(url)
        }
        listOf("javascript:alert(1)", "notes/other.md", "file:///etc/passwd", "").forEach { url ->
            val result = text(MarkdownInline.Link(url, listOf(MarkdownInline.Text("site"))))
            assertThat(result.getLinkAnnotations(0, result.length), name = url).isEmpty()
            assertThat(result.text).isEqualTo("site")
        }
    }

    @Test
    fun `bold inside italic styles exactly its own range and emoji stay whole`() {
        val result = text(
            MarkdownInline.Emphasis(listOf(MarkdownInline.Text("a "), MarkdownInline.Strong(listOf(MarkdownInline.Text("👨‍👩‍👧‍👦"))))),
            MarkdownInline.LineBreak,
            MarkdownInline.Text("end"),
        )
        assertThat(result.text).isEqualTo("a 👨‍👩‍👧‍👦\nend")
        val bold = result.spanStyles.single { it.item.fontWeight == FontWeight.SemiBold }
        assertThat(result.text.substring(bold.start, bold.end)).isEqualTo("👨‍👩‍👧‍👦")
        val italic = result.spanStyles.single { it.item.fontStyle == FontStyle.Italic }
        assertThat(result.text.substring(italic.start, italic.end)).isEqualTo("a 👨‍👩‍👧‍👦")
    }

    @Test
    fun `an image shows its alt text or the fallback word inside a frame`() {
        val result = text(MarkdownInline.Image("Tram 28"), MarkdownInline.Text(" "), MarkdownInline.Image(" "))
        assertThat(result.text.contains("Tram 28")).isTrue()
        assertThat(result.text.contains("Image")).isTrue()
        assertThat(result.getStringAnnotations(0, result.length).size).isEqualTo(2)
    }

    @Test
    fun `inline code is mono in a frame and html is shown as written`() {
        val result = text(MarkdownInline.Code("val x"), MarkdownInline.Html("<kbd>"))
        val mono = result.spanStyles.filter { it.item.fontFamily == FontFamily.Monospace }.map { result.text.substring(it.start, it.end) }
        assertThat(mono).containsExactly("val x", "<kbd>")
        assertThat(result.getStringAnnotations(0, result.length).size).isEqualTo(1)
    }

    @Test
    fun `web link check ignores case and surrounding spaces`() {
        assertThat(isWebLink("  HTTPS://x.y ")).isTrue()
        assertThat(isWebLink("https:x")).isFalse()
        assertThat(isWebLink("ftp://x.y")).isFalse()
    }

    private fun tokens(code: String) = codeTokens(code).map { (kind, range) -> "$kind:${code.substring(range)}" }

    @Test
    fun `code tokens find strings - keywords - comments and numbers`() {
        assertThat(tokens("val note = Note(title = \"Ideas\") // autosaved 2")).containsExactly(
            "Keyword:val", "String:\"Ideas\"", "Comment:// autosaved 2",
        )
    }

    @Test
    fun `a url inside a string is not a comment`() {
        assertThat(tokens("open(\"https://x.y\")")).containsExactly("String:\"https://x.y\"")
    }

    @Test
    fun `keywords and numbers only as whole words`() {
        assertThat(tokens("value x1 fun 42 data2")).containsExactly("Keyword:fun", "Number:42")
    }

    @Test
    fun `a comment ends at its line and an unclosed quote stays on its line`() {
        assertThat(tokens("// one\nval x = \"open\nfun")).containsExactly("Comment:// one", "Keyword:val", "Keyword:fun")
    }

    @Test
    fun `no code means no tokens`() {
        assertThat(codeTokens("")).isEmpty()
    }

    @Test
    fun `the editor tint gives each syntax range its editor style`() {
        val markdown = "## *a* ~~b~~"
        val spans = tintSpans(markdown, styles).map { markdown.substring(it.start, it.end) to it.item }
        assertThat(spans.first()).isEqualTo("##" to styles.editorSyntax)
        assertThat(spans.single { it.second == styles.editorEmphasis }.first).isEqualTo("a")
        assertThat(spans.single { it.second == styles.editorStrikethrough }.first).isEqualTo("b")
        assertThat(tintSpans("", styles)).isEmpty()
    }

    @Test
    fun `every toolbar tool maps to a format and back`() {
        MarkyFormattingTool.entries.forEach { tool -> assertThat(tool.toFormat().toTool()).isEqualTo(tool) }
        assertThat(MarkdownFormat.entries.map { it.toTool() }.toSet().size).isEqualTo(MarkyFormattingTool.entries.size)
    }
}
