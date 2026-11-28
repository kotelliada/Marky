package io.kotelliada.marky.core.markdown

import assertk.assertThat
import assertk.assertions.containsOnly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import io.kotelliada.marky.core.markdown.MarkdownFormat.Bold
import io.kotelliada.marky.core.markdown.MarkdownFormat.BulletedList
import io.kotelliada.marky.core.markdown.MarkdownFormat.Checklist
import io.kotelliada.marky.core.markdown.MarkdownFormat.CodeBlock
import io.kotelliada.marky.core.markdown.MarkdownFormat.Heading
import io.kotelliada.marky.core.markdown.MarkdownFormat.Italic
import io.kotelliada.marky.core.markdown.MarkdownFormat.Link
import io.kotelliada.marky.core.markdown.MarkdownFormat.NumberedList
import io.kotelliada.marky.core.markdown.MarkdownFormat.Quote
import kotlin.test.Test

/**
 * Texts mark the selection with « and », or the caret with ‸, before and after the edit.
 */
class MarkdownFormattingTest {

    private fun marked(input: String): Triple<String, Int, Int> {
        val caret = input.indexOf('‸')
        if (caret >= 0) return Triple(input.removeRange(caret, caret + 1), caret, caret)
        val start = input.indexOf('«')
        val end = input.indexOf('»') - 1
        require(start >= 0 && end >= start) { "Mark a selection with « » or a caret with ‸ in: $input" }
        return Triple(input.replace("«", "").replace("»", ""), start, end)
    }

    private fun render(result: FormattedText): String =
        if (result.selectionStart == result.selectionEnd) {
            result.text.substring(0, result.selectionStart) + "‸" + result.text.substring(result.selectionStart)
        } else {
            result.text.substring(0, result.selectionStart) + "«" +
                result.text.substring(result.selectionStart, result.selectionEnd) + "»" + result.text.substring(result.selectionEnd)
        }

    private fun format(format: MarkdownFormat, input: String): String {
        val (text, start, end) = marked(input)
        return render(MarkdownFormatting.apply(format, text, start, end))
    }

    private fun active(input: String): Set<MarkdownFormat> {
        val (text, start, end) = marked(input)
        return MarkdownFormatting.activeFormats(text, start, end)
    }

    // ---------- Bold and italic ----------

    @Test
    fun `bold wraps the selection and keeps the words selected`() {
        assertThat(format(Bold, "Pack «light» today")).isEqualTo("Pack **«light»** today")
    }

    @Test
    fun `with only a caret bold inserts the pair with the caret between`() {
        assertThat(format(Bold, "Pack ‸")).isEqualTo("Pack **‸**")
        assertThat(format(Italic, "‸")).isEqualTo("*‸*")
    }

    @Test
    fun `bold unwraps when the selection is its text or the whole span or a caret inside`() {
        assertThat(format(Bold, "Pack **«light»** today")).isEqualTo("Pack «light» today")
        assertThat(format(Bold, "Pack «**light**» today")).isEqualTo("Pack «light» today")
        assertThat(format(Bold, "Pack **li‸ght** today")).isEqualTo("Pack li‸ght today")
    }

    @Test
    fun `a caret right after the closing marker starts a new pair instead of unwrapping`() {
        assertThat(format(Bold, "**light**‸")).isEqualTo("**light****‸**")
    }

    @Test
    fun `spaces around the selection stay outside the markers`() {
        assertThat(format(Italic, "Hotel«  near  »Real")).isEqualTo("Hotel  *«near»*  Real")
    }

    @Test
    fun `a selection over several lines wraps each line and leaves blank lines alone`() {
        assertThat(format(Bold, "«one\n\ntwo»")).isEqualTo("**«one**\n\n**two»**")
    }

    @Test
    fun `a whitespace-only selection is left unchanged`() {
        assertThat(format(Bold, "a«   »b")).isEqualTo("a«   »b")
    }

