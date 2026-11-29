package io.kotelliada.marky.feature.notes.presentation.di

import io.kotelliada.marky.feature.notes.presentation.list.NotesListViewModel
import kotlinx.datetime.TimeZone
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val notesPresentationModule = module {
    // Lambda form: the time zone is read from the system, not from the graph.
    viewModel { NotesListViewModel(noteRepository = get(), noteFileCodec = get(), clock = get(), timeZone = TimeZone.currentSystemDefault()) }
}
