package io.kotelliada.marky.core.designsystem.markdown

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

class MarkdownTableTest {

    // Break vectors for tableColumnWidths:
    // - no columns; a table already wider than the frame (no stretching, never shrinking)
    // - exactly as wide as the frame; spare width that doesn't divide evenly (rounding leftovers)
    // - columns with zero natural width (all cells empty); one column
    // - huge widths where width * spare overflows Int

    private fun widths(natural: IntArray, total: Int) = tableColumnWidths(natural, total).toList()

    @Test
    fun `no columns gives no widths`() {
        assertThat(widths(intArrayOf(), 100)).isEqualTo(emptyList())
    }

    @Test
    fun `a table at least as wide as the frame keeps its natural widths`() {
        assertThat(widths(intArrayOf(40, 60), 80)).isEqualTo(listOf(40, 60))
        assertThat(widths(intArrayOf(40, 60), 100)).isEqualTo(listOf(40, 60))
    }

    @Test
    fun `spare width is shared in proportion and the sum meets the frame exactly`() {
        val result = widths(intArrayOf(10, 30), 103)
        assertThat(result.sum()).isEqualTo(103)
        assertThat(result).isEqualTo(listOf(25, 78))
    }

    @Test
    fun `columns with no content share the spare width evenly`() {
        assertThat(widths(intArrayOf(0, 0, 0), 10)).isEqualTo(listOf(3, 3, 4))
    }

    @Test
    fun `one column takes the whole frame`() {
        assertThat(widths(intArrayOf(17), 300)).isEqualTo(listOf(300))
    }

    @Test
    fun `huge widths do not overflow`() {
        val big = Int.MAX_VALUE / 4
        val result = tableColumnWidths(intArrayOf(big, big), Int.MAX_VALUE - 1)
        assertThat(result.map { it.toLong() }.sum()).isEqualTo((Int.MAX_VALUE - 1).toLong())
        assertThat(result.all { it >= big }).isEqualTo(true)
    }
}
