package io.github.romulofer.inviscan.util

import kotlin.test.Test
import kotlin.test.assertEquals

class CommandMaskTest {
    private fun mask(vararg command: String, secrets: List<String> = emptyList()) = maskCommand(command.toList(), secrets)

    @Test
    fun comandoSemSegredosNaoMuda() {
        val command = listOf("/bin/ffuf", "-w", "/tmp/a b.txt", "-u", "http://FUZZ.example.com", "-mc", "200", "-t", "5")
        assertEquals(command, maskCommand(command, emptyList()))
    }

    @Test
    fun valorDeCabecalhoSomeEONomeFica() {
        assertEquals(listOf("ffuf", "-H", "Cookie: ****", "-rate", "5"), mask("ffuf", "-H", "Cookie: sid=1: 2", "-rate", "5"))
        assertEquals(listOf("gowitness", "--chrome-header", "X-Id: ****"), mask("gowitness", "--chrome-header", "X-Id: eu"))
        assertEquals(listOf("x", "--header=X-Id: ****"), mask("x", "--header=X-Id: eu"))
        assertEquals(listOf("x", "-H", "****"), mask("x", "-H", "sem-dois-pontos"))
    }

    @Test
    fun cookieCredencialNaUrlEParametroSecretoSomem() {
        assertEquals(listOf("ffuf", "-b", "****", "--cookie=****"), mask("ffuf", "-b", "sid=1", "--cookie=sid=2"))
        assertEquals(listOf("ffuf", "-x", "http://****@proxy:8080"), mask("ffuf", "-x", "http://eu:senha@proxy:8080"))
        assertEquals(
            listOf("GET", "https://api.test/?q=example.com&api_key=****&output=json"),
            mask("GET", "https://api.test/?q=example.com&api_key=abc123&output=json"),
        )
    }

    @Test
    fun segredoConhecidoSomeEmQualquerPosicao() {
        assertEquals(listOf("x", "--id=****", "a****b"), mask("x", "--id=token-1", "atoken-1b", secrets = listOf("token-1")))
    }
}
