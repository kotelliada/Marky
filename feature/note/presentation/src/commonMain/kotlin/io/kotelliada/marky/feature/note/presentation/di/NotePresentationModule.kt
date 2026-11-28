package io.kotelliada.marky.feature.note.presentation.di

import io.kotelliada.marky.feature.note.presentation.note.NoteViewModel
import kotlinx.datetime.TimeZone
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val notePresentationModule = module {
    // Lambda form: the note id and isNew come from the route, the time zone from the system.
    viewModel { (noteId: Long, isNew: Boolean) ->
        NoteViewModel(
            noteId = noteId,
            isNew = isNew,
            noteRepository = get(),
            noteFileCodec = get(),
            clock = get(),
            timeZone = TimeZone.currentSystemDefault(),
            applicationScope = get(),
        )
    }
}
