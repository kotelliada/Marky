package io.kotelliada.marky.feature.search.presentation.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.kotelliada.marky.core.domain.note.NoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Full-text search over every note. Ranking and snippets come from [NoteRepository.search];
 * this keeps the typed query (also across process death) and turns results into rows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val noteRepository: NoteRepository,
    private val clock: Clock,
    private val timeZone: TimeZone,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val query = MutableStateFlow(savedStateHandle[QUERY_KEY] ?: "")

    /** Time labels ("3m", "Yesterday") move on once a minute while results are shown. */
    private val minuteTicks: Flow<Instant> = flow {
        while (true) {
            emit(clock.now())
            delay(1.minutes)
        }
    }

    // No debounce: the search is a local FTS query, and a newer query cancels the older one.
    private val results: Flow<List<SearchResultUi>?> = query
        .map { it.trim() }
        .distinctUntilChanged()
        .flatMapLatest { words ->
            if (words.isEmpty()) {
                flowOf(null)
            } else {
                combine(noteRepository.search(words), minuteTicks) { found, _ ->
                    val now = clock.now()
                    found.map { it.toSearchResultUi(now, timeZone) }
                }
            }
        }

    val state: StateFlow<SearchState> =
        // A cleared query drops its rows at once, before the results flow catches up.
        combine(query, results) { query, results -> SearchState(query, if (query.isBlank()) null else results) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchState(query.value))

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.OnQueryChange -> setQuery(action.query)
            SearchAction.OnClearClick -> setQuery("")
        }
    }

    private fun setQuery(value: String) {
        savedStateHandle[QUERY_KEY] = value
        query.value = value
    }

    private companion object {
        const val QUERY_KEY = "query"
    }
}
