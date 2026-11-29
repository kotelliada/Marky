package io.kotelliada.marky.feature.search.presentation.search

import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.domain.note.NoteRepository
import io.kotelliada.marky.core.domain.note.NoteSearchResult
import io.kotelliada.marky.core.domain.util.DataError
import io.kotelliada.marky.core.domain.util.EmptyResult
import io.kotelliada.marky.core.domain.util.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Search only. Each query gets its own flow, which emits nothing until [results] for it is set,
 * like a query still running. [searches] records every query asked, in order.
 */
class FakeNoteRepository : NoteRepository {

    val searches = mutableListOf<String>()
    private val flows = mutableMapOf<String, MutableSharedFlow<List<NoteSearchResult>>>()

    fun results(query: String, found: List<NoteSearchResult>) {
        flow(query).tryEmit(found)
    }

    private fun flow(query: String) = flows.getOrPut(query) { MutableSharedFlow(replay = 1) }

    override fun search(query: String): Flow<List<NoteSearchResult>> {
        searches += query
        return flow(query)
    }

    override fun observeNotes(): Flow<List<Note>> = emptyFlow()

    override fun observeNote(id: Long): Flow<Note?> = emptyFlow()

    override suspend fun createNote(title: String, body: String): Result<Long, DataError.Local> = Result.Error(DataError.Local.UNKNOWN)

    override suspend fun updateNote(id: Long, title: String, body: String): EmptyResult<DataError.Local> = Result.Error(DataError.Local.UNKNOWN)

    override suspend fun setPinned(id: Long, pinned: Boolean): EmptyResult<DataError.Local> = Result.Error(DataError.Local.UNKNOWN)

    override suspend fun deleteNote(id: Long): EmptyResult<DataError.Local> = Result.Error(DataError.Local.UNKNOWN)
}
