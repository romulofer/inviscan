package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.TlsCertificate
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.related.RelatedAssetFinder
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.certificate
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RelatedAssetsTest {
    private fun host(name: String, ids: List<String> = emptyList(), icon: Int? = null, cert: TlsCertificate? = null) = HostRecord(
        name, faviconHash = icon, probes = listOf(ProbeResult(name, "https://$name", 200, "https://$name", analyticsIds = ids, certificate = cert)),
    )

    private fun cert(vararg names: String, subject: String = "CN=${names[0]}", sha256: String = "ab12") =
        certificate("x", sha256).copy(subject = subject, names = names.toList())

    private fun domains(vararg hosts: HostRecord, others: List<HostRecord> = emptyList()) =
        findRelatedAssets(hosts.toList(), "example.com", others).map { it.domain }

    @Test
    fun ligaDominiosPorCertificadoContaEFavicon() {
        val shared = cert("*.example.com", "example.com", "*.exemplo.com.br", "exemplo.com.br", "192.0.2.1", "localhost")
        val found = findRelatedAssets(
            listOf(host("a.example.com", listOf("UA-7654321"), 42, shared), host("b.example.com", listOf("UA-7654321"))), "example.com",
            listOf(host("www.loja.net", listOf("UA-7654321", "GTM-ABCDE1")), host("blog.org", icon = 42), host("nada.org", listOf("UA-1111112"), 7)),
        )
        assertEquals(
            listOf(
                RelatedAsset("exemplo.com.br", listOf(RelatedLink(RelationKind.Certificate, "ab12", listOf("exemplo.com.br"), listOf("a.example.com")))),
                RelatedAsset("loja.net", listOf(RelatedLink(RelationKind.Analytics, "UA-7654321", listOf("www.loja.net"), listOf("a.example.com", "b.example.com")))),
                RelatedAsset("blog.org", listOf(RelatedLink(RelationKind.Favicon, "42", listOf("blog.org"), listOf("a.example.com")))),
            ),
            found,
        )
    }

    @Test
    fun semNadaEmComumNaoHaLigacao() {
        assertTrue(domains(host("a.example.com", listOf("UA-1"), 1, cert("a.example.com")), others = listOf(host("b.org", listOf("UA-2"), 2, cert("b.org", sha256 = "cd")))).isEmpty())
        assertTrue(domains(host("a.example.com"), others = listOf(host("b.org"))).isEmpty())
    }

    @Test
    fun certificadoQueNaoValeParaOHostNaoConta() {
        val hosting = cert("*.hospedagem.net", "hospedagem.net")
        assertTrue(domains(host("a.example.com", cert = hosting), others = listOf(host("b.org", cert = hosting))).isEmpty())
        // Um curinga não vale para dois níveis.
        assertTrue(domains(host("x.y.example.com", cert = cert("*.example.com", "outro.org"))).isEmpty())
    }

    @Test
    fun certificadoDeRedeDeDistribuicaoNaoConta() {
        val cdn = cert("example.com", "outro.org", subject = "CN=sni.cloudflaressl.com,O=Cloudflare\\, Inc.")
        assertTrue(domains(host("example.com", cert = cdn), others = listOf(host("outro.org", cert = cdn))).isEmpty())
        assertEquals(listOf("outro.org"), domains(host("example.com", cert = cert("example.com", "outro.org"))))
    }

    @Test
    fun outroSubdominioDoMesmoDonoNaoERelacionado() {
        val same = listOf(host("api.example.com", listOf("UA-1"), 1))
        assertTrue(findRelatedAssets(listOf(host("a.dev.example.com", listOf("UA-1"), 1)), "dev.example.com", same).isEmpty())
    }

    @Test
    fun dominioRegistravel() {
        assertEquals("example.com", registrableDomain("a.b.example.com"))
        assertEquals("example.com.br", registrableDomain("a.example.com.br"))
        assertEquals("example.co.uk", registrableDomain("example.co.uk"))
        assertEquals("example.br", registrableDomain("a.example.br"))
        assertEquals("localhost", registrableDomain("localhost"))
    }

    @Test
    fun comparaComOUltimoScanDeCadaOutroDominio() = runTest {
        val fs = FakeFileSystem()
        val history = ScanHistoryRepository(FakeEnv(), fs)
        suspend fun scan(id: String, domain: String, day: Int, vararg hosts: HostRecord): ScanRecord {
            fs.mkdirs("/$id")
            HostStore(fs).save("/$id", hosts.toList())
            return ScanRecord(id, domain, LocalDateTime(2026, 1, day, 0, 0), outputDir = "/$id").also { history.append(it) }
        }
        scan("1", "antigo.org", 1, host("antigo.org", listOf("UA-7")))
        scan("2", "antigo.org", 2, host("antigo.org"))
        scan("3", "loja.net", 1, host("www.loja.net", listOf("UA-7")))
        history.append(ScanRecord("4", "apagado.org", LocalDateTime(2026, 1, 1, 0, 0), outputDir = "/sumiu"))
        val mine = host("a.example.com", listOf("UA-7"))
        val record = scan("5", "example.com", 3, mine)
        assertEquals(listOf("loja.net"), RelatedAssetFinder(fs, history).find(record, listOf(mine)).map { it.domain })
    }
}
