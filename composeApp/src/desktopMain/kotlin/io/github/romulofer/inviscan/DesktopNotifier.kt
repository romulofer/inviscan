package io.github.romulofer.inviscan

import io.github.romulofer.inviscan.platform.Notifier
import io.github.romulofer.inviscan.platform.Os
import io.github.romulofer.inviscan.platform.ScanNotice
import java.awt.Color
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Avisos pelo sistema: `notify-send` no Linux, onde muitos ambientes não têm mais bandeja, e a
 * bandeja do AWT nos demais. Clicar no aviso da bandeja chama [onOpen] com o id do scan.
 */
class DesktopNotifier(private val os: Os) : Notifier {
    var onOpen: (scanId: String) -> Unit = {}
    private var icon: TrayIcon? = null
    private var lastScanId: String? = null

    override fun notify(notice: ScanNotice) {
        if (os == Os.Linux && notifySend(notice)) return
        tray(notice)
    }

    /** Sem a bandeja, o aviso some com o processo: quem vai terminar logo precisa esperar que ele seja lido. */
    val vanishesOnExit: Boolean get() = icon != null

    private fun notifySend(notice: ScanNotice): Boolean = try {
        val process = ProcessBuilder("notify-send", "--app-name=InviScan", "--", notice.title, notice.text)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        // Falha, por exemplo, quando não há sessão gráfica (cron).
        process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0
    } catch (_: IOException) {
        false
    }

    @Synchronized
    private fun tray(notice: ScanNotice) {
        if (!SystemTray.isSupported()) return
        lastScanId = notice.scanId
        val shown = icon ?: TrayIcon(drawIcon(), "InviScan").apply {
            isImageAutoSize = true
            addActionListener { lastScanId?.let(onOpen) }
            SystemTray.getSystemTray().add(this)
        }.also { icon = it }
        shown.displayMessage(notice.title, notice.text, TrayIcon.MessageType.INFO)
    }

    private fun drawIcon() = BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB).apply {
        createGraphics().run {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            color = Color(0x15, 0x65, 0xC0)
            fillOval(1, 1, 30, 30)
            color = Color.WHITE
            fillOval(10, 10, 12, 12)
            dispose()
        }
    }
}
