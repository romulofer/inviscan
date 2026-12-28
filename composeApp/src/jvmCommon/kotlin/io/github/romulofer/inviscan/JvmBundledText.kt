package io.github.romulofer.inviscan.platform

actual fun bundledText(path: String): String =
    checkNotNull(JvmHttpTransport::class.java.getResourceAsStream("/$path")) { "recurso ausente: $path" }
        .use { it.readBytes().decodeToString() }
