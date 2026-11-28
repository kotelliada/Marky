package io.kotelliada.marky.core.data.sample

import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import kotlin.time.Clock

/**
 * Inserts [SampleNotes] when the database file is created, which happens once per install. A user
 * who later deletes every note sees the empty list, not the samples again. Room has already
 * created the tables and the FTS sync triggers at this point, so the samples are searchable.
 */
internal class SeedSampleNotes(private val clock: Clock) : RoomDatabase.Callback() {

    // Room calls this inside the exclusive transaction that creates the schema, so the samples
    // and the tables are created together or not at all. Starting another transaction here fails.
    override fun onCreate(connection: SQLiteConnection) {
        val notes = SampleNotes.entities(clock.now().toEpochMilliseconds())
        connection.prepare(
            "INSERT INTO notes (title, body, bodyText, pinned, createdAt, editedAt) VALUES (?, ?, ?, ?, ?, ?)",
        ).use { statement ->
            notes.forEach { note ->
                statement.bindText(1, note.title)
                statement.bindText(2, note.body)
                statement.bindText(3, note.bodyText)
                statement.bindLong(4, if (note.pinned) 1L else 0L)
                statement.bindLong(5, note.createdAt)
                statement.bindLong(6, note.editedAt)
                statement.step()
                statement.reset()
            }
        }
    }
}
