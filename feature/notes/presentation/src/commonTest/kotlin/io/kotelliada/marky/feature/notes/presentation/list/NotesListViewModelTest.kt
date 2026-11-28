package io.kotelliada.marky.feature.notes.presentation.list

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.domain.util.DataError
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
    // - selection fallback: kept, moved to the first note, cleared, left alone while loading

    private val start = Instant.parse("2026-11-23T12:00:00Z")
    private lateinit var repository: FakeNoteRepository
    private lateinit var clock: FakeClock

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = FakeNoteRepository()
        clock = FakeClock(start)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = NotesListViewModel(repository, clock, TimeZone.UTC)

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
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnNewNoteClick)
            assertThat(awaitItem()).isEqualTo(NotesListEvent.NoteCreated(100L))
        }
    }

    @Test
    fun `a note that could not be created opens nothing and new note works again`() = runTest {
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
    fun `import does nothing yet`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onAction(NotesListAction.OnImportClick)
            expectNoEvents()
        }
        assertThat(repository.createCalls).isEqualTo(0)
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
