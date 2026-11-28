package io.kotelliada.marky.core.markdown

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.kotelliada.marky.core.markdown.MarkdownBlock.CodeBlock
import io.kotelliada.marky.core.markdown.MarkdownBlock.Heading
import io.kotelliada.marky.core.markdown.MarkdownBlock.ItemList
import io.kotelliada.marky.core.markdown.MarkdownBlock.Paragraph
import io.kotelliada.marky.core.markdown.MarkdownBlock.Quote
import io.kotelliada.marky.core.markdown.MarkdownBlock.Table
import io.kotelliada.marky.core.markdown.MarkdownBlock.TaskList
import io.kotelliada.marky.core.markdown.MarkdownInline.Code
import io.kotelliada.marky.core.markdown.MarkdownInline.Emphasis
import io.kotelliada.marky.core.markdown.MarkdownInline.Image
import io.kotelliada.marky.core.markdown.MarkdownInline.LineBreak
import io.kotelliada.marky.core.markdown.MarkdownInline.Link
import io.kotelliada.marky.core.markdown.MarkdownInline.Strikethrough
import io.kotelliada.marky.core.markdown.MarkdownInline.Strong
import io.kotelliada.marky.core.markdown.MarkdownInline.Text
import kotlin.test.Test

class MarkdownDocumentTest {

    private fun parse(markdown: String) = MarkdownDocument.parse(markdown)

    /** The single block [markdown] parses to. */
    private fun single(markdown: String): MarkdownBlock = parse(markdown).single()

    private fun paragraph(markdown: String) = (single(markdown) as Paragraph).content

    private fun text(value: String) = Text(value)

    // ---------- Empty input ----------

    @Test
    fun `blank input has no blocks`() {
        listOf("", "   ", "\n\n", "\r\n\t").forEach { input ->
            assertThat(parse(input), name = "input=\"$input\"").isEmpty()
        }
    }

    // ---------- Headings ----------

    @Test
    fun `atx headings keep their level from 1 to 6`() {
        val blocks = parse("# One\n## Two\n### Three\n#### Four\n##### Five\n###### Six")
        assertThat(blocks.map { (it as Heading).level }).containsExactly(1, 2, 3, 4, 5, 6)
        assertThat((blocks[3] as Heading).content).containsExactly(text("Four"))
    }

    @Test
    fun `a closing hash sequence is not part of the heading text`() {
        assertThat(single("## Title ##")).isEqualTo(Heading(2, listOf(text("Title"))))
    }

    @Test
    fun `a hash without a space or seven hashes is a paragraph - not a heading`() {
        assertThat(single("#tag")).isEqualTo(Paragraph(listOf(text("#tag"))))
        assertThat(single("####### seven")).isEqualTo(Paragraph(listOf(text("####### seven"))))
    }

    @Test
    fun `setext underlines make level 1 and level 2 headings`() {
        assertThat(parse("Title\n===\n\nSub\n---")).containsExactly(
            Heading(1, listOf(text("Title"))),
            Heading(2, listOf(text("Sub"))),
        )
    }

    @Test
    fun `heading text keeps its inline formatting`() {
        assertThat(single("## Pack **light**")).isEqualTo(
            Heading(2, listOf(text("Pack "), Strong(listOf(text("light"))))),
        )
    }

    // ---------- Paragraph text ----------

    @Test
    fun `soft line breaks become spaces and runs of whitespace collapse - also with CRLF`() {
        val expected = listOf(text("Line one Line two"))
        assertThat(paragraph("Line   one\nLine two")).isEqualTo(expected)
        assertThat(paragraph("Line   one\r\nLine two\r\n")).isEqualTo(expected)
    }

    @Test
    fun `two trailing spaces and a backslash make hard line breaks`() {
        assertThat(paragraph("Hard  \nbreak\\\nend")).containsExactly(text("Hard"), LineBreak, text("break"), LineBreak, text("end"))
        assertThat(paragraph("Hard  \r\nbreak")).containsExactly(text("Hard"), LineBreak, text("break"))
    }

