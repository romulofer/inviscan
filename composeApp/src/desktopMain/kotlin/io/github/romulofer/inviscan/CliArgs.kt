package io.github.romulofer.inviscan

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.ScanPreset

/** O que a linha de comando pediu. Sem argumentos, o app abre a janela e nada disto é usado. */
sealed interface CliCommand {
    data class Scan(val domain: String, val profile: String?, val preset: ScanPreset, val authorized: Boolean, val outsideWindow: Boolean = false) : CliCommand
    data object Monitors : CliCommand
    data object ListProfiles : CliCommand
    data object Help : CliCommand
    data class Invalid(val message: String) : CliCommand
}

fun parseCli(args: List<String>, s: Strings): CliCommand {
    val rest = ArrayDeque(args)
    val command = rest.removeFirst()
    if (command in setOf("--help", "-h")) return CliCommand.Help
    if (command == "--monitors" || command == "--list-profiles") {
        rest.firstOrNull()?.let { return CliCommand.Invalid(s.cliUnknownOption(it)) }
        return if (command == "--monitors") CliCommand.Monitors else CliCommand.ListProfiles
    }
    // Um valor que parece opção é um valor esquecido.
    fun value() = rest.removeFirstOrNull()?.takeUnless { it.startsWith("--") }
    if (command != "--scan") return CliCommand.Invalid(s.cliUnknownOption(command))
    val domain = value() ?: return CliCommand.Invalid(s.cliUnknownOption(command))
    var profile: String? = null
    var preset = ScanPreset.Passive
    var authorized = false
    var outsideWindow = false
    while (rest.isNotEmpty()) {
        when (val option = rest.removeFirst()) {
            "--profile" -> profile = value() ?: return CliCommand.Invalid(s.cliUnknownOption(option))
            "--preset" -> {
                val name = value() ?: return CliCommand.Invalid(s.cliUnknownOption(option))
                preset = ScanPreset.byId(name) ?: return CliCommand.Invalid(s.cliUnknownPreset(name, ScanPreset.BuiltIn.joinToString(", ") { it.id }))
            }
            "--authorized" -> authorized = true
            "--outside-window" -> outsideWindow = true
            else -> return CliCommand.Invalid(s.cliUnknownOption(option))
        }
    }
    return CliCommand.Scan(domain, profile, preset, authorized, outsideWindow)
}
