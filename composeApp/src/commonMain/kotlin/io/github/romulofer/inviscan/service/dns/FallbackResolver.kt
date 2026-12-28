package io.github.romulofer.inviscan.service.dns

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.platform.DnsException
import io.github.romulofer.inviscan.platform.DnsResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Usa [fallback] quando [primary] falha. Depois de [maxFailures] falhas
 * seguidas para de tentar o principal, para um servidor bloqueado não custar um
 * timeout por host. Crie uma instância por etapa.
 */
class FallbackResolver(
    private val primary: DnsResolver,
    private val fallback: DnsResolver,
    private val maxFailures: Int = 5,
) : DnsResolver {
    private val mutex = Mutex()
    private var failures = 0

    override suspend fun resolve(host: String): DnsInfo = query { it.resolve(host) }

    override suspend fun txt(name: String): List<String> = query { it.txt(name) }

    private suspend fun <T> query(ask: suspend (DnsResolver) -> T): T {
        if (mutex.withLock { failures } >= maxFailures) return ask(fallback)
        return try {
            ask(primary).also { mutex.withLock { if (failures < maxFailures) failures = 0 } }
        } catch (e: DnsException) {
            if (!e.onlyThisHost) mutex.withLock { failures++ }
            ask(fallback)
        }
    }
}

/**
 * Resolve [hosts] com no máximo [concurrency] consultas simultâneas. Hosts que
 * não deu para resolver nem negar ficam fora do mapa.
 */
suspend fun DnsResolver.resolveAll(
    hosts: Collection<String>,
    concurrency: Int = 20,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
): Map<String, DnsInfo> = queryAll(hosts, concurrency, onProgress, ::resolve)

/** Registros TXT de cada um de [names], com as mesmas regras de [resolveAll]. */
suspend fun DnsResolver.txtAll(names: Collection<String>, concurrency: Int = 20): Map<String, List<String>> =
    queryAll(names, concurrency, { _, _ -> }, ::txt)

private suspend fun <T : Any> queryAll(
    names: Collection<String>,
    concurrency: Int,
    onProgress: (done: Int, total: Int) -> Unit,
    query: suspend (String) -> T,
): Map<String, T> {
    require(concurrency > 0)
    val targets = names.distinct()
    val results = arrayOfNulls<Any>(targets.size)
    val mutex = Mutex()
    var next = 0
    var done = 0
    coroutineScope {
        repeat(minOf(concurrency, targets.size)) {
            launch {
                while (true) {
                    val i = mutex.withLock { if (next < targets.size) next++ else -1 }
                    if (i < 0) return@launch
                    try {
                        results[i] = query(targets[i])
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: DnsException) {
                        // Sem resposta confiável: melhor não afirmar nada sobre o host.
                    }
                    mutex.withLock { onProgress(++done, targets.size) }
                }
            }
        }
    }
    @Suppress("UNCHECKED_CAST")
    return buildMap { targets.forEachIndexed { i, name -> results[i]?.let { put(name, it as T) } } }
}
