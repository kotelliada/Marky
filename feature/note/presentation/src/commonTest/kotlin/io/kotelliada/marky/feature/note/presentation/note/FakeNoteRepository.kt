package io.kotelliada.marky.feature.note.presentation.note

import io.kotelliada.marky.core.domain.note.Note
import io.kotelliada.marky.core.domain.note.NoteRepository
import io.kotelliada.marky.core.domain.note.NoteSearchResult
import io.kotelliada.marky.core.domain.util.DataError
import io.kotelliada.marky.core.domain.util.EmptyResult
import io.kotelliada.marky.core.domain.util.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlin.time.Clock

/** In-memory notes that record every write. Set an error to make the next writes of that kind fail. */
class FakeNoteRepository(private val clock: Clock) : NoteRepository {

    val notes = MutableStateFlow<Map<Long, Note>>(emptyMap())
    val updates = mutableListOf<Pair<String, String>>()
    val pinCalls = mutableListOf<Boolean>()
    var deleteCalls = 0
        private set
    var updateError: DataError.Local? = null
    var pinError: DataError.Local? = null
    var deleteError: DataError.Local? = null

    fun put(note: Note) = notes.update { it + (note.id to note) }

    override fun observeNotes(): Flow<List<Note>> = notes.map { it.values.toList() }

    override fun observeNote(id: Long): Flow<Note?> = notes.map { it[id] }

    override suspend fun createNote(title: String, body: String): Result<Long, DataError.Local> = Result.Error(DataError.Local.UNKNOWN)

    override suspend fun updateNote(id: Long, title: String, body: String): EmptyResult<DataError.Local> {
        updates += title to body
        updateError?.let { return Result.Error(it) }
        val note = notes.value[id] ?: return Result.Error(DataError.Local.NOT_FOUND)
        put(note.copy(title = title, body = body, plainText = body, editedAt = clock.now()))
        return Result.Success(Unit)
    }

    override suspend fun setPinned(id: Long, pinned: Boolean): EmptyResult<DataError.Local> {
        pinCalls += pinned
        pinError?.let { return Result.Error(it) }
        val note = notes.value[id] ?: return Result.Error(DataError.Local.NOT_FOUND)
        put(note.copy(pinned = pinned))
        return Result.Success(Unit)
    }

    override suspend fun deleteNote(id: Long): EmptyResult<DataError.Local> {
        deleteCalls++
        deleteError?.let { return Result.Error(it) }
        if (notes.value[id] == null) return Result.Error(DataError.Local.NOT_FOUND)
        notes.update { it - id }
        return Result.Success(Unit)
    }

    override fun search(query: String): Flow<List<NoteSearchResult>> = flowOf(emptyList())
}
