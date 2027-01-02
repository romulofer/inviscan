package io.github.romulofer.inviscan.platform

import androidx.compose.runtime.Composable

/** Botão ou gesto de voltar do sistema. O desktop não tem um. */
@Composable
expect fun SystemBack(enabled: Boolean, onBack: () -> Unit)
