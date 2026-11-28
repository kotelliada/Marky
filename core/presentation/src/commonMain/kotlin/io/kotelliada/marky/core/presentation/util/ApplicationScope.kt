package io.kotelliada.marky.core.presentation.util

import kotlinx.coroutines.CoroutineScope

/**
 * A scope that lives as long as the app, for work that must finish after a screen is gone, such
 * as saving the last keystrokes of a note when its screen closes. Provided once by the app.
 */
class ApplicationScope(scope: CoroutineScope) : CoroutineScope by scope
