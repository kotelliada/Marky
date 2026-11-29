package io.kotelliada.marky.feature.search.presentation.di

import io.kotelliada.marky.feature.search.presentation.search.SearchViewModel
import kotlinx.datetime.TimeZone
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val searchPresentationModule = module {
    // Lambda form: the time zone is read from the system, not from the graph.
    viewModel {
        SearchViewModel(
            noteRepository = get(),
            clock = get(),
            timeZone = TimeZone.currentSystemDefault(),
            savedStateHandle = get(),
        )
    }
}
