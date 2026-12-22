package com.haoanlan.toolbox.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF3D5FA8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDAE2FF),
    onPrimaryContainer = Color(0xFF001A41),
    inversePrimary = Color(0xFFB0C6FF),
    secondary = Color(0xFF586578),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBE2F1),
    onSecondaryContainer = Color(0xFF151D2A),
    tertiary = Color(0xFF73597D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFBD8FF),
    onTertiaryContainer = Color(0xFF2B1735),
    background = Color(0xFFF7F9FE),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFF7F9FE),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE0E2EB),
    onSurfaceVariant = Color(0xFF44474E),
    surfaceTint = Color(0xFF3D5FA8),
    inverseSurface = Color(0xFF2E3036),
    inverseOnSurface = Color(0xFFF0F0F7),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF7F9FE),
    surfaceDim = Color(0xFFD7DAE0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F4FA),
    surfaceContainer = Color(0xFFEBEEF5),
    surfaceContainerHigh = Color(0xFFE5E8EF),
    surfaceContainerHighest = Color(0xFFDFE3EA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB0C6FF),
    onPrimary = Color(0xFF003067),
    primaryContainer = Color(0xFF234B96),
    onPrimaryContainer = Color(0xFFDAE2FF),
    inversePrimary = Color(0xFF3D5FA8),
    secondary = Color(0xFFBCC7DB),
    onSecondary = Color(0xFF263040),
    secondaryContainer = Color(0xFF3D4757),
    onSecondaryContainer = Color(0xFFDBE2F1),
    tertiary = Color(0xFFDEBCE5),
    onTertiary = Color(0xFF44294D),
    tertiaryContainer = Color(0xFF5C4055),
    onTertiaryContainer = Color(0xFFFBD8FF),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceTint = Color(0xFFB0C6FF),
    inverseSurface = Color(0xFFE2E2E6),
    inverseOnSurface = Color(0xFF2E3036),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474E),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF383A40),
    surfaceDim = Color(0xFF111318),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF272A2F),
    surfaceContainerHighest = Color(0xFF32353A),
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
private fun animatedColor(target: Color): Color {
    return animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 280),
        label = "themeColor",
    ).value
}

@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    return target.copy(
        primary = animatedColor(target.primary),
        onPrimary = animatedColor(target.onPrimary),
        primaryContainer = animatedColor(target.primaryContainer),
        onPrimaryContainer = animatedColor(target.onPrimaryContainer),
        secondary = animatedColor(target.secondary),
        onSecondary = animatedColor(target.onSecondary),
        secondaryContainer = animatedColor(target.secondaryContainer),
        onSecondaryContainer = animatedColor(target.onSecondaryContainer),
        tertiary = animatedColor(target.tertiary),
        onTertiary = animatedColor(target.onTertiary),
        tertiaryContainer = animatedColor(target.tertiaryContainer),
        onTertiaryContainer = animatedColor(target.onTertiaryContainer),
        background = animatedColor(target.background),
        onBackground = animatedColor(target.onBackground),
        surface = animatedColor(target.surface),
        onSurface = animatedColor(target.onSurface),
        surfaceVariant = animatedColor(target.surfaceVariant),
        onSurfaceVariant = animatedColor(target.onSurfaceVariant),
        error = animatedColor(target.error),
        onError = animatedColor(target.onError),
        outline = animatedColor(target.outline),
        outlineVariant = animatedColor(target.outlineVariant),
        surfaceContainerLowest = animatedColor(target.surfaceContainerLowest),
        surfaceContainerLow = animatedColor(target.surfaceContainerLow),
        surfaceContainer = animatedColor(target.surfaceContainer),
        surfaceContainerHigh = animatedColor(target.surfaceContainerHigh),
        surfaceContainerHighest = animatedColor(target.surfaceContainerHighest),
    )
}

@Composable
fun ToolboxTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val target = if (darkTheme) DarkColors else LightColors
    val colorScheme = animatedColorScheme(target)
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ToolboxTypography,
        shapes = ToolboxShapes,
        content = content,
    )
}
