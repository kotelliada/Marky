package io.kotelliada.marky.feature.search.presentation.search

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import io.kotelliada.marky.core.domain.note.HighlightedText
import io.kotelliada.marky.core.domain.note.NoteSearchResult
import io.kotelliada.marky.core.presentation.time.TimeSince
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
class SearchViewModelTest {

    // Break vectors:
    // - nothing typed, or only whitespace (spaces, tabs, newlines): "start typing", no query run
    // - a typed query before its results arrive must not read as "no results"
    // - results keep the repository's order (title matches first) with highlights, pin and time
    // - no results; results that change while shown (a note edited elsewhere)
    // - the field shows the query exactly as typed, but the search runs on the trimmed words,
    //   once per distinct query; emoji, accents and punctuation reach the repository unchanged
    // - a changed query: the old query's late results are ignored, and the previous rows stay
    //   until the new ones arrive (no blink); clearing drops them at once
    // - process death: the query is saved and restored
    // - time labels move on with the minute tick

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

    private fun viewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
        SearchViewModel(repository, clock, TimeZone.UTC, savedStateHandle)

    private fun result(
        id: Long,
        title: HighlightedText = HighlightedText("Note $id"),
        snippet: HighlightedText = HighlightedText("text"),
        pinned: Boolean = false,
        edited: Duration = 1.hours,
        titleMatch: Boolean = false,
    ) = NoteSearchResult(id, title, snippet, pinned, start - edited, titleMatch)

    private fun SearchViewModel.type(query: String) = onAction(SearchAction.OnQueryChange(query))

    @Test
    fun `nothing typed is the start state and runs no search`() = runTest {
        viewModel().state.test {
            val state = awaitItem()
            assertThat(state.status).isEqualTo(SearchStatus.Start)
            assertThat(state.results).isNull()
        }
        assertThat(repository.searches).isEmpty()
    }

    @Test
    fun `whitespace only is still the start state and runs no search`() = runTest {
        val viewModel = viewModel()
        viewModel.state.test {
            awaitItem()
            viewModel.type(" \t\n ")
            val state = awaitItem()
            assertThat(state.query).isEqualTo(" \t\n ")
            assertThat(state.status).isEqualTo(SearchStatus.Start)
        }
        assertThat(repository.searches).isEmpty()
    }

    @Test
    fun `a typed query is searching - not no results - until its results arrive`() = runTest {
        val viewModel = viewModel()
        viewModel.state.test {
            awaitItem()
            viewModel.type("lisbon")
            assertThat(awaitItem().status).isEqualTo(SearchStatus.Searching)
            repository.results("lisbon", emptyList())
            assertThat(awaitItem().status).isEqualTo(SearchStatus.NoResults)
        }
    }

    @Test
    fun `results keep the repository order with highlights pin and time since the edit`() = runTest {
        val title = HighlightedText("Book notes: Deep Work", listOf(5..9))
        val snippet = HighlightedText("…Release notes draft", listOf(9..13))
        val viewModel = viewModel()
        viewModel.state.test {
            awaitItem()
            viewModel.type("notes")
            awaitItem()
            repository.results(
                "notes",
                listOf(
                    result(4, title = title, edited = 2.hours, titleMatch = true),
                    result(1, snippet = snippet, pinned = true, edited = 10.seconds),
                ),
            )
            val state = awaitItem()
            assertThat(state.status).isEqualTo(SearchStatus.Results)
            assertThat(state.results).isEqualTo(
                listOf(
                    SearchResultUi(4, title, HighlightedText("text"), TimeSince.Hours(2), isPinned = false),
                    SearchResultUi(1, HighlightedText("Note 1"), snippet, TimeSince.JustNow, isPinned = true),
                ),
            )
        }
    }

    @Test
    fun `results shown update when the repository finds something new`() = runTest {
        val viewModel = viewModel()
        viewModel.state.test {
            awaitItem()
            viewModel.type("tram")
            awaitItem()
            repository.results("tram", listOf(result(1)))
            assertThat(awaitItem().results?.map { it.id }).isEqualTo(listOf(1L))
            repository.results("tram", listOf(result(2), result(1)))
            assertThat(awaitItem().results?.map { it.id }).isEqualTo(listOf(2L, 1L))
        }
    }

    @Test
    fun `the search runs on the trimmed words with emoji accents and punctuation unchanged`() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        viewModel.type("  Café 👍🏽 Ünïcödé  ")
        viewModel.type("!!!")
        viewModel.type("👨‍👩‍👧‍👦")
        assertThat(repository.searches).containsExactly("Café 👍🏽 Ünïcödé", "!!!", "👨‍👩‍👧‍👦")
    }

    @Test
    fun `a query that only gains surrounding spaces is not searched again`() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        viewModel.type("lisbon")
        viewModel.type("lisbon ")
        viewModel.type(" lisbon ")
        assertThat(repository.searches).containsExactly("lisbon")
        assertThat(viewModel.state.value.query).isEqualTo(" lisbon ")
    }

    @Test
    fun `after the query changes its old results are ignored and the previous rows stay until new ones arrive`() = runTest {
        val viewModel = viewModel()
        viewModel.state.test {
            awaitItem()
            viewModel.type("lis")
            awaitItem()
            repository.results("lis", listOf(result(1), result(2)))
            awaitItem()
            viewModel.type("lisb")
            val changed = awaitItem()
            assertThat(changed.query).isEqualTo("lisb")
            assertThat(changed.results?.map { it.id }).isEqualTo(listOf(1L, 2L))
            repository.results("lis", listOf(result(9)))
            expectNoEvents()
            repository.results("lisb", listOf(result(1)))
            assertThat(awaitItem().results?.map { it.id }).isEqualTo(listOf(1L))
        }
    }

    @Test
    fun `clearing drops the results at once and goes back to the start state`() = runTest {
        val viewModel = viewModel()
        viewModel.state.test {
            awaitItem()
            viewModel.type("lisbon")
            awaitItem()
            repository.results("lisbon", listOf(result(1)))
            awaitItem()
            viewModel.onAction(SearchAction.OnClearClick)
            val cleared = awaitItem()
            assertThat(cleared.query).isEqualTo("")
            assertThat(cleared.results).isNull()
            assertThat(cleared.status).isEqualTo(SearchStatus.Start)
        }
    }

    @Test
    fun `the query is saved for process death and restored from it`() = runTest {
        val handle = SavedStateHandle()
        viewModel(handle).type("tram 28")
        assertThat(handle.get<String>("query")).isEqualTo("tram 28")

        repository.results("tram 28", listOf(result(3)))
        viewModel(handle).state.test {
            val restored = awaitItem()
            assertThat(restored.query).isEqualTo("tram 28")
            assertThat(restored.results?.map { it.id }).isEqualTo(listOf(3L))
        }
    }

    @Test
    fun `time labels move on every minute while results are shown`() = runTest {
        repository.results("lisbon", listOf(result(1, edited = 59.minutes)))
        val viewModel = viewModel(SavedStateHandle(mapOf("query" to "lisbon")))
        viewModel.state.test {
            assertThat(awaitItem().results?.single()?.timeSince).isEqualTo(TimeSince.Minutes(59))
            clock.now = start + 1.minutes
            advanceTimeBy(1.minutes + 1.seconds)
            assertThat(awaitItem().results?.single()?.timeSince).isEqualTo(TimeSince.Hours(1))
        }
    }
}
