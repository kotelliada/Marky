package io.kotelliada.marky.di

import io.kotelliada.marky.core.presentation.util.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/** App-wide objects that belong to no feature. */
val appModule = module {
    // Outlives screens: a note's last change still saves after its screen closes.
    single { ApplicationScope(CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
}
