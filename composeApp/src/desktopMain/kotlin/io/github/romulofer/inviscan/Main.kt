package io.github.romulofer.inviscan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.seconds

fun main(args: Array<String>) {
    val env = DesktopEnv()
    val lock = InstanceLock(env.supportDir)
    val notifier = DesktopNotifier(env.os)
    val container = createDesktopContainer(env, notifier)
    // Também vale para Ctrl+C e para o systemd: encerra as ferramentas externas e grava o progresso.
    Runtime.getRuntime().addShutdownHook(Thread { runBlocking { container.shutdown() } })
    if (args.isNotEmpty()) exitProcess(runBlocking { Cli(container, lock, notifier).run(parseCli(args.toList(), container.strings())) })
    openWindow(container, lock, notifier)
}

private fun openWindow(container: AppContainer, lock: InstanceLock, notifier: DesktopNotifier) = application {
    notifier.onOpen = { container.scanToOpen.value = it }
    val icon = remember { BitmapPainter(Image.makeFromEncoded(checkNotNull(InstanceLock::class.java.getResourceAsStream("/inviscan.png")).use { it.readBytes() }).toComposeImageBitmap()) }
    Window(onCloseRequest = ::exitApplication, title = "InviScan", icon = icon) {
        var ready by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) { while (!lock.tryAcquire()) delay(1.seconds) }
            ready = true
            container.watchWindows()
            container.scope.launch(Dispatchers.IO) { container.monitors.watch() }
        }
        if (ready) App(container) else Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) { Text(container.strings().alreadyRunning) }
    }
}
