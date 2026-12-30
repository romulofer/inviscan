package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.util.NonHttpPorts
import io.github.romulofer.inviscan.util.httpxArgs
import io.github.romulofer.inviscan.util.hostOf
import io.github.romulofer.inviscan.util.naabuArgs
import io.github.romulofer.inviscan.util.nucleiArgs

/** O naabu só abre conexões TCP: não consegue se identificar com os cabeçalhos que o programa pede. */
object NaabuProfileStep : Step {
    override suspend fun run(ctx: ScanContext) {
        if (ScanStage.Naabu in ctx.stages && !ctx.isDone(ScanStage.Naabu) && ctx.profile?.hasHeaders == true) {
            ctx.skip(ScanStage.Naabu)
            ctx.log(ctx.strings.logNaabuSkippedProfile)
        }
    }
}

/** Portas abertas dos hosts do escopo. Varre os IPs que o DNS do scan informou, cada um uma vez. */
class NaabuStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Naabu

    override suspend fun run(ctx: ScanContext) {
        val s = ctx.strings
        val hostsByAddress = mutableMapOf<String, MutableSet<String>>()
        for (host in ctx.probeTargets.map(::hostOf).distinct()) {
            val dns = ctx.dns[host] ?: continue
            for (address in dns.a.ifEmpty { dns.aaaa }) hostsByAddress.getOrPut(address) { linkedSetOf() } += host
        }
        val addresses = hostsByAddress.keys.filter { ctx.allowsAddress(it) }
        if (addresses.size < hostsByAddress.size) ctx.log(s.logNaabuAddressesSkipped(hostsByAddress.size - addresses.size))
        if (addresses.isEmpty()) {
            ctx.log(s.logNaabuNone)
            return
        }
        ctx.log(s.logNaabuStarting(addresses.size))
        val output = runners.naabu(addresses, s, ctx.limitedExtras(::naabuArgs), ctx.log) ?: return
        ctx.toolOutput["naabu.jsonl"] = output.raw
        ctx.ports = output.items.filter { it.address in addresses }
            .flatMap { open -> hostsByAddress.getValue(open.address).map { it to open.port } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, ports) -> ports.distinct().sorted() }
        ctx.log(s.logNaabuDone(output.items.size, ctx.ports.size))
    }
}

/** Tecnologias das URLs ativas e, com o naabu, os sites em outras portas. */
class HttpxStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Httpx

    override suspend fun run(ctx: ScanContext) {
        val s = ctx.strings
        val known = ctx.active.toSet()
        // As portas 80 e 443 já passaram pela verificação de ativos.
        val others = ctx.ports.flatMap { (host, ports) -> (ports - NonHttpPorts - setOf(80, 443)).map { "$host:$it" } }
        val targets = known.toList() + others
        if (targets.isEmpty()) {
            ctx.log(s.logHttpxNone)
            return
        }
        ctx.log(s.logHttpxStarting(targets.size))
        val output = runners.httpx(targets, s, ctx.limitedExtras(::httpxArgs), ctx.log) ?: return
        ctx.toolOutput["httpx.jsonl"] = output.raw
        val hosts = targets.mapTo(hashSetOf(), ::hostOf)
        val results = output.items.filter { it.host in hosts }
        // O prober nativo coleta mais que o httpx. O httprobe não coleta nada.
        val probed = ctx.probes.mapTo(hashSetOf()) { it.url }
        val (repeated, unseen) = results.partition { it.url in probed }
        for (probe in repeated) ctx.addTech(probe.host, probe.tech)
        ctx.probes += unseen
        val new = results.map { it.url }.filter { it !in known }
        ctx.active += new
        ctx.log(s.logHttpxDone(results.size, new.size))
    }
}

/** Procura exposições, erros de configuração e tecnologias nas URLs ativas. */
class NucleiStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Nuclei

    override suspend fun run(ctx: ScanContext) {
        val s = ctx.strings
        val urls = ctx.active.distinct()
        if (urls.isEmpty()) {
            ctx.log(s.logNucleiNone)
            return
        }
        ctx.log(s.logNucleiStarting(urls.size))
        val output = runners.nuclei(urls, s, ctx.limitedExtras(::nucleiArgs), ctx.log) ?: return
        ctx.toolOutput["nuclei.jsonl"] = output.raw
        val hosts = urls.mapTo(hashSetOf(), ::hostOf)
        val results = output.items.filter { it.host in hosts }
        for (result in results) {
            ctx.addTech(result.host, result.tech)
            result.finding?.let { ctx.addFinding(result.host, it) }
        }
        ctx.log(s.logNucleiDone(results.count { it.finding != null }))
    }
}
