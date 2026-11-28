package io.kotelliada.marky.core.markdown

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import kotlin.test.Test

class MarkdownTasksTest {

    @Test
    fun `an unchecked box becomes checked and back`() {
        val checked = MarkdownTasks.toggle("- [ ] Oat milk", 2)
        assertThat(checked).isEqualTo("- [x] Oat milk")
        assertThat(MarkdownTasks.toggle(checked, 2)).isEqualTo("- [ ] Oat milk")
    }

    @Test
    fun `an upper case X unchecks`() {
        assertThat(MarkdownTasks.toggle("- [X] Lemons", 2)).isEqualTo("- [ ] Lemons")
    }

    @Test
    fun `offsets outside the text leave it unchanged`() {
        val source = "- [ ] a"
        listOf(-1, source.length, source.length - 2, Int.MAX_VALUE, Int.MIN_VALUE).forEach { offset ->
            assertThat(MarkdownTasks.toggle(source, offset), name = "offset=$offset").isEqualTo(source)
        }
    }

    @Test
    fun `an offset that is not at a checkbox leaves the text unchanged`() {
        listOf("- [ ] a" to 0, "- [ ] a" to 3, "- [y] a" to 2, "[]] a" to 0).forEach { (source, offset) ->
            assertThat(MarkdownTasks.toggle(source, offset), name = "\"$source\" at $offset").isEqualTo(source)
        }
    }

    @Test
    fun `a box at the very end of the text toggles`() {
        assertThat(MarkdownTasks.toggle("- [ ]", 2)).isEqualTo("- [x]")
    }

    @Test
    fun `toggling with a parsed offset changes only that task - after emoji and CRLF`() {
        val source = "👨‍👩‍👧‍👦 Groceries\r\n\r\n- [ ] 👍🏽 Oat milk\r\n- [ ] Lemons [ ] not a box\r\n"
        val lemons = (MarkdownDocument.parse(source)[1] as MarkdownBlock.TaskList).items[1]
        val toggled = MarkdownTasks.toggle(source, lemons.checkboxOffset)
        assertThat(toggled).isEqualTo("👨‍👩‍👧‍👦 Groceries\r\n\r\n- [ ] 👍🏽 Oat milk\r\n- [x] Lemons [ ] not a box\r\n")
        val reparsed = (MarkdownDocument.parse(toggled)[1] as MarkdownBlock.TaskList).items
        assertThat(reparsed.map { it.checked }).containsExactly(false, true)
    }
}
