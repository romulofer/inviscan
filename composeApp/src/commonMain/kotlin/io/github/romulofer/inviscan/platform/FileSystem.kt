package io.github.romulofer.inviscan.platform

/** Acesso a arquivos. Operações bloqueantes: chame fora da thread de UI. */
interface FileSystem {
    fun exists(path: String): Boolean
    fun isFile(path: String): Boolean
    fun isDirectory(path: String): Boolean
    fun readText(path: String): String
    fun writeText(path: String, text: String)

    /** Troca o conteúdo de [path] de uma vez: uma queda no meio deixa o arquivo antigo inteiro. */
    fun writeTextAtomic(path: String, text: String)

    /**
     * Como [writeTextAtomic], num arquivo que só o dono lê e escreve. No Windows vale
     * a permissão da pasta. Falha, sem gravar, se não der para restringir o acesso.
     */
    fun writePrivate(path: String, bytes: ByteArray)
    fun readBytes(path: String): ByteArray
    fun writeBytes(path: String, bytes: ByteArray)
    fun mkdirs(path: String)
    fun delete(path: String)

    /** Nomes (não caminhos) dos filhos diretos de [dir], ordenados. */
    fun list(dir: String): List<String>

    /** sha256 do conteúdo, em hexadecimal minúsculo. Lê em partes: serve para arquivos grandes. */
    fun sha256(path: String): String

    /** Tamanho em bytes, ou -1 se não existir. */
    fun size(path: String): Long

    /** Marca o arquivo como executável (no-op no Windows). */
    fun setExecutable(path: String)
}
