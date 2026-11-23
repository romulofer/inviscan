package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.util.ArchiveType
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.ToolAsset
import io.github.romulofer.inviscan.util.toolManifest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class StubPlatform(val hash: String) : ToolPlatform {
    override fun sha256Hex(bytes: ByteArray) = hash
    override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?) = "bin".encodeToByteArray()
    override suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (Long, Long) -> Unit) = ByteArray(0)
}

class ToolInstallerTest {
    private val env = FakeEnv()
    private val fs = FakeFileSystem()

    private fun installer(hash: String) = ToolInstaller(env, fs, StubPlatform(hash), Binaries(env, fs))

    @Test
    fun checksumInvalidoLancaENaoGrava() {
        val asset = ToolAsset("f", ArchiveType.Raw, sha256 = "esperado")
        assertFailsWith<ChecksumMismatchException> { installer("outro").installFromBytes("subfinder", asset, ByteArray(1)) }
        assertTrue(fs.files.isEmpty())
    }

    @Test
    fun checksumValidoExtraiGravaEMarcaExecutavel() {
        val asset = ToolAsset("f.zip", ArchiveType.Zip, sha256 = "ok", pathInArchive = "subfinder")
        val inst = installer("ok")
        val path = inst.installFromBytes("subfinder", asset, ByteArray(1))
        assertEquals("/support/binaries/${env.abi}/subfinder", path)
        assertContentEquals("bin".encodeToByteArray(), fs.readBytes(path))
        assertTrue(path in fs.executables)
        assertEquals(path, inst.resolve("subfinder"))
    }

    @Test
    fun missingListaTodasAteInstalar() {
        val inst = installer("ok")
        assertEquals(toolManifest.keys, inst.missing().toSet())
        inst.installFromBytes("ffuf", ToolAsset("f", ArchiveType.Raw, "ok"), ByteArray(1))
        assertTrue("ffuf" !in inst.missing())
    }

    @Test
    fun manifestoTemSha256ValidoEAssetsParaLinuxX64() {
        for ((tool, spec) in toolManifest) {
            assertNotNull(spec.assets[io.github.romulofer.inviscan.util.Abi.LinuxX64], tool)
            for (a in spec.assets.values) assertTrue(Regex("^[0-9a-f]{64}$").matches(a.sha256), "$tool ${a.fileName}")
        }
        val sf = toolManifest.getValue("subfinder")
        assertTrue(sf.downloadUrl(sf.assets.getValue(io.github.romulofer.inviscan.util.Abi.LinuxX64)).startsWith("https://github.com/projectdiscovery/subfinder/releases/download/"))
    }
}
