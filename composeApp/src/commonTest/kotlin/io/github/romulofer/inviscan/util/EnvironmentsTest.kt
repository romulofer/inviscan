package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.service.probe.ProbeResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EnvironmentsTest {
    private fun host(name: String, scheme: String = "https", change: (ProbeResult) -> ProbeResult = { it }) = HostRecord(
        name, probes = listOf(change(ProbeResult(name, "$scheme://$name", 200, "$scheme://$name"))),
    )

    private fun compare(vararg hosts: HostRecord) = compareEnvironments(hosts.toList(), "example.com")

    private fun groups(vararg names: String) =
        compare(*names.map { host(it) }.toTypedArray()).associate { g -> g.name to g.members.map { it.label } }

    @Test
    fun parDevEProdMostraDiferencasERiscos() {
        val dev = host("api-dev.example.com") {
            it.copy(
                title = "NullPointerException at /", server = "nginx/1.18", tech = listOf("nginx/1.18", "PHP"), cookieNames = listOf("sid", "XDEBUG"),
                headerNames = listOf("content-type", "date", "x-debug-token"),
            )
        }
        val prod = host("api-prod.example.com") {
            it.copy(
                statusCode = 302, server = "nginx/1.25", tech = listOf("nginx/1.25", "PHP"), cookieNames = listOf("sid"),
                headerNames = listOf("content-type", "etag", "strict-transport-security"),
                redirectBlocked = true, redirectTo = "https://login.idp.com/start",
            )
        }
        val group = compare(prod, dev).single()

        assertEquals("api.example.com", group.name)
        assertEquals(
            listOf(
                EnvironmentDifference(EnvironmentField.Status, mapOf("dev" to listOf("200"), "prod" to listOf("302"))),
                EnvironmentDifference(EnvironmentField.Title, mapOf("dev" to listOf("NullPointerException at /"), "prod" to emptyList())),
                EnvironmentDifference(EnvironmentField.Server, mapOf("dev" to listOf("nginx/1.18"), "prod" to listOf("nginx/1.25"))),
                EnvironmentDifference(EnvironmentField.Tech, mapOf("dev" to listOf("nginx/1.18"), "prod" to listOf("nginx/1.25"))),
                EnvironmentDifference(EnvironmentField.Cookies, mapOf("dev" to listOf("XDEBUG"), "prod" to emptyList())),
                EnvironmentDifference(EnvironmentField.Headers, mapOf("dev" to listOf("x-debug-token"), "prod" to listOf("strict-transport-security"))),
            ),
            group.differences,
        )
        assertEquals(
            listOf(
                EnvironmentFlag("api-dev.example.com", EnvironmentRisk.DebugHeader, "x-debug-token"),
                EnvironmentFlag("api-dev.example.com", EnvironmentRisk.ErrorTitle, "NullPointerException at /"),
                EnvironmentFlag("api-dev.example.com", EnvironmentRisk.NoLogin, "https://api-dev.example.com (200)"),
            ),
            group.flags,
        )
    }

    @Test
    fun agrupaPeloNomeSemOAmbiente() {
        assertEquals(
            mapOf("api.example.com" to listOf("dev2", "stg", "api.example.com"), "pay.eu.example.com" to listOf("qa", "prd")),
            groups("api-dev2.example.com", "stg.api.example.com", "api.example.com", "pay-qa.eu.example.com", "prd.pay.eu.example.com"),
        )
        assertEquals(mapOf("example.com" to listOf("dev", "example.com")), groups("dev.example.com", "example.com"))
    }

    @Test
    fun ambienteRepetidoUsaONomeDoHost() {
        assertEquals(
            mapOf("api.example.com" to listOf("api-dev.example.com", "dev-api.example.com", "prod")),
            groups("dev-api.example.com", "api-dev.example.com", "api-prod.example.com"),
        )
    }

    @Test
    fun semDoisAmbientesNaoHaGrupo() {
        assertEquals(emptyMap(), groups("api-dev.example.com", "dev-api.example.com", "pay.example.com", "device.example.com", "app.outro.com"))
        // O ambiente no próprio domínio não conta, e hosts sem resposta não têm o que comparar.
        assertTrue(compareEnvironments(listOf(host("api.dev.com"), host("www.dev.com")), "dev.com").isEmpty())
        assertTrue(compare(host("api.example.com"), HostRecord("api-dev.example.com")).isEmpty())
    }

    @Test
    fun preProdENonProdNaoSaoProducao() {
        val group = compare(
            host("api-pre-prod.example.com"), host("api-non-prod.example.com"), host("api-prod.example.com"), host("api.example.com"),
        ).single()
        assertEquals(
            mapOf("non-prod" to false, "pre-prod" to false, "prod" to true, "api.example.com" to true),
            group.members.associate { it.label to it.isProduction },
        )
    }

    @Test
    fun oQueAProducaoTambemFazNaoERisco() {
        val same = { p: ProbeResult -> p.copy(title = "Fatal error", headerNames = listOf("x-debug-token")) }
        val group = compare(host("api-dev.example.com", change = same), host("api.example.com", change = same)).single()
        assertTrue(group.differences.isEmpty())
        assertTrue(group.flags.isEmpty())
    }

    @Test
    fun loginNosDoisAmbientesNaoERisco() {
        val prod = host("app.example.com") { it.copy(finalUrl = "https://app.example.com/login?next=/") }
        fun risks(dev: HostRecord) = compare(dev, prod).single().flags.map { it.risk }

        assertEquals(listOf(EnvironmentRisk.NoLogin), risks(host("app-dev.example.com")))
        assertTrue(risks(host("app-dev.example.com") { it.copy(title = "Sign in - App") }).isEmpty())
        assertTrue(risks(host("app-dev.example.com") { it.copy(finalUrl = "https://sso.example.com/") }).isEmpty())
        assertTrue(risks(host("app-dev.example.com") { it.copy(statusCode = 404) }).isEmpty())
    }

    @Test
    fun nomeDoHostNaoContaComoLogin() {
        assertTrue(compare(host("auth-dev.example.com"), host("auth.example.com")).single().flags.isEmpty())
        val blog = host("blog.example.com") { it.copy(finalUrl = "https://blog.example.com/authors") }
        assertTrue(compare(host("blog-dev.example.com"), blog).single().flags.isEmpty())
    }

    @Test
    fun identificadorDeRastreamentoNaoEDepuracao() {
        val dev = host("api-dev.example.com") { it.copy(headerNames = listOf("x-trace-id", "x-b3-trace-id")) }
        assertTrue(compare(dev, host("api.example.com")).single().flags.isEmpty())
    }

    @Test
    fun comparaPeloHttpsEOrdenaPorRisco() {
        val both = HostRecord(
            "b-dev.example.com",
            probes = listOf("http" to 301, "https" to 200).map { (scheme, code) -> ProbeResult("b-dev.example.com", "$scheme://b-dev.example.com", code, "") },
        )
        val risky = host("c-dev.example.com") { it.copy(headerNames = listOf("x-debug-token")) }
        val groups = compare(both, host("b.example.com"), risky, host("c.example.com"))
        assertEquals(listOf("c.example.com", "b.example.com"), groups.map { it.name })
        assertFalse(groups.last().differences.any { it.field == EnvironmentField.Status })
    }

    @Test
    fun muitosHostsEmTempoRazoavel() {
        val hosts = List(100_000) { host(if (it % 2 == 0) "svc${it / 2}-dev.example.com" else "svc${it / 2}.example.com") }
        val started = kotlin.time.TimeSource.Monotonic.markNow()
        assertEquals(50_000, compareEnvironments(hosts, "example.com").size)
        assertTrue(started.elapsedNow().inWholeSeconds < 10)
    }
}
