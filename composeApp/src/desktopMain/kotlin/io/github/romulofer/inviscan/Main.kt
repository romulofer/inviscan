package io.github.romulofer.inviscan

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    val container = createDesktopContainer()
    Window(onCloseRequest = ::exitApplication, title = "InviScan") { App(container) }
}