    @Test
    fun `bold - italic - both and strikethrough nest`() {
        assertThat(paragraph("*em* **strong** ***both*** ~~gone~~")).containsExactly(
            Emphasis(listOf(text("em"))),
            text(" "),
            Strong(listOf(text("strong"))),
            text(" "),
            Emphasis(listOf(Strong(listOf(text("both"))))),
            text(" "),
            Strikethrough(listOf(text("gone"))),
        )
    }

    @Test
    fun `unclosed delimiters stay as text`() {
        assertThat(paragraph("a **bold and ~~gone")).containsExactly(text("a **bold and ~~gone"))
    }

    @Test
    fun `backslash escapes show the character without the backslash`() {
        assertThat(paragraph("\\*not em\\* \\# \\\\ \\a")).containsExactly(text("*not em* # \\ \\a"))
    }

    @Test
    fun `entities decode - including astral code points - and unknown or invalid ones are handled`() {
        assertThat(paragraph("a &amp; b &copy; &#x1F600; &#65; &#0; &bogus;"))
            .containsExactly(text("a & b © 😀 A � &bogus;"))
    }

    @Test
    fun `emoji sequences stay whole inside formatting`() {
        assertThat(paragraph("**👨‍👩‍👧‍👦 👍🏽**")).containsExactly(Strong(listOf(text("👨‍👩‍👧‍👦 👍🏽"))))
    }

    @Test
    fun `inline code keeps inner backticks and loses one padding space on each side`() {
        assertThat(paragraph("`` a`b `` and ` x ` and `  `")).containsExactly(
            Code("a`b"),
            text(" and "),
            Code("x"),
            text(" and "),
            Code("  "),
        )
    }

    @Test
    fun `inline code does not decode escapes or formatting`() {
        assertThat(paragraph("`**x** \\* &amp;`")).containsExactly(Code("**x** \\* &amp;"))
    }

    // ---------- Links and images ----------

    @Test
    fun `an inline link has its url and formatted text`() {
        assertThat(paragraph("See [the *docs*](https://commonmark.org/help/).")).containsExactly(
            text("See "),
            Link("https://commonmark.org/help/", listOf(text("the "), Emphasis(listOf(text("docs"))))),
            text("."),
        )
    }

    @Test
    fun `a destination in angle brackets loses the brackets`() {
        assertThat(paragraph("[a](<https://x.y/a>)")).containsExactly(Link("https://x.y/a", listOf(text("a"))))
    }

    @Test
    fun `reference links resolve case-insensitively and definitions are not shown`() {
        val blocks = parse("[Docs][REF] and [ref]\n\n[ref]: https://r.s")
        assertThat(blocks).containsExactly(
            Paragraph(listOf(Link("https://r.s", listOf(text("Docs"))), text(" and "), Link("https://r.s", listOf(text("ref"))))),
        )
    }

    @Test
    fun `a reference without a definition stays as text`() {
        assertThat(paragraph("[nowhere][missing]")).containsExactly(text("[nowhere][missing]"))
    }

    @Test
    fun `autolinks become links and www gets http`() {
        assertThat(paragraph("<https://a.b> www.c.d")).containsExactly(
            Link("https://a.b", listOf(text("https://a.b"))),
            text(" "),
            Link("http://www.c.d", listOf(text("www.c.d"))),
        )
    }

    @Test
    fun `images keep only their alt text as plain text`() {
        assertThat(paragraph("![Tram **28** route](t.png) ![](x.png)")).containsExactly(
            Image("Tram 28 route"),
            text(" "),
            Image(""),
        )
    }

    // ---------- HTML ----------

    @Test
    fun `inline html tags stay as written`() {
        assertThat(paragraph("Press <kbd>Esc</kbd>")).containsExactly(
            text("Press "),
            MarkdownInline.Html("<kbd>"),
            text("Esc"),
            MarkdownInline.Html("</kbd>"),
        )
    }

