package io.kotelliada.marky.core.data.sample

import io.kotelliada.marky.core.database.entity.NoteEntity
import io.kotelliada.marky.core.markdown.MarkdownPlainText

/**
 * The notes a new user starts with: the samples in designs/margin/marky.js (`M.SAMPLE()`),
 * showing Markdown formatting and how Marky works. Each is back-dated by its sample age so the
 * list reads like the prototype.
 */
internal object SampleNotes {

    private class Sample(val title: String, val pinned: Boolean, val ageMinutes: Long, val body: String)

    /** The sample notes as rows to insert, edited [ageMinutes][Sample.ageMinutes] before [nowMillis]. */
    fun entities(nowMillis: Long): List<NoteEntity> = samples.map { sample ->
        val editedAt = nowMillis - sample.ageMinutes * 60_000L
        NoteEntity(
            title = sample.title,
            body = sample.body,
            bodyText = MarkdownPlainText.from(sample.body),
            pinned = sample.pinned,
            createdAt = editedAt,
            editedAt = editedAt,
        )
    }

    private val samples = listOf(
        Sample(
            title = "Welcome to Marky",
            pinned = true,
            ageMinutes = 2,
            body = """
                Marky keeps your notes as **plain Markdown**. Type the syntax yourself, or use the toolbar above the keyboard.

                ## Try it
                - [x] Open this note
                - [ ] Tick this box in preview
                - [ ] Switch to *Edit* and look at the source

                ## Formatting
                1. Wrap words in `**` for **bold**
                2. Wrap words in `*` for *italic*
                3. Start a line with `>` for a quote

                > Your notes stay on this device unless you export them.

                ```kotlin
                val note = Note(title = "Ideas")
                repository.save(note) // autosaved
                ```

                Learn the full syntax at [commonmark.org](https://commonmark.org/help/).
            """.trimIndent(),
        ),
        Sample(
            title = "Groceries",
            pinned = true,
            ageMinutes = 1500,
            body = """
                - [ ] Oat milk
                - [x] Lemons
                - [ ] Sourdough
                - [ ] Coffee beans
                - [ ] Feta
                - [ ] Cherry tomatoes
            """.trimIndent(),
        ),
        Sample(
            title = "Lisbon trip",
            pinned = false,
            ageMinutes = 180,
            body = """
                Flights booked for **12 Dec**. Hotel is near *Príncipe Real*.

                ## To sort
                - [x] Book flights
                - [ ] Tram 28 pass
                - [ ] Sintra day trip

                > Pastéis de Belém opens at 8am. Go early.

                Metro map: [metrolisboa.pt](https://www.metrolisboa.pt)
            """.trimIndent(),
        ),
        Sample(
            title = "Book notes: Deep Work",
            pinned = false,
            ageMinutes = 2900,
            body = """
                ## Key ideas
                - **Deep work** is focused, cognitively demanding work.
                - *Shallow work* is logistical and often done while distracted.

                > Schedule every minute of your day.

                ## Try this week
                - [ ] Two 90-minute deep blocks
                - [ ] Batch email at 11:00 and 16:00
            """.trimIndent(),
        ),
        Sample(
            title = "Standup 18 Nov",
            pinned = false,
            ageMinutes = 7300,
            body = """
                **Done:** import flow, snackbar copy.

                **Next:** export as .md, delete confirmation dialog.

                - Release notes draft for v1.2 is ready for review.
            """.trimIndent(),
        ),
        Sample(
            title = "Gift ideas",
            pinned = false,
            ageMinutes = 10100,
            body = """
                - Mum: ceramics class voucher
                - Leo: Lego Technic set
                - Sam: a good chef's knife
            """.trimIndent(),
        ),
        Sample(
            title = "Kotlin snippets",
            pinned = false,
            ageMinutes = 30500,
            body = """
                Debounce the search input:

                ```kotlin
                queryFlow
                    .debounce(300)
                    .flatMapLatest { repo.search(it) }
                ```

                Share state with `stateIn(scope, WhileSubscribed(5000), initial)`.
            """.trimIndent(),
        ),
        Sample(
            title = "Reading list",
            pinned = false,
            ageMinutes = 64000,
            body = """
                - *The Pragmatic Programmer*
                - *A Philosophy of Software Design*
                - *Thinking in Systems*
            """.trimIndent(),
        ),
    )
}
