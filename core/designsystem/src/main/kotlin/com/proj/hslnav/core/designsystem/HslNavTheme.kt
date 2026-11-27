package com.proj.hslnav.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val HslNavLightColors = lightColorScheme(
    primary = Color(0xFF155D3A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8EAD6),
    onPrimaryContainer = Color(0xFF092F1E),
    secondary = Color(0xFF6750A4),
    tertiary = Color(0xFF9A5B00),
    background = Color(0xFFFBF9F4),
    surface = Color(0xFFFBF9F4),
    surfaceVariant = Color(0xFFE1F1E7),
)

@Composable
fun HslNavTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HslNavLightColors,
        content = content,
    )
}
