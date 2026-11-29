package io.kotelliada.marky.feature.search.presentation.search

import androidx.compose.runtime.Stable
import io.kotelliada.marky.core.domain.note.HighlightedText
import io.kotelliada.marky.core.domain.note.NoteSearchResult
import io.kotelliada.marky.core.presentation.time.TimeSince
import io.kotelliada.marky.core.presentation.time.timeSince
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** Phone: Search is its own screen. Sidebar: it replaces the list in the desktop sidebar. */
enum class SearchLayout { Phone, Sidebar }

/** What the results area shows. */
enum class SearchStatus {
    /** Nothing typed yet: "Search your notes". */
    Start,

    /** The first results for the query are on their way; nothing is drawn, so "no results" never flashes. */
    Searching,

    /** "No notes match “…”". */
    NoResults,

    Results,
}

/**
 * @property query the field's text, exactly as typed.
 * @property results title matches first, then text matches, each most recently edited first.
 *   Null until the first results for a typed query arrive; while a changed query is searched
 *   the previous results stay, so the list doesn't blink on every keystroke.
 */
@Stable
data class SearchState(
    val query: String = "",
    val results: List<SearchResultUi>? = null,
) {
    val status: SearchStatus
        get() = when {
            query.isBlank() -> SearchStatus.Start
            results == null -> SearchStatus.Searching
            results.isEmpty() -> SearchStatus.NoResults
            else -> SearchStatus.Results
        }
}

/**
 * One result row: [title] and [snippet] carry the matched words to highlight. An empty title
 * or snippet reads "Untitled" or "No text yet" in the row.
 */
data class SearchResultUi(
    val id: Long,
    val title: HighlightedText,
    val snippet: HighlightedText,
    val timeSince: TimeSince,
    val isPinned: Boolean,
)

sealed interface SearchAction {
    data class OnQueryChange(val query: String) : SearchAction

    /** The field's clear button, and closing search: it opens empty next time. */
    data object OnClearClick : SearchAction
}

internal fun NoteSearchResult.toSearchResultUi(now: Instant, timeZone: TimeZone): SearchResultUi = SearchResultUi(
    id = id,
    title = title,
    snippet = snippet,
    timeSince = timeSince(editedAt, now, timeZone),
    isPinned = pinned,
)
