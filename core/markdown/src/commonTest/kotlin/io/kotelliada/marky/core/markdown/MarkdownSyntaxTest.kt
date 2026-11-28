package io.kotelliada.marky.core.markdown

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.Test

class MarkdownSyntaxTest {

    /** Each span as "kind:text", in order. */
    private fun spans(markdown: String): List<String> =
        MarkdownSyntax.spans(markdown).map { "${it.kind}:${markdown.substring(it.range)}" }

    @Test
    fun `empty text has no spans`() {
        assertThat(MarkdownSyntax.spans("")).isEmpty()
    }

    @Test
    fun `plain text - including parentheses and brackets - has no spans`() {
        assertThat(spans("Lunch (maybe) at [noon] or 1 * 2")).isEmpty()
    }

    @Test
    fun `heading marker is syntax and its text is heading`() {
        assertThat(spans("## To sort")).containsExactly("Syntax:##", "Heading:To sort")
        assertThat(spans("###### Six")).containsExactly("Syntax:######", "Heading:Six")
    }

    @Test
    fun `setext underline is syntax`() {
        assertThat(spans("Title\n===")).containsExactly("Heading:Title", "Syntax:===")
    }

    @Test
    fun `emphasis - strong and strikethrough delimiters are syntax around their styled text`() {
        assertThat(spans("*a* **b** ~~c~~")).containsExactly(
            "Syntax:*", "Emphasis:a", "Syntax:*",
            "Syntax:*", "Syntax:*", "Strong:b", "Syntax:*", "Syntax:*",
            "Syntax:~", "Syntax:~", "Strikethrough:c", "Syntax:~", "Syntax:~",
        )
    }

    @Test
    fun `list - task and quote markers are syntax`() {
        assertThat(spans("- a\n1. b\n- [x] c\n> d")).containsExactly("Syntax:-", "Syntax:1.", "Syntax:-", "Syntax:[x]", "Syntax:>")
    }

    @Test
    fun `a link has bracket syntax - link text and url`() {
        assertThat(spans("[site](https://x.pt)")).containsExactly(
            "Syntax:[", "LinkText:site", "Syntax:]", "Syntax:(", "Url:https://x.pt", "Syntax:)",
        )
    }

    @Test
    fun `an image adds the exclamation mark`() {
        assertThat(spans("![alt](i.png)")).containsExactly(
            "Syntax:!", "Syntax:[", "LinkText:alt", "Syntax:]", "Syntax:(", "Url:i.png", "Syntax:)",
        )
    }

    @Test
    fun `a reference link is tinted only when its definition exists`() {
        assertThat(spans("[a][r]\n\n[r]: https://r.s")).containsExactly(
            "Syntax:[", "LinkText:a", "Syntax:]", "Syntax:[", "LinkText:r", "Syntax:]", "LinkText:[r]", "Url:https://r.s",
        )
    }

    @Test
    fun `bare urls are urls`() {
        assertThat(spans("see https://c.d now")).containsExactly("Url:https://c.d")
    }

    @Test
    fun `fence lines are syntax and the code inside is fence`() {
        assertThat(spans("```kotlin\nval x = 1\n```")).containsExactly(
            "Syntax:```", "Syntax:kotlin", "Fence:val x = 1", "Syntax:```",
        )
    }

    @Test
    fun `markdown inside a fence is not tinted as markdown`() {
        assertThat(spans("```\n# not a heading **x**\n```")).containsExactly(
            "Syntax:```", "Fence:# not a heading **x**", "Syntax:```",
        )
    }

    @Test
    fun `code span backticks are syntax`() {
        assertThat(spans("`x`")).containsExactly("Syntax:`", "Syntax:`")
    }

    @Test
    fun `rules - table pipes and html are tinted`() {
        assertThat(spans("---")).containsExactly("Syntax:---")
        assertThat(spans("| a |\n| - |\n| b |")).containsExactly("Syntax:|", "Syntax:|", "Syntax:| - |", "Syntax:|", "Syntax:|")
        assertThat(spans("Press <kbd>K</kbd>")).containsExactly("Html:<kbd>", "Html:</kbd>")
    }

    @Test
    fun `offsets stay exact after emoji and CRLF`() {
        val source = "👨‍👩‍👧‍👦 **a**\r\n## 👍🏽 b"
        assertThat(spans(source)).containsExactly(
            "Syntax:*", "Syntax:*", "Strong:a", "Syntax:*", "Syntax:*", "Syntax:##", "Heading:👍🏽 b",
        )
    }

    @Test
    fun `spans are sorted by start - an enclosing span before what it contains`() {
        val result = MarkdownSyntax.spans("## **x**")
        assertThat(result.map { it.range.first }).isEqualTo(result.map { it.range.first }.sorted())
        assertThat(result.first { it.range.first == 3 }.kind).isEqualTo(SyntaxKind.Heading)
    }
}
