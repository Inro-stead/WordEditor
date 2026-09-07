package com.wordeditor.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2B4A8F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE3F5),
    onPrimaryContainer = Color(0xFF16233F),
    secondary = Color(0xFF5B6B8C),
    background = Color(0xFFF4F5F7),
    surface = Color.White,
    surfaceVariant = Color(0xFFEFF1F5),
    onSurface = Color(0xFF1A1C20),
    outline = Color(0xFFC9CDD6)
)

@Composable
fun WordEditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, content = content)
}
