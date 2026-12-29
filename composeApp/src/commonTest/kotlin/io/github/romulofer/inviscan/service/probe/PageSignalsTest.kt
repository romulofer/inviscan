package io.github.romulofer.inviscan.service.probe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PageSignalsTest {
    @Test
    fun achaContasDeMedicao() {
        val html = """
            <script async src="https://www.googletagmanager.com/gtag/js?id=G-AB12CD34EF"></script>
            <script>ga('create', 'UA-7654321-3'); ga('create', 'UA-7654321-9'); fbq('init', '9876543210123');</script>
            <iframe src="https://www.googletagmanager.com/ns.html?id=GTM-K9XYZ12"></iframe>
            <ins data-ad-client="ca-pub-9988776655443322"></ins>
        """
        assertEquals(listOf("G-AB12CD34EF", "GTM-K9XYZ12", "UA-7654321", "ca-pub-9988776655443322", "fb-9876543210123"), analyticsIds(html))
    }

    @Test
    fun ignoraExemplosETextosParecidos() {
        assertEquals(emptyList(), analyticsIds("G-XXXXXXXXXX UA-000000-1 UA-123456-1 IMG-AB12CD34EF x-G-AB12CD34EF G-AB12CD34EF-9 G-AB12"))
    }

    @Test
    fun achaOIconeDeclarado() {
        assertEquals("/a.png?v=1&w=2", declaredIcon("""<link rel="stylesheet" href="/s.css"><LINK href='/a.png?v=1&amp;w=2' rel='shortcut icon'>"""))
        assertEquals("/b.ico", declaredIcon("<link rel=icon href=/b.ico>"))
        assertNull(declaredIcon("""<link rel="apple-touch-icon" href="/t.png"><link rel="mask-icon" href="/m.svg"><link rel="icon-x" href="/x">"""))
        assertNull(declaredIcon("""<link rel="icon" href="data:image/png;base64,AAAA">"""))
    }

    @Test
    fun paginaMaliciosaNaoTravaOScan() {
        val started = kotlin.time.TimeSource.Monotonic.markNow()
        for (piece in listOf("<link ", "<link rel=", "fbq('init'", "ca-pub-", "<link rel=icon href=\"")) {
            val html = piece.repeat(64 * 1024 / piece.length)
            analyticsIds(html)
            declaredIcon(html)
        }
        assertEquals(true, started.elapsedNow().inWholeSeconds < 5)
    }
}
