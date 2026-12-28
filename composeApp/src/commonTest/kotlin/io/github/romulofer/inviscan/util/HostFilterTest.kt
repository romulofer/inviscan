package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.service.probe.ProbeResult
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class HostFilterTest {
    private fun probe(host: String, code: Int, title: String? = null, server: String? = null, poweredBy: String? = null) =
        ProbeResult(host, "https://$host", code, "https://$host/", title, server, poweredBy)

    private val index = HostIndex(
        listOf(
            HostRecord(
                "www.example.com", listOf("crtsh"), activeUrls = listOf("https://www.example.com"),
                probes = listOf(probe("www.example.com", 200, "Loja Virtual", "nginx/1.18.0")),
                firstSeen = LocalDateTime(2026, 1, 1, 0, 0),
            ),
            HostRecord(
                "admin.example.com", listOf("subfinder", "crtsh"), activeUrls = listOf("http://admin.example.com"),
                probes = listOf(
                    probe("admin.example.com", 302, server = "nginx"),
                    probe("admin.example.com", 403, "PAINEL", "Apache/2.4 (Ubuntu)", "PHP/8.1"),
                ),
                findings = listOf(Finding("exposure", Severity.High, "/.git/HEAD", "exposure")),
                tags = listOf("juicy"),
                firstSeen = LocalDateTime(2026, 2, 1, 0, 0),
            ),
            HostRecord("quiet.example.com", listOf("subfinder")),
            HostRecord("x.other.com", inScope = false, firstSeen = LocalDateTime(2026, 2, 1, 0, 0)),
        ),
    )

    private fun hosts(filter: HostFilter = HostFilter(), sort: HostSort = HostSort.Host, favorites: Set<String> = emptySet()) =
        index.query(filter, sort, favorites).map { it.host.substringBefore('.') }

    @Test
    fun semFiltroDevolveTudoEmOrdemAlfabetica() {
        assertEquals(listOf("admin", "quiet", "www", "x"), hosts())
        assertTrue(HostFilter(text = "  ").isEmpty)
        assertFalse(HostFilter(inScope = false).isEmpty)
    }

    @Test
    fun textoProcuraNoHostENoTituloSemDiferenciarCaixa() {
        assertEquals(listOf("admin"), hosts(HostFilter("painel")))
        assertEquals(listOf("www"), hosts(HostFilter("  LOJA www ")))
        assertEquals(emptyList(), hosts(HostFilter("loja admin")))
        // O fim do host e o começo do título não formam uma palavra.
        assertEquals(emptyList(), hosts(HostFilter("comloja")))
    }

    @Test
    fun cadaCriterioFiltraSozinho() {
        assertEquals(listOf("admin"), hosts(HostFilter(statuses = setOf(StatusClass.Redirect))))
        assertEquals(listOf("admin", "www"), hosts(HostFilter(techs = setOf("nginx"))))
        assertEquals(listOf("admin"), hosts(HostFilter(tags = setOf("juicy"))))
        assertEquals(listOf("admin", "quiet"), hosts(HostFilter(sources = setOf("subfinder"))))
        assertEquals(listOf("admin"), hosts(HostFilter(severities = setOf(Severity.High))))
        assertEquals(emptyList(), hosts(HostFilter(severities = setOf(Severity.Low))))
        assertEquals(listOf("x"), hosts(HostFilter(inScope = false)))
        assertEquals(listOf("admin", "www"), hosts(HostFilter(activeOnly = true)))
        assertEquals(listOf("quiet"), hosts(HostFilter(favoritesOnly = true), favorites = setOf("quiet.example.com", "sumiu.example.com")))
    }

    @Test
    fun valoresDoMesmoCriterioSaoOuECriteriosDiferentesSaoE() {
        val anyStatus = HostFilter(statuses = setOf(StatusClass.Success, StatusClass.ClientError))
        assertEquals(listOf("admin", "www"), hosts(anyStatus))
        assertEquals(listOf("admin"), hosts(anyStatus.copy(sources = setOf("subfinder"))))
        assertEquals(emptyList(), hosts(anyStatus.copy(sources = setOf("subfinder"), text = "loja")))
    }

    @Test
    fun ordenaPorStatusEPorDescobertaComEmpatesAlfabeticos() {
        assertEquals(listOf("www", "admin", "quiet", "x"), hosts(sort = HostSort.Status))
        // Quem não tem data fica no fim.
        assertEquals(listOf("admin", "x", "www", "quiet"), hosts(sort = HostSort.FirstSeen))
    }

    @Test
    fun facetasContamHostsENaoRespostas() {
        val f = index.facets
        assertEquals(mapOf(StatusClass.Success to 1, StatusClass.Redirect to 1, StatusClass.ClientError to 1), f.statuses)
        assertEquals(StatusClass.Success, f.statuses.keys.first())
        assertEquals(listOf("nginx" to 2, "apache" to 1, "php" to 1), f.techs.toList())
        assertEquals(mapOf("crtsh" to 2, "subfinder" to 2), f.sources)
        assertEquals(mapOf(true to 3, false to 1), f.inScope)
        assertEquals(mapOf(Severity.High to 1), f.severities)
    }

    @Test
    fun codigosForaDasClassesConhecidasNaoTemClasse() {
        assertEquals(StatusClass.ServerError, StatusClass.of(599))
        listOf(0, 101, 999, -1).forEach { assertNull(StatusClass.of(it), "$it") }
    }

    @Test
    fun hostRepetidoApareceUmaVezEABuscaPorNomeFunciona() {
        val repeated = HostIndex(listOf(HostRecord("b.com"), HostRecord("a.com"), HostRecord("b.com")))
        assertEquals(listOf("a.com", "b.com"), repeated.query(HostFilter()).map { it.host })
        assertEquals("b.com", repeated["b.com"]?.host)
        assertNull(repeated["c.com"])
        assertEquals(emptyList(), HostIndex(emptyList()).query(HostFilter("x")))
    }

    @Test
    fun filtraCemMilHostsDentroDoTempo() {
        val codes = listOf(200, 301, 404, 500)
        val big = HostIndex(
            List(100_000) { i ->
                val host = "srv-${i * 7919 % 100_000}.region${i % 50}.example.com"
                HostRecord(
                    host, listOf(if (i % 2 == 0) "crtsh" else "subfinder"),
                    probes = listOf(probe(host, codes[i % 4], "Página $i", "nginx/1.$i")),
                    firstSeen = LocalDateTime(2026, 1, 1 + i % 28, 0, 0),
                )
            },
        )
        val filter = HostFilter("region7 página", statuses = setOf(StatusClass.ServerError), sources = setOf("subfinder"))
        big.query(filter)
        for (sort in HostSort.entries) {
            var found = 0
            val took = measureTime { found = big.query(filter, sort).size }
            // region7 exige i % 50 = 7 e status 5xx exige i % 4 = 3.
            assertEquals(1_000, found)
            assertTrue(took.inWholeMilliseconds < 500, "$sort: $took")
            println("100k $sort filtrado: $took; sem filtro: ${measureTime { big.query(HostFilter(), sort) }}")
        }
    }
}
