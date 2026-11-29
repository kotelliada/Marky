package io.kotelliada.marky.feature.notes.presentation.list

import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.domain.note.NoteRepository
import io.kotelliada.marky.core.domain.note.NoteSearchResult
import io.kotelliada.marky.core.domain.util.DataError
import io.kotelliada.marky.core.domain.util.EmptyResult
import io.kotelliada.marky.core.domain.util.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

/**
 * In-memory notes. [createError] makes createNote fail; [createGate] holds it until completed.
 * [created] records the title and body of every note created, in order. With [listCreatedNotes]
 * a created note is added to [notes], as the database list would show it.
 */
class FakeNoteRepository : NoteRepository {

    val notes = MutableStateFlow<List<Note>>(emptyList())
    var createError: DataError.Local? = null
    var createGate: CompletableDeferred<Unit>? = null
    var listCreatedNotes = false
    var createCalls = 0
        private set
    val created = mutableListOf<Pair<String, String>>()
    private var nextId = 100L

    override fun observeNotes(): Flow<List<Note>> = notes

    override fun observeNote(id: Long): Flow<Note?> = notes.map { all -> all.firstOrNull { it.id == id } }

    override suspend fun createNote(title: String, body: String): Result<Long, DataError.Local> {
        createCalls++
        createGate?.await()
        createError?.let { return Result.Error(it) }
        created += title to body
        val id = nextId++
        if (listCreatedNotes) {
            notes.value = listOf(Note(id, title, body, plainText = body, pinned = false, createdAt = Instant.DISTANT_PAST, editedAt = Instant.DISTANT_PAST)) + notes.value
        }
        return Result.Success(id)
    }

    override suspend fun updateNote(id: Long, title: String, body: String): EmptyResult<DataError.Local> = Result.Success(Unit)

    override suspend fun setPinned(id: Long, pinned: Boolean): EmptyResult<DataError.Local> = Result.Success(Unit)

    override suspend fun deleteNote(id: Long): EmptyResult<DataError.Local> = Result.Success(Unit)

    override fun search(query: String): Flow<List<NoteSearchResult>> = flowOf(emptyList())
}