    @Test
    fun `italic and bold peel apart bold italic`() {
        assertThat(format(Italic, "***«both»***")).isEqualTo("**«both»**")
        assertThat(format(Bold, "***«both»***")).isEqualTo("*«both»*")
    }

    @Test
    fun `underscore emphasis unwraps too`() {
        assertThat(format(Italic, "_«early»_ tram")).isEqualTo("«early» tram")
    }

    @Test
    fun `reversed and out-of-range selections are ordered and clamped`() {
        val text = "Pack light"
        assertThat(render(MarkdownFormatting.apply(Bold, text, 10, 5))).isEqualTo("Pack **«light»**")
        assertThat(render(MarkdownFormatting.apply(Bold, text, -3, 99))).isEqualTo("**«Pack light»**")
    }

    @Test
    fun `a selection ending inside an emoji is widened so the emoji stays whole`() {
        // 3 is the start of 😀 and 4 splits its surrogate pair, so is 6 for the start of the next one.
        assertThat(render(MarkdownFormatting.apply(Bold, "Go 😀 now", 3, 4))).isEqualTo("Go **«😀»** now")
        assertThat(render(MarkdownFormatting.apply(Bold, "Go 😀😀", 6, 7))).isEqualTo("Go 😀**«😀»**")
        assertThat(format(Bold, "Go «👨‍👩‍👧‍👦» now")).isEqualTo("Go **«👨‍👩‍👧‍👦»** now")
    }

    // ---------- Link ----------

    @Test
    fun `link wraps the selection and puts the caret after https`() {
        assertThat(format(Link, "Map: «metro» here")).isEqualTo("Map: [metro](https://‸) here")
    }

    @Test
    fun `link with only a caret puts it between the brackets`() {
        assertThat(format(Link, "See ‸")).isEqualTo("See [‸](https://)")
    }

    @Test
    fun `link removes an existing link and keeps its text selected - also from a caret in the url`() {
        assertThat(format(Link, "[«site»](https://x.pt)!")).isEqualTo("«site»!")
        assertThat(format(Link, "[site](https://x‸.pt)!")).isEqualTo("«site»!")
    }

    @Test
    fun `an image is not a link`() {
        assertThat(active("![al‸t](i.png)")).isEmpty()
        assertThat(format(Link, "![«alt»](i.png)")).isEqualTo("![[alt](https://‸)](i.png)")
    }

    // ---------- Lines ----------

    @Test
    fun `bulleted list prefixes the line and the caret keeps its place in the text`() {
        assertThat(format(BulletedList, "Oat ‸milk")).isEqualTo("- Oat ‸milk")
    }

    @Test
    fun `a caret on an empty line gets the marker with the caret after it`() {
        assertThat(format(BulletedList, "a\n‸\nb")).isEqualTo("a\n- ‸\nb")
        assertThat(format(Heading, "‸")).isEqualTo("## ‸")
    }

    @Test
    fun `toggling again removes the marker`() {
        assertThat(format(BulletedList, "- Oat ‸milk")).isEqualTo("Oat ‸milk")
    }

    @Test
    fun `a mixed selection gets the marker on every line without doubling it`() {
        assertThat(format(BulletedList, "«- a\nb»")).isEqualTo("- «a\n- b»")
    }

    @Test
    fun `numbered list counts per line and skips blank lines`() {
        assertThat(format(NumberedList, "«a\n\nb\nc»")).isEqualTo("1. «a\n\n2. b\n3. c»")
    }

    @Test
    fun `list markers replace each other and keep the indent`() {
        assertThat(format(NumberedList, "- a\n  - b‸")).isEqualTo("- a\n  1. b‸")
        assertThat(format(BulletedList, "1. «a»")).isEqualTo("- «a»")
    }

    @Test
    fun `checklist keeps a ticked task when the selection is mixed and removes the whole box when on`() {
        assertThat(format(Checklist, "«- [x] done\nnew»")).isEqualTo("- [x] «done\n- [ ] new»")
        assertThat(format(Checklist, "- [x] do‸ne")).isEqualTo("do‸ne")
    }

