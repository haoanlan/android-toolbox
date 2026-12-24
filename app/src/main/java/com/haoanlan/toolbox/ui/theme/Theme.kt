package com.haoanlan.toolbox.ui.theme

import androidx.compose.runtime.Composable

/** All UI reads MiuixTheme tokens directly from the outer MiuixTheme provider. */
@Composable
fun ToolboxTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    content()
}
