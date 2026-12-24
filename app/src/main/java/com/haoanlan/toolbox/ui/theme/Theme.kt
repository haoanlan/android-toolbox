package com.haoanlan.toolbox.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Bridges the active Miuix palette into Material 3 locals so remaining
 * Material components follow the same HyperOS colors, shapes and type scale.
 */
@Composable
fun ToolboxTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val m = MiuixTheme.colorScheme
    val t = MiuixTheme.textStyles

    val colors = if (darkTheme) {
        darkColorScheme(
            primary = m.primary,
            onPrimary = m.onPrimary,
            primaryContainer = m.tertiaryContainer,
            onPrimaryContainer = m.onTertiaryContainer,
            inversePrimary = m.primaryContainer,
            secondary = m.secondary,
            onSecondary = m.onSecondary,
            secondaryContainer = m.secondaryContainer,
            onSecondaryContainer = m.onSurface,
            tertiary = m.primaryContainer,
            onTertiary = m.onPrimaryContainer,
            tertiaryContainer = m.tertiaryContainer,
            onTertiaryContainer = m.onTertiaryContainer,
            background = m.background,
            onBackground = m.onBackground,
            surface = m.surface,
            onSurface = m.onSurface,
            surfaceVariant = m.surfaceVariant,
            onSurfaceVariant = m.onSurfaceVariantSummary,
            surfaceTint = m.primary,
            inverseSurface = m.onSurface,
            inverseOnSurface = m.surface,
            error = m.error,
            onError = m.onError,
            errorContainer = m.errorContainer,
            onErrorContainer = m.onErrorContainer,
            outline = m.outline,
            outlineVariant = m.dividerLine,
            scrim = Color.Black,
            surfaceBright = m.surface,
            surfaceDim = m.surfaceContainerHigh,
            surfaceContainerLowest = m.surfaceContainer,
            surfaceContainerLow = m.surfaceContainer,
            surfaceContainer = m.surfaceContainer,
            surfaceContainerHigh = m.surfaceContainerHigh,
            surfaceContainerHighest = m.surfaceContainerHighest,
        )
    } else {
        lightColorScheme(
            primary = m.primary,
            onPrimary = m.onPrimary,
            primaryContainer = m.tertiaryContainer,
            onPrimaryContainer = m.onTertiaryContainer,
            inversePrimary = m.primaryContainer,
            secondary = m.secondary,
            onSecondary = m.onSecondary,
            secondaryContainer = m.secondaryContainer,
            onSecondaryContainer = m.onSurface,
            tertiary = m.primaryContainer,
            onTertiary = m.onPrimaryContainer,
            tertiaryContainer = m.tertiaryContainer,
            onTertiaryContainer = m.onTertiaryContainer,
            background = m.background,
            onBackground = m.onBackground,
            surface = m.surface,
            onSurface = m.onSurface,
            surfaceVariant = m.surfaceVariant,
            onSurfaceVariant = m.onSurfaceVariantSummary,
            surfaceTint = m.primary,
            inverseSurface = m.onSurface,
            inverseOnSurface = m.surface,
            error = m.error,
            onError = m.onError,
            errorContainer = m.errorContainer,
            onErrorContainer = m.onErrorContainer,
            outline = m.outline,
            outlineVariant = m.dividerLine,
            scrim = Color.Black,
            surfaceBright = m.surface,
            surfaceDim = m.surfaceContainerHigh,
            surfaceContainerLowest = m.surfaceContainer,
            surfaceContainerLow = m.surfaceContainer,
            surfaceContainer = m.surfaceContainer,
            surfaceContainerHigh = m.surfaceContainerHigh,
            surfaceContainerHighest = m.surfaceContainerHighest,
        )
    }

    val typography = Typography(
        displaySmall = t.title1,
        headlineLarge = t.title1,
        headlineMedium = t.title2,
        headlineSmall = t.title3,
        titleLarge = t.title3,
        titleMedium = t.title4,
        titleSmall = t.headline1,
        bodyLarge = t.body1,
        bodyMedium = t.body2,
        bodySmall = t.footnote1,
        labelLarge = t.button,
        labelMedium = t.footnote1,
        labelSmall = t.footnote2,
    )

    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(22.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}
