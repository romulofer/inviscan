package io.github.romulofer.inviscan.platform

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.util.formatIp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * DNS do sistema. Só dá endereços, sem CNAME, e não distingue nome inexistente
 * de falha: nos dois casos lança [DnsException], nunca `resolves = false`.
 */
class JvmSystemDnsResolver : DnsResolver {
    override suspend fun resolve(host: String): DnsInfo = withContext(Dispatchers.IO) {
        val addresses = try {
            InetAddress.getAllByName(host)
        } catch (e: UnknownHostException) {
            throw DnsException("o DNS do sistema não resolveu $host", e)
        }
        val (v4, v6) = addresses.partition { it is Inet4Address }
        DnsInfo(resolves = true, a = v4.map { formatIp(it.address) }, aaaa = v6.map { formatIp(it.address) })
    }
}
