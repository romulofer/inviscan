package io.github.romulofer.inviscan.platform

/** Aviso do sistema sobre o scan [scanId]. O texto não cita hosts: pode aparecer na tela bloqueada. */
class ScanNotice(val scanId: String, val title: String, val text: String)

/** Mostra avisos fora do app. Sem suporte ou permissão, não faz nada: o resultado continua na tela de monitores. */
fun interface Notifier {
    fun notify(notice: ScanNotice)

    companion object {
        val None = Notifier {}
    }
}
