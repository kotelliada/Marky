package io.kotelliada.marky.core.data.sample

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import io.kotelliada.marky.core.markdown.MarkdownPlainText
import kotlin.test.Test

class SampleNotesTest {

    // Break vectors:
    // - the list the user first sees: pinned first, then by last edit, in the design's order
    // - back-dating: each note edited (and created) its sample age before now; a "now" near 0
    // - bodies as written: trimIndent must strip the source indent but keep code indentation,
    //   and no stray blank first or last line
    // - search: bodyText is the plain text of the body, as for any saved note

    private val now = 1_795_000_000_000L
    private val notes = SampleNotes.entities(now)

    @Test
    fun `sorted like the notes list they appear in the design order`() {
        val listed = notes.sortedWith(compareByDescending<io.kotelliada.marky.core.database.entity.NoteEntity> { it.pinned }.thenByDescending { it.editedAt })
        assertThat(listed.map { it.title }).containsExactly(
            "Welcome to Marky",
            "Groceries",
            "Lisbon trip",
            "Book notes: Deep Work",
            "Standup 18 Nov",
            "Gift ideas",
            "Kotlin snippets",
            "Reading list",
        )
    }

    @Test
    fun `only the welcome note and groceries are pinned`() {
        assertThat(notes.filter { it.pinned }.map { it.title }).containsExactly("Welcome to Marky", "Groceries")
    }

    @Test
    fun `each note is created and edited its sample age before now`() {
        val ages = notes.associate { it.title to (now - it.editedAt) / 60_000L }
        assertThat(ages["Welcome to Marky"]).isEqualTo(2L)
        assertThat(ages["Reading list"]).isEqualTo(64_000L)
        notes.forEach { assertThat(it.createdAt, name = it.title).isEqualTo(it.editedAt) }
    }

    @Test
    fun `a clock near the epoch still gives every note its age`() {
        SampleNotes.entities(0L).forEach { assertThat(it.editedAt <= 0L, name = it.title).isTrue() }
    }

    @Test
    fun `bodies lose the source indent but keep the code indent`() {
        notes.forEach { note ->
            assertThat(note.body.lines().none { it.startsWith("                ") }, name = note.title).isTrue()
            assertThat(note.body == note.body.trim(), name = note.title).isTrue()
        }
        val snippets = notes.single { it.title == "Kotlin snippets" }.body
        assertThat(snippets.lines().filter { it.startsWith("    .") }).containsExactly("    .debounce(300)", "    .flatMapLatest { repo.search(it) }")
    }

    @Test
    fun `body text is the plain text of the body for search and previews`() {
        notes.forEach { assertThat(it.bodyText, name = it.title).isEqualTo(MarkdownPlainText.from(it.body)) }
        assertThat(notes.single { it.title == "Groceries" }.bodyText).isEqualTo("Oat milk Lemons Sourdough Coffee beans Feta Cherry tomatoes")
    }
}
