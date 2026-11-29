package io.kotelliada.marky.feature.notes.presentation.list

import io.kotelliada.marky.core.domain.file.ExportedNote
import io.kotelliada.marky.core.domain.file.ImportedNote
import io.kotelliada.marky.core.domain.file.NoteFileCodec
import io.kotelliada.marky.core.domain.file.NoteImportError
import io.kotelliada.marky.core.domain.util.Result

/** Decodes like the real codec's happy path (name minus `.md`, bytes as text) unless [decodeError] is set. */
class FakeNoteFileCodec : NoteFileCodec {

    var decodeError: NoteImportError? = null

    override fun decode(fileName: String, bytes: ByteArray): Result<ImportedNote, NoteImportError> {
        decodeError?.let { return Result.Error(it) }
        return Result.Success(ImportedNote(fileName.dropLast(".md".length), bytes.decodeToString()))
    }

    override fun encode(title: String, body: String, untitled: String): ExportedNote =
        ExportedNote("${title.ifBlank { untitled }}.md", body.encodeToByteArray())
}
