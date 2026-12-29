package io.github.romulofer.inviscan.service.related

import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.support.FakeHttpTransport
import io.github.romulofer.inviscan.support.response
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.faviconHash
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FaviconFetcherTest {
    private val http = FakeHttpTransport()
    private val icon = faviconHash("icon".encodeToByteArray())

    private suspend fun fetch(vararg targets: IconTarget, scope: ScopeMatcher? = null) =
        FaviconFetcher(http, listOf(HttpHeader("X-Bug-Bounty", "me")), "UA/1", scope, 5, null).hashes(targets.toList())

    private val urls get() = http.requests.map { it.url }

    @Test
    fun usaOIconeDeclaradoComOsCabecalhosDoPerfil() = runTest {
        http.responder = { response(200, "icon") }
        assertEquals(mapOf("a.example.com" to icon), fetch(IconTarget("a.example.com", "https://a.example.com/app/", "https://a.example.com/i.png")))
        assertEquals(listOf("https://a.example.com/i.png"), urls)
        assertEquals(listOf("X-Bug-Bounty" to "me"), http.requests.single().headers)
        assertEquals("UA/1", http.requests.single().userAgent)
    }

    @Test
    fun iconeForaDoEscopoNaoEAberto() = runTest {
        http.responder = { response(200, "icon") }
        val target = IconTarget("a.example.com", "https://a.example.com/x/y", "https://cdn.outro.com/i.png")
        fetch(target)
        fetch(target, scope = ScopeMatcher(include = listOf("*.example.com")))
        assertEquals(setOf("https://a.example.com/favicon.ico"), urls.toSet())
        fetch(target.copy(icon = "https://cdn.example.com/i.png"), scope = ScopeMatcher(include = listOf("*.example.com")))
        assertEquals("https://cdn.example.com/i.png", urls.last())
    }

    @Test
    fun soSegueRedirecionamentoPermitido() = runTest {
        http.responder = { r ->
            when (r.url) {
                "https://a.example.com/favicon.ico" -> response(302, headers = mapOf("Location" to listOf("/real.ico")))
                "https://b.example.com/favicon.ico" -> response(302, headers = mapOf("Location" to listOf("https://outro.com/i.ico")))
                else -> response(200, "icon")
            }
        }
        val found = fetch(IconTarget("a.example.com", "https://a.example.com"), IconTarget("b.example.com", "https://b.example.com"))
        assertEquals(mapOf("a.example.com" to icon), found)
        assertTrue(urls.none { "outro.com" in it })
    }

    @Test
    fun paginasErrosERespostasCortadasNaoSaoIcones() = runTest {
        http.responder = { r ->
            when (r.url.substringAfter("//").substringBefore('.')) {
                "a" -> response(200, "<p>oi", mapOf("Content-Type" to listOf("text/html; charset=utf-8")))
                "b" -> response(200, "\n<!DOCTYPE html><p>oi")
                "c" -> response(404, "icon")
                "d" -> response(200, "icon", truncated = true)
                "e" -> response(200)
                else -> throw java.io.IOException("recusou")
            }
        }
        assertTrue(fetch(*"abcdef".map { IconTarget("$it.example.com", "https://$it.example.com") }.toTypedArray()).isEmpty())
    }

    @Test
    fun mesmoEnderecoGastaUmaRequisicao() = runTest {
        http.responder = { response(200, "icon") }
        val found = fetch(IconTarget("a.example.com", "https://www.example.com/"), IconTarget("b.example.com", "https://www.example.com/"))
        assertEquals(setOf("a.example.com", "b.example.com"), found.keys)
        assertEquals(1, http.requests.size)
    }
}
