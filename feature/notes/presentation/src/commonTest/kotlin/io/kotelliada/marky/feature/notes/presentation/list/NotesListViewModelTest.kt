package io.kotelliada.marky.feature.notes.presentation.list

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import io.kotelliada.marky.core.designsystem.theme.MarkyMotion
import io.kotelliada.marky.core.domain.file.NoteImportError
import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.domain.util.DataError
import io.kotelliada.marky.core.filepicker.OpenFileResult
import io.kotelliada.marky.core.presentation.time.TimeSince
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NotesListViewModelTest {

    // Break vectors:
    // - the state before the first read must not look like "no notes" (empty-state flash)
    // - sections: pinned vs recent, nothing pinned, everything pinned
    // - row content: a long preview cut without splitting an emoji, blank title and body passed
    //   through (the row shows Untitled / No text yet), time labels from the injected clock
    // - time labels move on with the minute tick while the list is shown
    // - New note: success opens the note, a failure doesn't, a double tap creates one note
    // - New note opens only once the list shows it (the sidebar would otherwise fall back to the
    //   first note), and a tap while waiting for the list creates no second note
    // - selection fallback: kept, moved to the first note, cleared, left alone while loading
    // - import: the picker opens, a picked file becomes a note with the decoded title and body
    //   (emoji and accents in the name kept) and the user stays on the list; duplicate titles
    //   are two notes; cancel is silent
    // - import failures: each reason names the picked file; a full device has no retry, a failed
    //   save retries the same note exactly once; a second result while saving creates one note
    // - import highlight: on the imported row, gone after the design's fade (not before), and
    //   cleared by New note
    // - lazy index of a row: with labels, without labels, pinned only, missing note

    private val start = Instant.parse("2026-11-23T12:00:00Z")
    private lateinit var repository: FakeNoteRepository
    private lateinit var clock: FakeClock
    private lateinit var codec: FakeNoteFileCodec

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = FakeNoteRepository()
        clock = FakeClock(start)
        codec = FakeNoteFileCodec()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = NotesListViewModel(repository, codec, clock, TimeZone.UTC)

    private fun note(id: Long, title: String = "Note $id", pinned: Boolean = false, edited: Duration = 1.hours, text: String = "text") = Note(
        id = id,
        title = title,
        body = text,
        plainText = text,
        pinned = pinned,
        createdAt = start - edited,
        editedAt = start - edited,
    )

    @Test
    fun `before the notes are read the state is loading and not empty`() {
        val state = NotesListState()
        assertThat(state.isLoading).isTrue()
        assertThat(state.isEmpty).isFalse()
    }

    @Test
    fun `no notes gives the empty state`() = runTest {
        viewModel().state.test {
            val state = awaitItem()
            assertThat(state.isLoading).isFalse()
            assertThat(state.isEmpty).isTrue()
        }
    }

    @Test
    fun `pinned and unpinned notes go to their sections in repository order`() = runTest {
        repository.notes.value = listOf(note(1, pinned = true), note(2, pinned = true), note(3), note(4))
        viewModel().state.test {
            val state = awaitItem()
            assertThat(state.pinned.map { it.id }).containsExactly(1L, 2L)
            assertThat(state.recent.map { it.id }).containsExactly(3L, 4L)
        }
    }

    @Test
    fun `with nothing pinned every note is in recent`() = runTest {
        repository.notes.value = listOf(note(1), note(2))
        viewModel().state.test {
            val state = awaitItem()
            assertThat(state.pinned.isEmpty()).isTrue()
            assertThat(state.recent.map { it.id }).containsExactly(1L, 2L)
        }
    }

    @Test
    fun `rows carry title and plain text preview and time since the edit - blank ones as they are`() = runTest {
        repository.notes.value = listOf(note(1, title = "Lisbon trip", edited = 3.hours, text = "Flights booked"), note(2, title = "", text = "", edited = 10.seconds))
        viewModel().state.test {
            val rows = awaitItem().recent
            assertThat(rows[0]).isEqualTo(NoteRowUi(1, "Lisbon trip", "Flights booked", TimeSince.Hours(3), isPinned = false))
            assertThat(rows[1]).isEqualTo(NoteRowUi(2, "", "", TimeSince.JustNow, isPinned = false))
        }
    }

    @Test
    fun `a long preview is cut without splitting an emoji`() = runTest {
        // 239 letters then an emoji: a cut at 240 would leave half of the surrogate pair.
        val text = "a".repeat(PREVIEW_MAX_CHARS - 1) + "😀" + "tail"
        repository.notes.value = listOf(note(1, text = text))
        viewModel().state.test {
            val preview = awaitItem().recent.single().preview
            assertThat(preview).isEqualTo("a".repeat(PREVIEW_MAX_CHARS - 1))
            assertThat(preview.last().isHighSurrogate()).isFalse()
        }
    }

    @Test
    fun `time labels move on every minute while the list is shown`() = runTest {
        repository.notes.value = listOf(note(1, edited = 59.minutes))
        viewModel().state.test {
            assertThat(awaitItem().recent.single().timeSince).isEqualTo(TimeSince.Minutes(59))
            clock.now = start + 1.minutes
            advanceTimeBy(1.minutes + 1.seconds)
            assertThat(awaitItem().recent.single().timeSince).isEqualTo(TimeSince.Hours(1))
        }
    }

    @Test
    fun `new note opens the created note`() = runTest {
        repository.listCreatedNotes = true
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            assertThat(awaitItem()).isEqualTo(NotesListEvent.NoteCreated(100L))
        }
    }

    @Test
    fun `a note that could not be created opens nothing and new note works again`() = runTest {
        repository.listCreatedNotes = true
        repository.createError = DataError.Local.DISK_FULL
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            expectNoEvents()
            repository.createError = null
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            assertThat(awaitItem()).isEqualTo(NotesListEvent.NoteCreated(100L))
        }
    }

    @Test
    fun `tapping new note again while the first is being created creates one note`() = runTest {
        repository.listCreatedNotes = true
        val gate = CompletableDeferred<Unit>()
        repository.createGate = gate
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            gate.complete(Unit)
            assertThat(awaitItem()).isEqualTo(NotesListEvent.NoteCreated(100L))
            expectNoEvents()
        }
        assertThat(repository.createCalls).isEqualTo(1)
    }

    @Test
    fun `new note opens only once the list shows the created note`() = runTest {
        repository.notes.value = listOf(note(1))
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            expectNoEvents()
            // A list change without the new note isn't enough.
            repository.notes.value = listOf(note(1, title = "Renamed"))
            expectNoEvents()
            repository.notes.value = listOf(note(100, edited = Duration.ZERO), note(1))
            assertThat(awaitItem()).isEqualTo(NotesListEvent.NoteCreated(100L))
        }
    }

    @Test
    fun `tapping new note while waiting for the list to show the first creates one note`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            repository.notes.value = listOf(note(100, edited = Duration.ZERO))
            assertThat(awaitItem()).isEqualTo(NotesListEvent.NoteCreated(100L))
            expectNoEvents()
        }
        assertThat(repository.createCalls).isEqualTo(1)
    }

    // ---------- Import ----------

    private fun picked(name: String, text: String = "## Agenda") = NotesListAction.OnImportResult(OpenFileResult.Picked(name, text.encodeToByteArray()))

    private fun importFailed(name: String, reason: ImportFailure) = NotesListEvent.ShowMessage(NotesListMessage.ImportFailed(name, reason))

    @Test
    fun `import opens the file picker and creates nothing yet`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnImportClick)
            assertThat(awaitItem()).isEqualTo(NotesListEvent.LaunchImportPicker)
        }
        assertThat(repository.createCalls).isEqualTo(0)
    }

    @Test
    fun `a picked file becomes a note with its decoded title and body and the list stays open`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(picked("Idées 💡👨‍👩‍👧.md", "- [ ] Café ☕"))
            expectNoEvents()
        }
        assertThat(repository.created).containsExactly("Idées 💡👨‍👩‍👧" to "- [ ] Café ☕")
    }

    @Test
    fun `importing the same file twice makes two notes with the same title`() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(picked("Ideas.md", "a"))
        viewModel.onAction(picked("Ideas.md", "a"))
        assertThat(repository.created).containsExactly("Ideas" to "a", "Ideas" to "a")
    }

    @Test
    fun `cancelling the picker says nothing`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnImportResult(OpenFileResult.Cancelled))
            expectNoEvents()
        }
        assertThat(repository.createCalls).isEqualTo(0)
    }

    @Test
    fun `a file the picker could not read is reported as unreadable by name`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnImportResult(OpenFileResult.Unreadable("notes.md")))
            assertThat(awaitItem()).isEqualTo(importFailed("notes.md", ImportFailure.UNREADABLE))
        }
        assertThat(repository.createCalls).isEqualTo(0)
    }

    @Test
    fun `files the codec rejects are reported with their own reason and create nothing`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            listOf(
                NoteImportError.NOT_MARKDOWN to ImportFailure.NOT_MARKDOWN,
                NoteImportError.UNREADABLE to ImportFailure.UNREADABLE,
            ).forEach { (error, reason) ->
                codec.decodeError = error
                viewModel.onAction(picked("scan.pdf"))
                assertThat(awaitItem(), name = "$error").isEqualTo(importFailed("scan.pdf", reason))
            }
        }
        assertThat(repository.createCalls).isEqualTo(0)
    }

    @Test
    fun `a full device is reported and try again has nothing to retry`() = runTest {
        repository.createError = DataError.Local.DISK_FULL
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(picked("notes.md"))
            assertThat(awaitItem()).isEqualTo(importFailed("notes.md", ImportFailure.DEVICE_FULL))
            viewModel.onAction(NotesListAction.OnRetryImport)
            expectNoEvents()
        }
        assertThat(repository.createCalls).isEqualTo(1)
    }

    @Test
    fun `a note that could not be saved is created again by try again - once`() = runTest {
        repository.createError = DataError.Local.UNKNOWN
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(picked("notes.md", "body"))
            assertThat(awaitItem()).isEqualTo(importFailed("notes.md", ImportFailure.STORAGE_FAILED))
            repository.createError = null
            viewModel.onAction(NotesListAction.OnRetryImport)
            viewModel.onAction(NotesListAction.OnRetryImport)
            expectNoEvents()
        }
        assertThat(repository.created).containsExactly("notes" to "body")
    }

    @Test
    fun `a second picked file while the first is saving is dropped`() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.createGate = gate
        val viewModel = viewModel()
        viewModel.onAction(picked("a.md"))
        viewModel.onAction(picked("b.md"))
        gate.complete(Unit)
        assertThat(repository.created.map { it.first }).containsExactly("a")
    }

    @Test
    fun `the imported row highlights until the fade has run - then the list forgets it`() = runTest {
        // The fake hands out id 100; the note is already in the list when the highlight starts.
        repository.notes.value = listOf(note(100, edited = Duration.ZERO), note(1))
        val viewModel = viewModel()
        viewModel.state.test {
            assertThat(awaitItem().justImportedId).isNull()
            viewModel.onAction(picked("Meeting notes.md"))
            val highlighted = awaitItem()
            assertThat(highlighted.justImportedId).isEqualTo(100L)
            assertThat(highlighted.recent.map { it.isJustImported }).containsExactly(true, false)
            advanceTimeBy(MarkyMotion.ROW_HIGHLIGHT_MS.toLong() - 1)
            expectNoEvents()
            advanceTimeBy(2)
            val faded = awaitItem()
            assertThat(faded.justImportedId).isNull()
            assertThat(faded.recent.none { it.isJustImported }).isTrue()
        }
    }

    @Test
    fun `new note clears the import highlight`() = runTest {
        val viewModel = viewModel()
        viewModel.state.test {
            awaitItem()
            viewModel.onAction(picked("a.md"))
            assertThat(awaitItem().justImportedId).isEqualTo(100L)
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            assertThat(awaitItem().justImportedId).isNull()
        }
        // The new note waits for the list to show it; let it, so the list's minute tick stops.
        repository.notes.value = listOf(note(101))
    }

    // ---------- Lazy index of a row ----------

    @Test
    fun `with labels the index counts the Pinned and Recent labels`() {
        val state = NotesListState(isLoading = false, pinned = listOf(row(1, true), row(2, true)), recent = listOf(row(3), row(4)))
        assertThat(state.lazyIndexOf(1)).isEqualTo(1)
        assertThat(state.lazyIndexOf(2)).isEqualTo(2)
        assertThat(state.lazyIndexOf(3)).isEqualTo(4)
        assertThat(state.lazyIndexOf(4)).isEqualTo(5)
    }

    @Test
    fun `without pinned notes there are no labels to count`() {
        val state = NotesListState(isLoading = false, recent = listOf(row(3), row(4)))
        assertThat(state.lazyIndexOf(3)).isEqualTo(0)
        assertThat(state.lazyIndexOf(4)).isEqualTo(1)
    }

    @Test
    fun `a note that is not in the list has no index - also with only pinned notes`() {
        assertThat(NotesListState(isLoading = false, pinned = listOf(row(1, true))).lazyIndexOf(9)).isNull()
        assertThat(NotesListState(isLoading = false).lazyIndexOf(1)).isNull()
    }

    // ---------- Sidebar selection ----------

    private fun row(id: Long, pinned: Boolean = false) = NoteRowUi(id, "", "", TimeSince.JustNow, pinned)

    @Test
    fun `an existing selection is kept`() {
        val state = NotesListState(isLoading = false, pinned = listOf(row(1, true)), recent = listOf(row(2)))
        assertThat(state.resolveSelection(2)).isEqualTo(2L)
    }

    @Test
    fun `no selection or a deleted note selects the first note - pinned first`() {
        val state = NotesListState(isLoading = false, pinned = listOf(row(5, true)), recent = listOf(row(2)))
        assertThat(state.resolveSelection(null)).isEqualTo(5L)
        assertThat(state.resolveSelection(99)).isEqualTo(5L)
    }

    @Test
    fun `with no notes the selection is cleared`() {
        assertThat(NotesListState(isLoading = false).resolveSelection(3)).isNull()
    }

    @Test
    fun `while loading the selection is left alone`() {
        assertThat(NotesListState().resolveSelection(3)).isEqualTo(3L)
        assertThat(NotesListState().resolveSelection(null)).isNull()
    }
}
