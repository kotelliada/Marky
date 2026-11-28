package io.kotelliada.marky.feature.note.presentation.note

import androidx.compose.ui.platform.ClipEntry

/** A clipboard entry holding plain [text] (a code block's code). */
internal expect fun plainTextClipEntry(text: String): ClipEntry
