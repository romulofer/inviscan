package io.github.romulofer.inviscan.support

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.TlsCertificate
import io.github.romulofer.inviscan.platform.DnsException
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.HttpResponse
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.platform.Os
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.ProcessRunner
import io.github.romulofer.inviscan.util.Abi
import kotlinx.datetime.LocalDateTime
import java.security.MessageDigest

class FakeEnv(
    override val os: Os = Os.Linux,
    override val abi: Abi = Abi.LinuxX64,
    override val documentsDir: String = "/docs",
    override val supportDir: String = "/support",
    override val tempDir: String = "/tmp",
    override val executableDir: String? = null,
    override val workingDir: String = "/cwd",
    override val androidNativeLibDir: String? = null,
) : PlatformEnv

/** Sistema de arquivos em memória. Diretórios são implícitos pelos caminhos dos arquivos e por [mkdirs]. */
class FakeFileSystem : FileSystem {
    val files = mutableMapOf<String, ByteArray>()
    private val dirs = mutableSetOf<String>()
    val executables = mutableSetOf<String>()
    val privates = mutableSetOf<String>()

    private fun norm(p: String) = p.trimEnd('/')

    override fun exists(path: String) = norm(path) in files || isDirectory(path)
    override fun isFile(path: String) = norm(path) in files
    override fun isDirectory(path: String): Boolean {
        val p = norm(path)
        return p in dirs || files.keys.any { it.startsWith("$p/") }
    }

    override fun readText(path: String) = (files[norm(path)] ?: error("não existe: $path")).decodeToString()
    override fun writeText(path: String, text: String) = writeBytes(path, text.encodeToByteArray())
    override fun writeTextAtomic(path: String, text: String) = writeText(path, text)
    override fun writePrivate(path: String, bytes: ByteArray) { writeBytes(path, bytes); privates += norm(path) }
    override fun readBytes(path: String) = files[norm(path)] ?: error("não existe: $path")
    override fun writeBytes(path: String, bytes: ByteArray) { files[norm(path)] = bytes }
    override fun mkdirs(path: String) { dirs += norm(path) }
    override fun delete(path: String) {
        val p = norm(path)
        files.keys.removeAll { it == p || it.startsWith("$p/") }
        dirs.removeAll { it == p || it.startsWith("$p/") }
    }

    override fun list(dir: String): List<String> {
        val p = norm(dir) + "/"
        return (files.keys + dirs).filter { it.startsWith(p) }.map { it.removePrefix(p).substringBefore('/') }.distinct().sorted()
    }

    override fun sha256(path: String) =
        MessageDigest.getInstance("SHA-256").digest(readBytes(path)).joinToString("") { "%02x".format(it) }

    override fun size(path: String) = files[norm(path)]?.size?.toLong() ?: -1
    override fun setExecutable(path: String) { executables += norm(path) }
}

/** Registra execuções e devolve respostas programadas por executável. */
class FakeProcessRunner : ProcessRunner {
    class Call(val exec: String, val args: List<String>, val workingDir: String?, val stdin: List<String>?, val environment: Map<String, String>? = null)

    class Response(val code: Int = 0, val stdout: List<String> = emptyList(), val stderr: List<String> = emptyList(), val failToStart: Throwable? = null)

    val calls = mutableListOf<Call>()
    var responder: (Call) -> Response = { Response() }

    override suspend fun run(
        exec: String,
        args: List<String>,
        workingDir: String?,
        stdin: List<String>?,
        environment: Map<String, String>?,
        onStdinWritten: (Int) -> Unit,
        onStdout: (String) -> Unit,
        onStderr: (String) -> Unit,
    ): Int {
        val call = Call(exec, args, workingDir, stdin, environment)
        calls += call
        val r = responder(call)
        r.failToStart?.let { throw it }
        stdin?.forEachIndexed { i, _ -> onStdinWritten(i + 1) }
        r.stdout.forEach(onStdout)
        r.stderr.forEach(onStderr)
        return r.code
    }
}

class FakeHttpTransport : HttpTransport {
    class Request(val url: String, val headers: List<Pair<String, String>>, val userAgent: String?)

    val requests = mutableListOf<Request>()
    var responder: (Request) -> HttpResponse = { throw java.io.IOException("sem rota para ${it.url}") }

    override suspend fun get(
        url: String,
        headers: List<Pair<String, String>>,
        userAgent: String?,
        timeoutMs: Int,
        maxBodyBytes: Int,
        allowInvalidTls: Boolean,
        keepAlive: Boolean,
        maxDurationMs: Int?,
    ): HttpResponse {
        val r = Request(url, headers, userAgent)
        requests += r
        return responder(r)
    }
}

/** Respostas por host; os demais recebem [otherwise] ou, sem ele, falham com [DnsException]. */
class FakeDnsResolver(
    private val answers: Map<String, DnsInfo> = emptyMap(),
    private val otherwise: DnsInfo? = null,
    /** Registros TXT; nome ausente não tem nenhum. */
    private val texts: Map<String, List<String>> = emptyMap(),
) : DnsResolver {
    val queried = mutableListOf<String>()

    override suspend fun resolve(host: String): DnsInfo {
        queried += host
        return answers[host] ?: otherwise ?: throw DnsException("sem resposta para $host")
    }

    override suspend fun txt(name: String): List<String> {
        queried += name
        return texts[name].orEmpty()
    }
}

fun response(
    status: Int = 200,
    body: String = "",
    headers: Map<String, List<String>> = emptyMap(),
    tlsInvalid: Boolean = false,
    certificate: TlsCertificate? = null,
    truncated: Boolean = false,
) = HttpResponse(status, headers.mapKeys { it.key.lowercase() }, body.encodeToByteArray(), tlsInvalid, certificate, truncated)

fun certificate(host: String, sha256: String = "ab12") = TlsCertificate(
    "CN=$host", "CN=Test CA,O=Test", listOf(host, "alt.$host"), LocalDateTime(2026, 1, 1, 0, 0), LocalDateTime(2026, 4, 1, 12, 30), sha256,
)
