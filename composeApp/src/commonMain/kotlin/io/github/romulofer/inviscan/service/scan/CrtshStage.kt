package io.github.romulofer.inviscan.service.scan

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.platform.KeyValueStore
import io.github.romulofer.inviscan.service.audit.CommandRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

const val DEFAULT_CRTSH_COMMAND = "https://crt.sh/?q=%25.DOMAIN&exclude=expired"

/** Consulta o crt.sh (Certificate Transparency). Só fonte pública: nenhum tráfego ao alvo. */
class CrtshStage(private val http: HttpTransport, private val prefs: KeyValueStore) {
    suspend fun run(
        domain: String,
        accumulator: MutableSet<String>,
        strings: Strings,
        onLog: LogSink = {},
    ): Int {
        // Endpoint JSON é mais estável que raspar o HTML da tabela.
        var url = (prefs.getString(CommandKeys.CRTSH) ?: DEFAULT_CRTSH_COMMAND).replace("DOMAIN", domain)
        // Garante saída JSON, mesmo que o usuário não inclua o parâmetro.
        if ("output=json" !in url) url += (if ('?' in url) "&" else "?") + "output=json"
        onLog(strings.logCrtshQuerying(url))
        CommandRecorder.record(listOf("GET", url))

        val initial = accumulator.size
        try {
            val res = http.get(
                url = url,
                userAgent = "Mozilla/5.0 (Compose; Inviscan)",
                timeoutMs = 60_000,
                maxBodyBytes = MAX_BODY_BYTES,
            )
            if (res.statusCode != 200) {
                onLog(strings.logCrtshStatus(res.statusCode))
                return 0
            }

            val decoded = Json.parseToJsonElement(res.body.decodeToString())
            if (decoded !is JsonArray) {
                onLog(strings.logCrtshBadJson)
                return 0
            }

            val suffix = ".$domain"
            for (entry in decoded) {
                val nameValue = ((entry as? JsonObject)?.get("name_value") as? JsonPrimitive)
                    ?.takeIf { it.isString }?.content ?: continue

                // Um único registro pode listar vários nomes separados por newline.
                for (raw in nameValue.split('\n')) {
                    var name = raw.trim().lowercase()
                    if (name.startsWith("*.")) name = name.substring(2)
                    if (name.isEmpty() || ' ' in name || '*' in name) continue
                    // Casa apenas o domínio alvo ou seus subdomínios, não sufixos maliciosos
                    // como "example.com.attacker.net".
                    if (name == domain || name.endsWith(suffix)) accumulator += name
                }
            }
        } catch (e: TimeoutCancellationException) {
            onLog(strings.logCrtshTimeout)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLog(strings.logCrtshError(e))
        }

        val added = accumulator.size - initial
        onLog(strings.logCrtshAdded(added))
        return added
    }

    private companion object {
        const val MAX_BODY_BYTES = 64 * 1024 * 1024
    }
}
