package io.kotelliada.marky.core.markdown

object MarkdownTasks {

    /**
     * Ticks or unticks the task whose checkbox starts at [checkboxOffset] ([TaskItem.checkboxOffset]):
     * `[ ]` becomes `[x]`, `[x]` and `[X]` become `[ ]`. Returns [markdown] unchanged when there is no
     * checkbox at that offset (for example after the text changed).
     */
    fun toggle(markdown: String, checkboxOffset: Int): String {
        if (checkboxOffset < 0 || checkboxOffset > markdown.length - 3) return markdown
        if (markdown[checkboxOffset] != '[' || markdown[checkboxOffset + 2] != ']') return markdown
        val replacement = when (markdown[checkboxOffset + 1]) {
            ' ' -> 'x'
            'x', 'X' -> ' '
            else -> return markdown
        }
        return buildString(markdown.length) {
            append(markdown, 0, checkboxOffset + 1)
            append(replacement)
            append(markdown, checkboxOffset + 2, markdown.length)
        }
    }
}
