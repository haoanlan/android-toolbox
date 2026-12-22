package com.haoanlan.toolbox.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ToolboxColors = darkColorScheme(
    primary = Color(0xFFE7B46A),
    onPrimary = Color(0xFF2A1C06),
    secondary = Color(0xFF9DB8E8),
    onSecondary = Color(0xFF0E1B30),
    background = Color(0xFF0B0E13),
    onBackground = Color(0xFFECE8DE),
    surface = Color(0xFF11161E),
    onSurface = Color(0xFFECE8DE),
    surfaceVariant = Color(0xFF181E28),
    onSurfaceVariant = Color(0xFFA4ADBC),
    outline = Color(0xFF2A3341),
    outlineVariant = Color(0xFF1E2631),
)

@Composable
fun ToolboxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ToolboxColors,
        content = content,
    )
}
