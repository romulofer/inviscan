package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val light = lightColorScheme(primary = Color(0xFFD35400), secondary = Color(0xFF6D4C41))
private val dark = darkColorScheme(primary = Color(0xFFFFA463), secondary = Color(0xFFBCAAA4))

@Composable
fun AppTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    val useDark = when (choice) {
        ThemeChoice.System -> isSystemInDarkTheme()
        ThemeChoice.Light -> false
        ThemeChoice.Dark -> true
    }
    MaterialTheme(colorScheme = if (useDark) dark else light, content = content)
}
