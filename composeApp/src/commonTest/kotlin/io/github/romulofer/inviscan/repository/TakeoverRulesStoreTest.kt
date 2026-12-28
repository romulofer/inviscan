package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.service.takeover.InvalidTakeoverRulesException
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class TakeoverRulesStoreTest {
    private val fs = FakeFileSystem()
    private val store = TakeoverRulesStore(FakeEnv(), fs)
    private val path = "/support/takeover_fingerprints.json"
    private val own = """{"version": "minhas-1", "providers": [{"name": "X", "cname": ["\\.x\\.test$"], "dangling": true}]}"""

    @Test
    fun importaEVoltaAsDoApp() {
        assertSame(TakeoverRules.bundled, store.load())
        store.import(own)
        assertEquals("minhas-1", store.load().version)
        assertEquals(fs.sha256(path), store.load().sha256)
        store.reset()
        assertSame(TakeoverRules.bundled, store.load())
        store.reset()
    }

    @Test
    fun importacaoInvalidaMantemAsAtuais() {
        store.import(own)
        assertFailsWith<InvalidTakeoverRulesException> { store.import("{}") }
        assertEquals("minhas-1", store.load().version)
    }

    @Test
    fun arquivoEstragadoUsaAsDoApp() {
        fs.writeText(path, "{")
        assertSame(TakeoverRules.bundled, store.load())
    }
}
