package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScanHistoryRepositoryTest {
    private val fs = FakeFileSystem()
    private val repo = ScanHistoryRepository(FakeEnv(), fs)

    private fun record(id: String) = ScanRecord(
        id = id,
        domain = "$id.example.com",
        startedAt = LocalDateTime(2025, 1, 2, 3, 4, 5),
        subdomainsFound = 3,
        preset = "quick",
    )

    @Test
    fun vazioInicialCriaArquivo() {
        assertTrue(repo.getAll().isEmpty())
        assertTrue(fs.isFile("/docs/scan_history.json"))
    }

    @Test
    fun appendMantemMaisNovoPrimeiro() = runTest {
        repo.append(record("1"))
        repo.append(record("2"))
        repo.append(record("3"))
        assertEquals(listOf("3", "2", "1"), repo.getAll().map { it.id })
        assertEquals(record("3"), repo.getAll().first())
    }

    @Test
    fun removeById() = runTest {
        repo.append(record("1"))
        repo.append(record("2"))
        repo.removeById("1")
        assertEquals(listOf("2"), repo.getAll().map { it.id })
        repo.removeById("inexistente")
        assertEquals(listOf("2"), repo.getAll().map { it.id })
    }

    @Test
    fun clearEsvazia() = runTest {
        repo.append(record("1"))
        repo.clear()
        assertTrue(repo.getAll().isEmpty())
    }

    @Test
    fun revisionIncrementaACadaMudanca() = runTest {
        val start = repo.revision.value
        repo.append(record("1"))
        assertEquals(start + 1, repo.revision.value)
        repo.removeById("1")
        assertEquals(start + 2, repo.revision.value)
        repo.clear()
        assertEquals(start + 3, repo.revision.value)
    }

    @Test
    fun leituraNaoIncrementaRevision() = runTest {
        repo.append(record("1"))
        val rev = repo.revision.value
        repo.getAll()
        assertEquals(rev, repo.revision.value)
    }
}
