package io.kotelliada.marky.feature.note.presentation.note

import io.kotelliada.marky.core.domain.file.ExportedNote
import io.kotelliada.marky.core.domain.file.ImportedNote
import io.kotelliada.marky.core.domain.file.NoteFileCodec
import io.kotelliada.marky.core.domain.file.NoteImportError
import io.kotelliada.marky.core.domain.util.Result

/** Names the file after the title (or [untitled]) and keeps the body as UTF-8. */
class FakeNoteFileCodec : NoteFileCodec {
    override fun decode(fileName: String, bytes: ByteArray): Result<ImportedNote, NoteImportError> =
        Result.Error(NoteImportError.UNREADABLE)

    override fun encode(title: String, body: String, untitled: String): ExportedNote =
        ExportedNote("${title.ifBlank { untitled }}.md", body.encodeToByteArray())
}
