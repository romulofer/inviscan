package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private val light = lightColorScheme(primary = Color(0xFFD35400), secondary = Color(0xFF6D4C41))
private val dark = darkColorScheme(primary = Color(0xFFFFA463), secondary = Color(0xFFBCAAA4))

@Composable
fun AppTheme(choice: ThemeChoice, onApplied: (dark: Boolean) -> Unit, content: @Composable () -> Unit) {
    val useDark = when (choice) {
        ThemeChoice.System -> isSystemInDarkTheme()
        ThemeChoice.Light -> false
        ThemeChoice.Dark -> true
    }
    LaunchedEffect(useDark) { onApplied(useDark) }
    MaterialTheme(colorScheme = if (useDark) dark else light) {
        // Sem imePadding, o teclado do Android cobre os botões e os campos do fim da tela.
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) { content() }
    }
}
