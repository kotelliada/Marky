package io.kotelliada.marky

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.kotelliada.marky.di.initKoin
import java.awt.Dimension

fun main() {
    initKoin()
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Marky",
            // Design reference frame: 1120 × 720, minimum 960 × 600 ("Platforms and Compose").
            state = rememberWindowState(size = DpSize(1120.dp, 720.dp)),
        ) {
            window.minimumSize = Dimension(960, 600)
            App()
        }
    }
}
