package io.github.romulofer.inviscan.platform

/**
 * Executa ferramentas externas. Sempre sem shell: [exec] e [args] vão direto ao
 * sistema, então valores com espaços ou aspas não injetam opções.
 */
interface ProcessRunner {
    /**
     * Inicia o processo, drena stdout e stderr em paralelo (evita deadlock de
     * pipe cheio) e devolve o código de saída. Cada linha vai para o callback
     * respectivo. Se [stdin] não for nulo, as linhas são escritas na entrada e
     * ela é fechada em seguida; [onStdinWritten] recebe o total já escrito.
     *
     * O processo herda o ambiente do app. Com [environment], recebe só essas
     * variáveis e as básicas do sistema (`PATH`, pasta temporária, proxy).
     *
     * Lança [java.io.IOException] (ou equivalente) se o processo não puder ser
     * iniciado. O cancelamento da corrotina encerra o processo.
     */
    suspend fun run(
        exec: String,
        args: List<String>,
        workingDir: String? = null,
        stdin: List<String>? = null,
        environment: Map<String, String>? = null,
        onStdinWritten: (Int) -> Unit = {},
        onStdout: (String) -> Unit = {},
        onStderr: (String) -> Unit = {},
    ): Int
}