    @Test
    fun `an html block keeps its lines`() {
        assertThat(single("<details>\r\n<summary>Packing</summary>\r\n</details>"))
            .isEqualTo(MarkdownBlock.Html("<details>\n<summary>Packing</summary>\n</details>"))
    }

    // ---------- Lists ----------

    @Test
    fun `nested bullets carry their depth`() {
        assertThat(single("- Oat milk\n- Lemons\n  - Unwaxed\n    - Really\n- Bread")).isEqualTo(
            ItemList(
                listOf(
                    ListItem.Bullet(0, listOf(text("Oat milk"))),
                    ListItem.Bullet(0, listOf(text("Lemons"))),
                    ListItem.Bullet(1, listOf(text("Unwaxed"))),
                    ListItem.Bullet(2, listOf(text("Really"))),
                    ListItem.Bullet(0, listOf(text("Bread"))),
                ),
            ),
        )
    }

    @Test
    fun `numbered items count up from the first number and a new delimiter restarts the count`() {
        val items = (single("3. three\n7. four\n1) five") as ItemList).items
        assertThat(items.map { (it as ListItem.Numbered).number }).containsExactly(3, 4, 1)
    }

    @Test
    fun `a nine-digit start number keeps counting`() {
        val items = (single("999999999. a\n2. b") as ItemList).items
        assertThat(items.map { (it as ListItem.Numbered).number }).containsExactly(999_999_999, 1_000_000_000)
    }

    @Test
    fun `a blank line between items keeps one list and extra paragraphs join with a line break`() {
        assertThat(single("- one\n\n  more\n\n- two")).isEqualTo(
            ItemList(
                listOf(
                    ListItem.Bullet(0, listOf(text("one"), LineBreak, text("more"))),
                    ListItem.Bullet(0, listOf(text("two"))),
                ),
            ),
        )
    }

    @Test
    fun `a code block inside an item follows the item as its own block`() {
        assertThat(parse("- one\n\n  ```\n  code\n  ```\n- two")).containsExactly(
            ItemList(listOf(ListItem.Bullet(0, listOf(text("one"))))),
            CodeBlock("", "code"),
            ItemList(listOf(ListItem.Bullet(0, listOf(text("two"))))),
        )
    }

    // ---------- Tasks ----------

    @Test
    fun `tasks know whether they are checked - upper case X included`() {
        val tasks = (single("- [x] Book flights\n- [ ] Tram 28 pass\n- [X] Upper") as TaskList).items
        assertThat(tasks.map { it.checked }).containsExactly(true, false, true)
        assertThat(tasks[1].content).containsExactly(text("Tram 28 pass"))
    }

    @Test
    fun `a task without text has empty content`() {
        assertThat((single("- [ ]") as TaskList).items.single().content).isEmpty()
    }

    @Test
    fun `checkbox offsets point at the bracket in the original text - after emoji and CRLF`() {
        val source = "# 👨‍👩‍👧‍👦 Trip\r\n\r\n- [ ] 👍🏽 one\r\n  - [x] two"
        val tasks = (parse(source)[1] as TaskList).items
        tasks.forEach { task ->
            assertThat(source.substring(task.checkboxOffset, task.checkboxOffset + 3), name = "offset ${task.checkboxOffset}")
                .isEqualTo(if (task.checked) "[x]" else "[ ]")
        }
        assertThat(tasks.map { it.depth }).containsExactly(0, 1)
    }

    @Test
    fun `a task in a numbered list is still a task`() {
        assertThat(single("1. [ ] numbered task")).isInstanceOf(TaskList::class)
    }

    @Test
    fun `items and tasks never share a block - and runs keep their order`() {
        val blocks = parse("- a\n- [ ] b\n- [x] c\n- d")
        assertThat(blocks.map { it::class }).containsExactly(ItemList::class, TaskList::class, ItemList::class)
        assertThat((blocks[1] as TaskList).items.size).isEqualTo(2)
    }

    // ---------- Quotes ----------