    @Test
    fun `a task is not a bullet`() {
        assertThat(active("- [ ] a‸")).containsOnly(Checklist)
        assertThat(format(BulletedList, "- [ ] a‸")).isEqualTo("- a‸")
    }

    @Test
    fun `heading is level 2 and toggling removes any level`() {
        assertThat(format(Heading, "To sort‸")).isEqualTo("## To sort‸")
        assertThat(format(Heading, "#### To sort‸")).isEqualTo("To sort‸")
    }

    @Test
    fun `a heading replaces a list marker and its indent`() {
        assertThat(format(Heading, "  - Day 2‸")).isEqualTo("## Day 2‸")
    }

    @Test
    fun `a hashtag is not a heading`() {
        assertThat(format(Heading, "#idea‸")).isEqualTo("## #idea‸")
    }

    @Test
    fun `quote marks blank lines inside a multi-line quote so it stays one quote`() {
        assertThat(format(Quote, "«a\n\nb»")).isEqualTo("> «a\n>\n> b»")
        assertThat(format(Quote, "«> a\n>\n> b»")).isEqualTo("«a\n\nb»")
    }

    @Test
    fun `quote and list markers combine`() {
        assertThat(format(BulletedList, "> - a‸")).isEqualTo("> a‸")
        assertThat(format(Quote, "- a‸")).isEqualTo("> - a‸")
    }

    @Test
    fun `a selection ending at the start of a line does not include that line`() {
        assertThat(format(BulletedList, "«a\n»b")).isEqualTo("- «a\n»b")
    }

    @Test
    fun `lines after the selection shift with it and CRLF lines keep their endings`() {
        assertThat(format(BulletedList, "«a»\r\nb")).isEqualTo("- «a»\r\nb")
        assertThat(format(NumberedList, "«a\r\nb»\r\nc")).isEqualTo("1. «a\r\n2. b»\r\nc")
    }

    // ---------- Code block ----------

    @Test
    fun `code block fences the selected lines on their own lines`() {
        assertThat(format(CodeBlock, "intro\n«val a = 1\nval b»\noutro")).isEqualTo("intro\n```\n«val a = 1\nval b»\n```\noutro")
    }

    @Test
    fun `code block on an empty line inserts an empty block with the caret inside`() {
        assertThat(format(CodeBlock, "a\n‸")).isEqualTo("a\n```\n‸\n```")
    }

    @Test
    fun `code block inside a block removes its fences`() {
        assertThat(format(CodeBlock, "a\n```kotlin\nval ‸x = 1\n```\nb")).isEqualTo("a\nval ‸x = 1\nb")
    }

    @Test
    fun `an unclosed fence loses only its opening line`() {
        assertThat(format(CodeBlock, "```\nco‸de")).isEqualTo("co‸de")
    }

    // ---------- Active formats ----------

    @Test
    fun `active formats combine inline and line formats`() {
        assertThat(active("> - ***bo‸th***")).containsOnly(Bold, Italic, BulletedList, Quote)
        assertThat(active("1. [site](https://x.pt‸)")).containsOnly(Link, NumberedList)
    }

    @Test
    fun `bold text is not reported as italic`() {
        assertThat(active("**bo‸ld**")).containsOnly(Bold)
    }

    @Test
    fun `a caret on a blank line or in plain text has no active formats`() {
        assertThat(active("a\n‸\nb")).isEmpty()
        assertThat(active("pla‸in")).isEmpty()
    }

    @Test
    fun `a caret in a code fence makes code block active`() {
        assertThat(active("```\nco‸de\n```")).containsOnly(CodeBlock)
    }

    @Test
    fun `line formats are active only when every selected line has them`() {
        assertThat(active("«- a\nb»")).isEmpty()
        assertThat(active("«- a\n\n- b»")).containsOnly(BulletedList)
    }
}
