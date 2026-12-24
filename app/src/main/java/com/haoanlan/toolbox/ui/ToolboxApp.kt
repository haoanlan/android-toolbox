package com.haoanlan.toolbox.ui

import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.composables.icons.tabler.outline.R as TablerOutline
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.allTools
import com.haoanlan.toolbox.ui.theme.ToolboxTheme
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.basic.Surface

@Composable
fun ToolboxRoot() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("toolbox", Context.MODE_PRIVATE)
    }
    var themeMode by rememberSaveable {
        mutableStateOf(prefs.getString("theme_mode", "light") ?: "light")
    }
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val view = LocalView.current

    SideEffect {
        if (!view.isInEditMode) {
            (view.context as? Activity)?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val miuixController = remember(darkTheme) {
        ThemeController(
            colorSchemeMode = if (darkTheme) ColorSchemeMode.Dark else ColorSchemeMode.Light,
            isDark = darkTheme,
        )
    }
    MiuixTheme(controller = miuixController) {
        ToolboxTheme(darkTheme = darkTheme) {
            ToolboxApp(
                darkTheme = darkTheme,
                themeMode = themeMode,
                onThemeModeChange = { mode ->
                    themeMode = mode
                    prefs.edit().putString("theme_mode", mode).apply()
                },
                onToggleTheme = {
                    val next = if (darkTheme) "light" else "dark"
                    themeMode = next
                    prefs.edit().putString("theme_mode", next).apply()
                },
            )
        }
    }
}

@Composable
private fun ToolboxApp(
    darkTheme: Boolean,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    onToggleTheme: () -> Unit,
) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = remember(selectedId) { allTools.firstOrNull { it.id == selectedId } }
    val stateHolder = rememberSaveableStateHolder()

    BackHandler(enabled = selected != null) {
        selectedId = null
    }

    val backdropColor = MiuixTheme.colorScheme.background
    val backdrop = rememberLayerBackdrop {
        drawRect(backdropColor)
        drawContent()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background),
    ) {
        AnimatedContent(
            targetState = selected,
        transitionSpec = {
            if (targetState != null) {
                (fadeIn(tween(240)) + slideInHorizontally(tween(300)) { it / 8 }) togetherWith
                    fadeOut(tween(160))
            } else {
                fadeIn(tween(240)) togetherWith
                    (fadeOut(tween(180)) + slideOutHorizontally(tween(280)) { it / 8 })
            }
        },
        label = "detail",
    ) { tool ->
        if (tool != null) {
            ToolDetailScreen(tool = tool, onBack = { selectedId = null })
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                val topInset = 52.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val bottomInset = 92.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop),
                ) {
                    AnimatedContent(
                        targetState = tabIndex,
                        transitionSpec = {
                            val forward = targetState > initialState
                            (slideInHorizontally(tween(280)) { width ->
                                if (forward) width / 12 else -width / 12
                            } + fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(tween(280)) { width ->
                                    if (forward) -width / 12 else width / 12
                                } + fadeOut(tween(180)))
                        },
                        label = "tabs",
                    ) { tab ->
                        stateHolder.SaveableStateProvider(tab) {
                            when (tab) {
                                0 -> VideoToolsScreen(
                                    onOpen = { selectedId = it.id },
                                    topInset = topInset,
                                    bottomInset = bottomInset,
                                )
                                1 -> GifToolsScreen(
                                    onOpen = { selectedId = it.id },
                                    topInset = topInset,
                                    bottomInset = bottomInset,
                                )
                                else -> SettingsScreen(
                                    themeMode = themeMode,
                                    onThemeModeChange = onThemeModeChange,
                                    topInset = topInset,
                                    bottomInset = bottomInset,
                                )
                            }
                        }
                    }
                }
                ToolboxTopBar(
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                )
                Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                    ToolboxBottomBar(
                        selectedIndex = tabIndex,
                        onSelect = { tabIndex = it },
                        backdrop = backdrop,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun ToolboxTopBar(
    backdrop: LayerBackdrop,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val blurSupported = isRuntimeShaderSupported()
    val barModifier = if (blurSupported) {
        Modifier.progressiveTextureBlur(
            backdrop = backdrop,
            shape = RectangleShape,
            blurRadius = 25f,
            gradient = ProgressiveBlur.Top,
            colors = BlurDefaults.blurColors(
                blendColors = listOf(BlendColorEntry(color = colors.surface.copy(alpha = 0.82f))),
            ),
        )
    } else {
        Modifier.background(
            Brush.verticalGradient(
                listOf(
                    colors.background.copy(alpha = 0.96f),
                    colors.background.copy(alpha = 0.88f),
                    colors.background.copy(alpha = 0f),
                ),
            ),
        )
    }
    Box(modifier = modifier.then(barModifier)) {
        SmallTopAppBar(
            title = "工具箱",
            color = Color.Transparent,
            titleColor = colors.onSurface,
            actions = {
                MiuixIconButton(onClick = onToggleTheme) {
                    Image(
                        painter = painterResource(
                            if (darkTheme) {
                                TablerOutline.drawable.tabler_ic_sun_outline
                            } else {
                                TablerOutline.drawable.tabler_ic_moon_outline
                            },
                        ),
                        contentDescription = if (darkTheme) "切换到浅色" else "切换到深色",
                        colorFilter = ColorFilter.tint(colors.onSurfaceVariantSummary),
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        )
    }
}

@Composable
private fun ToolboxBottomBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop,
) {
    val tabs = listOf(
        "视频" to TablerOutline.drawable.tabler_ic_video_outline,
        "GIF" to TablerOutline.drawable.tabler_ic_photo_video_outline,
        "设置" to TablerOutline.drawable.tabler_ic_settings_outline,
    )
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .shadow(10.dp, shape, clip = false)
                .textureBlur(
                    backdrop = backdrop,
                    shape = shape,
                    blurRadius = 25f,
                    colors = BlurDefaults.blurColors(
                        blendColors = listOf(
                            BlendColorEntry(color = colors.surface.copy(alpha = 0.72f)),
                        ),
                    ),
                )
                .height(52.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, (label, iconRes) ->
                FloatingNavigationBarItem(
                    selected = selectedIndex == index,
                    onClick = { onSelect(index) },
                    icon = ImageVector.vectorResource(iconRes),
                    label = label,
                    modifier = Modifier.width(56.dp),
                )
            }
        }
    }
}

@Composable
private fun ToolDetailScreen(
    tool: Tool,
    onBack: () -> Unit,
) {
    var detailHasVideo by remember(tool.id) { mutableStateOf(false) }
    var detailReplaceToken by remember(tool.id) { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        val colors = MiuixTheme.colorScheme
        SmallTopAppBar(
            title = tool.title,
            color = Color.Transparent,
            titleColor = colors.onSurface,
            navigationIcon = {
                MiuixIconButton(onClick = onBack) {
                    Image(
                        painter = painterResource(TablerOutline.drawable.tabler_ic_arrow_left_outline),
                        contentDescription = "返回",
                        colorFilter = ColorFilter.tint(colors.onSurface),
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
            actions = {
                if ((tool.id == "video_to_gif" || tool.id == "export_frames") && detailHasVideo) {
                    MiuixButton(
                        onClick = { detailReplaceToken += 1 },
                        colors = ButtonDefaults.buttonColors(
                            color = colors.tertiaryContainer,
                            contentColor = colors.onTertiaryContainer,
                        ),
                        minHeight = 36.dp,
                        insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(text = "换视频", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
        )

        when (tool.id) {
            "douyin" -> DouyinDownloadScreen(tool, Modifier.weight(1f).fillMaxWidth())
            "extract_audio" -> ExtractAudioScreen(tool, Modifier.weight(1f).fillMaxWidth())
            "export_frames" -> ExportFramesScreen(
                tool = tool,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                replaceToken = detailReplaceToken,
                onPickedStateChange = { detailHasVideo = it },
            )
            "video_to_gif" -> VideoToGifScreen(
                tool = tool,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                replaceToken = detailReplaceToken,
                onPickedStateChange = { detailHasVideo = it },
            )
            "images_to_gif" -> ImagesToGifScreen(
                tool = tool,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            "compress_gif" -> CompressGifScreen(
                tool = tool,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            "split_gif" -> SplitGifScreen(
                tool = tool,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            "edit_gif" -> EditGifScreen(
                tool = tool,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            "live_to_gif" -> LiveToGifScreen(
                tool = tool,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            "gif_to_video" -> GifToVideoScreen(tool, Modifier.weight(1f).fillMaxWidth())
            else -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ToolIconTile(tool = tool, size = 88.dp, corner = 26.dp, iconSize = 42.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = tool.title,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = tool.summary,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(26.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer)
                            .border(
                                width = 1.dp,
                                color = MiuixTheme.colorScheme.dividerLine,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                    ) {
                        Text(
                            text = "功能界面还没接入，下一步实现。",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}