    @Test
    fun `quote lines join with spaces and paragraphs with line breaks`() {
        assertThat(single("> Pastéis **open**\n> at 8am.\n>\n> Go early.")).isEqualTo(
            Quote(listOf(text("Pastéis "), Strong(listOf(text("open"))), text(" at 8am."), LineBreak, text("Go early."))),
        )
    }

    @Test
    fun `lists and nested quotes inside a quote become lines`() {
        assertThat(single("> Intro\n> - one\n> - two\n>\n> > deeper")).isEqualTo(
            Quote(listOf(text("Intro"), LineBreak, text("one"), LineBreak, text("two"), LineBreak, text("deeper"))),
        )
    }

    // ---------- Code ----------

    @Test
    fun `a fenced block keeps blank lines and uses the first word of the info string`() {
        assertThat(single("```kotlin {.numbered}\nval x = 1\n\n// done\n```"))
            .isEqualTo(CodeBlock("kotlin", "val x = 1\n\n// done"))
    }

    @Test
    fun `an unclosed fence runs to the end and an empty fence is empty`() {
        assertThat(single("```\nunclosed\nstill code")).isEqualTo(CodeBlock("", "unclosed\nstill code"))
        assertThat(single("```\n```")).isEqualTo(CodeBlock("", ""))
    }

    @Test
    fun `tilde fences and CRLF fences give the same code without extra lines`() {
        assertThat(single("~~~py\r\nx = 1\r\n\r\ny = 2\r\n~~~")).isEqualTo(CodeBlock("py", "x = 1\n\ny = 2"))
    }

    @Test
    fun `code keeps markdown and indentation as written`() {
        assertThat(single("```\n  **not bold** # no heading\n```")).isEqualTo(CodeBlock("", "  **not bold** # no heading"))
    }

    @Test
    fun `an indented block loses its four-space indent only`() {
        assertThat(single("    line one\n      line two")).isEqualTo(CodeBlock("", "line one\n  line two"))
    }

    // ---------- Tables, rules ----------

    @Test
    fun `a table has alignments - formatted cells and rows as wide as the header`() {
        val table = single("| Day | Plan | Cost |\n| :-: | --- | ---: |\n| Fri | *Alfama* | 0 | extra |\n| Sat |") as Table
        assertThat(table.alignments).containsExactly(ColumnAlignment.Center, ColumnAlignment.Start, ColumnAlignment.End)
        assertThat(table.header).containsExactly(listOf(text("Day")), listOf(text("Plan")), listOf(text("Cost")))
        assertThat(table.rows).containsExactly(
            listOf(listOf(text("Fri")), listOf(Emphasis(listOf(text("Alfama")))), listOf(text("0"))),
            listOf(listOf(text("Sat")), emptyList(), emptyList()),
        )
    }

    @Test
    fun `dashes - stars and underscores make rules - but dashes under text make a heading`() {
        assertThat(parse("a\n\n---\n\n***\n\n___")).containsExactly(
            Paragraph(listOf(text("a"))),
            MarkdownBlock.HorizontalRule,
            MarkdownBlock.HorizontalRule,
            MarkdownBlock.HorizontalRule,
        )
        assertThat(single("a\n---")).isEqualTo(Heading(2, listOf(text("a"))))
    }

    @Test
    fun `the design sample note parses into the expected block sequence`() {
        val welcome = """
            Marky keeps your notes as **plain Markdown**.

            ## Try it
            - [x] Open this note
            - [ ] Tick this box in preview

            ## Formatting
            1. Wrap words in `**` for **bold**
            2. Wrap words in `*` for *italic*

            > Your notes stay on this device unless you export them.

            ```kotlin
            val note = Note(title = "Ideas")
            ```

            Learn the full syntax at [commonmark.org](https://commonmark.org/help/).
        """.trimIndent()
        assertThat(parse(welcome).map { it::class }).containsExactly(
            Paragraph::class, Heading::class, TaskList::class, Heading::class, ItemList::class,
            Quote::class, CodeBlock::class, Paragraph::class,
        )
    }
}
