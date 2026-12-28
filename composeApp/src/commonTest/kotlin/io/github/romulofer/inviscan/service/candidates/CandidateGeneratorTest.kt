package io.github.romulofer.inviscan.service.candidates

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue

class CandidateGeneratorTest {
    private val known = listOf(
        "example.com", "www.example.com", "api.example.com", "api-dev.example.com", "web-dev.example.com", "web-stg.example.com",
        "pay.example.com", "db01.us-east.example.com", "outro.org",
    )

    private fun generate(hosts: Collection<String>, limit: Int = CandidateGenerator.DEFAULT_LIMIT, accepts: (String) -> Boolean = { true }) =
        CandidateGenerator("example.com", limit).generate(hosts, accepts)

    @Test
    fun listaConhecidaParaUmConjuntoFixo() {
        val list = generate(known)
        assertEquals(
            // `stg` já aparece no domínio; os demais ambientes vêm do vocabulário.
            listOf("api-stg", "web-beta", "web-canary", "web-demo").map { Candidate("$it.example.com", "<name>-<env>") },
            list.take(4),
        )
        val hosts = list.map { it.host }
        // Ambiente trocado, palavra levada a outro padrão, número vizinho com zeros e região trocada.
        for (expected in listOf("api-stg", "web-prod", "pay-dev", "web", "db02.us-east", "db00.us-east", "db01.us-west", "db01.eu-east")) {
            assertTrue("$expected.example.com" in hosts, expected)
        }
        // Só um trecho muda por vez, e direção não ocupa o lugar de país.
        for (unexpected in listOf("pay-stg", "db02.us-west", "db01.west-east", "db1.us-east")) {
            assertFalse("$unexpected.example.com" in hosts, unexpected)
        }
        assertTrue(hosts.none { it in known } && hosts.size == hosts.distinct().size)
        // `pay-dev` difere em um trecho de dois hosts; `api-qa`, de um só, mas o vocabulário de ambientes rende mais.
        assertTrue(hosts.indexOf("web-qa.example.com") < hosts.indexOf("pay-dev.example.com"))
    }

    @Test
    fun aOrdemDaEntradaNaoMudaOResultado() {
        val expected = generate(known)
        assertEquals(expected, generate(known.reversed()))
        assertEquals(expected, generate(known.map { "*." + it.uppercase() } + known))
    }

    @Test
    fun ambienteJaUsadoPorMaisHostsVemPrimeiro() {
        val hosts = listOf("a-dev", "b-dev", "c-dev", "d-dev", "a-stg", "b-stg", "c-stg", "x-prod", "d").map { "$it.example.com" }
        assertEquals(listOf("x-dev.example.com", "d-stg.example.com"), generate(hosts).take(2).map { it.host })
    }

    @Test
    fun respeitaOLimiteEOFiltro() {
        assertEquals(generate(known).take(7), generate(known, limit = 7))
        val filtered = generate(known, limit = 7) { "web" in it }
        assertEquals(7, filtered.size)
        assertTrue(filtered.all { "web" in it.host })
    }

    @Test
    fun semPadraoNaoInventaNada() {
        assertEquals(emptyList(), generate(emptyList()))
        assertEquals(emptyList(), generate(listOf("example.com", "www.example.com")))
        assertEquals(emptyList(), generate(listOf("www.example.com", "mail.example.com")))
        // Identificadores aleatórios têm trechos demais.
        assertEquals(emptyList(), generate(listOf("a1b2c3d4e5f6.example.com", "f6e5d4c3b2a1.example.com")))
    }

    @Test
    fun geraNomesValidos() {
        val long = "a".repeat(62)
        val hosts = generate(listOf("$long-dev.example.com", "x-dev.example.com", "$long.example.com", "_x-dev.example.com"))
        assertTrue(hosts.isNotEmpty() && hosts.all { c -> c.host.split('.').all { it.length in 1..63 } })
    }

    @Test
    fun aguentaCemMilHosts() {
        val roles = List(5_000) { "svc" + ('a' + it % 26) + ('a' + it / 26 % 26) + ('a' + it / 676) }
        val envs = listOf("dev", "stg", "qa", "prod")
        val hosts = List(100_000) { "${roles[it % 5_000]}-${envs[it / 5_000 % 4]}-${it / 20_000}.example.com" }
        val (list, time) = measureTimedValue { generate(hosts) }
        println("candidatos: $time para 100 mil hosts")
        assertEquals(CandidateGenerator.DEFAULT_LIMIT, list.size)
        assertTrue(time.inWholeSeconds < 15, "$time")
    }
}
