package io.github.romulofer.inviscan.service.scan

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.FakeProcessRunner
import io.github.romulofer.inviscan.util.Binaries
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SubprocessStagesTest {
    private val fs = FakeFileSystem()
    private val prefs = InMemoryKeyValueStore()
    private val stages = SubprocessStages(FakeEnv(), fs, FakeProcessRunner(), prefs, Binaries(FakeEnv(), fs))

    private suspend fun targetsFor(vararg urls: String): List<String> {
        stages.gowitness(urls.toList(), "/scan", StringsPt)
        return fs.readText("/scan/gowitness_targets.txt").lines()
    }

    @Test
    fun cadaUrlEFotografadaSoNaPortaDela() = runTest {
        assertEquals(
            listOf("http://a.test:80", "https://a.test:443", "https://a.test:8443", "http://[::1]:80/x", "https://[::1]:8443", "https://a.test:443/?q=b:1"),
            targetsFor("http://a.test", "https://a.test", "https://a.test:8443", "http://[::1]/x", "https://[::1]:8443", "https://a.test/?q=b:1"),
        )
    }

    @Test
    fun asPortasEscolhidasPeloUsuarioContinuamValendo() = runTest {
        for (option in listOf("-p 8080", "--port 8080", "--port=8080", "--ports-small")) {
            prefs.putString(CommandKeys.GOWITNESS, "$DEFAULT_GOWITNESS_COMMAND $option")
            assertEquals(listOf("http://a.test"), targetsFor("http://a.test"), option)
        }
    }
}
