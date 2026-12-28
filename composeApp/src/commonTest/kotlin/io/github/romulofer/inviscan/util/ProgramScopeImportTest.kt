package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.util.ScopeRowNote.PartOfHost
import io.github.romulofer.inviscan.util.ScopeRowNote.Unsupported
import io.github.romulofer.inviscan.util.ScopeSide.Exclude
import io.github.romulofer.inviscan.util.ScopeSide.Include
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProgramScopeImportTest {
    /** Mesmas colunas do CSV baixado da página de escopo de um programa do HackerOne. */
    private val hackerOneCsv = """
        identifier,asset_type,instruction,eligible_for_bounty,eligible_for_submission,availability_requirement,confidentiality_requirement,integrity_requirement,max_severity,system_tags,created_at,updated_at
        example.com,URL,"Aplicação principal, com ""aspas""
        e segunda linha: other.example.net",true,true,,,,critical,,2017-06-14 18:14:32 UTC,2024-05-15 11:52:14 UTC
        https://*.Example.org/,WILDCARD,,true,true,,,,critical,"ruby, nginx",,
        support.example.com,URL,,false,false,,,,critical,,,
        203.0.113.0/27,CIDR,,true,true,,,,critical,,,
        https://github.com/example/app,SOURCE_CODE,,true,true,,,,critical,,,
        com.example.app,GOOGLE_PLAY_APP_ID,,true,true,,,,critical,,,
    """.trimIndent()

    /** Recorte do JSON da página de um programa do Bugcrowd. */
    private val bugcrowdJson = """
        {"id":"1","engagementId":"2","data":{"brief":{"name":"Programa"},"scope":[
          {"id":"3","name":"In Scope","inScope":true,"targets":[
            {"id":"4","uri":"http://api.example.com/","name":"API","category":"api","ipAddress":"","tags":[{"id":"5","name":"API Testing","targetId":"4"}]},
            {"id":"6","uri":"","name":"*.example.org","category":"website"},
            {"id":"7","uri":null,"name":"App iOS","category":"ios"},
            {"id":"8","uri":"https://apps.example.net/loja/item?x=1","name":"Loja","category":"website"}]},
          {"id":"9","name":"Out of Scope targets","inScope":false,"targets":[
            {"id":"10","uri":"https://www.example.com/blog","name":"Blog","category":"website"}]}]}}
    """.trimIndent()

    private fun rules(rows: List<ScopeImportRow>) = rows.map { Triple(it.pattern, it.side, it.note) }

    @Test
    fun csvDoHackerOne() {
        assertEquals(
            listOf(
                Triple("example.com", Include, null),
                Triple("*.example.org", Include, null),
                Triple("support.example.com", Exclude, null),
                Triple("203.0.113.0/27", Include, null),
                Triple(null, Include, Unsupported),
                Triple(null, Include, Unsupported),
            ),
            rules(parseProgramScope(hackerOneCsv)),
        )
    }

    @Test
    fun jsonDaApiDoHackerOne() {
        fun scope(id: String, eligible: Boolean) =
            """{"id":"1","type":"structured-scope","attributes":{"asset_type":"URL","asset_identifier":"$id","eligible_for_submission":$eligible}}"""
        val rows = parseProgramScope("""{"data":[${scope("https://api.example.com", true)},${scope("old.example.com", false)}],"links":{"self":"http://x.test/a"}}""")
        assertEquals(listOf(Triple("api.example.com", Include, null), Triple("old.example.com", Exclude, null)), rules(rows))
    }

    @Test
    fun jsonDoBugcrowd() {
        assertEquals(
            listOf(
                Triple("api.example.com", Include, null),
                Triple("*.example.org", Include, null),
                Triple(null, Include, Unsupported),
                Triple("apps.example.net", Include, PartOfHost),
                Triple("www.example.com", Exclude, PartOfHost),
            ),
            rules(parseProgramScope(bugcrowdJson)),
        )
    }

    @Test
    fun parteDeUmHostSoEntraNoEscopoSeOUsuarioMarcar() {
        val (inside, outside) = parseProgramScope(bugcrowdJson).filter { it.note == PartOfHost }
        assertFalse(inside.accepted)
        assertTrue(outside.accepted)
    }

    @Test
    fun jsonComListasInScopeEOutOfScope() {
        val rows = parseProgramScope("""{"targets":{"in_scope":[{"target":"a.example.com"}],"out_of_scope":[{"target":"b.example.com"}]}}""")
        assertEquals(listOf(Include, Exclude), rows.map { it.side })
    }

    @Test
    fun listaSimplesComComentariosEPalavrasSoltas() {
        val rows = parseProgramScope("# escopo\nexample.com\n\nWickr\nhttps://example.com:443/\nexample.com:8443")
        assertEquals(listOf(Triple("example.com", Include, null), Triple(null, Include, Unsupported)), rules(rows))
    }

    @Test
    fun variosHostsNumaEntradaViramVariasRegras() {
        val rows = parseProgramScope("""[{"target":"example.com/blog, *.example.com/*,b.example.org"},{"target":"https://example.net/a,b"}]""")
        assertEquals(
            listOf(
                Triple("example.com", Include, PartOfHost), Triple("*.example.com", Include, null),
                Triple("b.example.org", Include, null), Triple("example.net", Include, PartOfHost),
            ),
            rules(rows),
        )
    }

    @Test
    fun entradaDoHostInteiroVenceADeUmaParteDele() {
        val rows = parseProgramScope("https://example.com/app\nexample.com")
        assertEquals(listOf(Triple("example.com", Include, null)), rules(rows))
    }

    @Test
    fun textoVazioOuJsonInvalidoNaoTemEntradas() {
        for (text in listOf("", "  \n", "{", "[1", "{}", "[]", "identifier,asset_type")) assertEquals(emptyList(), parseProgramScope(text), text)
    }

    @Test
    fun acrescentaAoCampoSemRepetir() {
        assertEquals("a.com\nb.com\nc.com", appendScope("a.com\nb.com\n", listOf("a.com", "c.com")))
        assertEquals("a.com", appendScope("", listOf("a.com")))
        assertEquals("a.com", appendScope("a.com", emptyList()))
    }
}
