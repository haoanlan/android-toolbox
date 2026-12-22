package com.haoanlan.toolbox.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ToolboxColors = darkColorScheme(
    primary = Color(0xFFF1B45F),
    onPrimary = Color(0xFF2C1B05),
    primaryContainer = Color(0xFF4A3210),
    onPrimaryContainer = Color(0xFFFFDEA8),
    secondary = Color(0xFF8FD6B4),
    onSecondary = Color(0xFF0E241B),
    secondaryContainer = Color(0xFF234233),
    onSecondaryContainer = Color(0xFFC4F2DB),
    tertiary = Color(0xFFB9A3FF),
    onTertiary = Color(0xFF1F163D),
    tertiaryContainer = Color(0xFF352A5C),
    onTertiaryContainer = Color(0xFFE6DEFF),
    background = Color(0xFF0A0C10),
    onBackground = Color(0xFFF1EEE6),
    surface = Color(0xFF0E1117),
    onSurface = Color(0xFFF1EEE6),
    surfaceVariant = Color(0xFF161B24),
    onSurfaceVariant = Color(0xFFA7B0BF),
    surfaceContainerLowest = Color(0xFF080A0D),
    surfaceContainerLow = Color(0xFF0D1015),
    surfaceContainer = Color(0xFF11151C),
    surfaceContainerHigh = Color(0xFF171D27),
    surfaceContainerHighest = Color(0xFF1E2632),
    outline = Color(0xFF404959),
    outlineVariant = Color(0xFF232B38),
    error = Color(0xFFFF8A80),
)

private val ToolboxTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.1).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
)

private val ToolboxShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun ToolboxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ToolboxColors,
        typography = ToolboxTypography,
        shapes = ToolboxShapes,
        content = content,
    )
}
