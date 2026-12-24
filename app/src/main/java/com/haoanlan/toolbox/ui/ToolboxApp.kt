package com.haoanlan.toolbox.ui

import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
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
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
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

    val backdropColor = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop {
        drawRect(backdropColor)
        drawContent()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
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
                val topInset = 12.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val bottomInset = 84.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val tabTitles = listOf("视频工具", "GIF 工具", "设置")
                var tabCollapsed by remember(tabIndex) { mutableStateOf(false) }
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
                                    onCollapsedChange = { if (tab == tabIndex) tabCollapsed = it },
                                )
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = tabCollapsed,
                    enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { -it / 2 },
                    exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 2 },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    CollapsedTopBar(
                        title = tabTitles[tabIndex],
                        backdrop = backdrop,
                        darkTheme = darkTheme,
                        onToggleTheme = onToggleTheme,
                    )
                }
                if (!tabCollapsed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = 8.dp, end = 16.dp),
                    ) {
                        GlassThemeButton(
                            backdrop = backdrop,
                            darkTheme = darkTheme,
                            onToggleTheme = onToggleTheme,
                            size = 42.dp,
                        )
                    }
                }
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
private fun GlassThemeButton(
    backdrop: LayerBackdrop,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(size)
            .shadow(6.dp, shape, clip = false)
            .textureBlur(
                backdrop = backdrop,
                shape = shape,
                blurRadius = 20f,
                colors = BlurDefaults.blurColors(
                    blendColors = listOf(BlendColorEntry(color = colors.surfaceContainer.copy(alpha = 0.72f))),
                ),
            )
            .clip(shape)
            .clickable(onClick = onToggleTheme),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(
                if (darkTheme) TablerOutline.drawable.tabler_ic_sun_outline
                else TablerOutline.drawable.tabler_ic_moon_outline,
            ),
            contentDescription = if (darkTheme) "切换到浅色" else "切换到深色",
            colorFilter = ColorFilter.tint(colors.onSurface),
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun CollapsedTopBar(
    title: String,
    backdrop: LayerBackdrop,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .shadow(8.dp, shape, clip = false)
                .textureBlur(
                    backdrop = backdrop,
                    shape = shape,
                    blurRadius = 25f,
                    colors = BlurDefaults.blurColors(
                        blendColors = listOf(BlendColorEntry(color = colors.surfaceContainer.copy(alpha = 0.72f))),
                    ),
                ),
        ) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.title4,
                color = colors.onSurface,
                modifier = Modifier.align(Alignment.Center),
            )
            Box(modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHighest)
                        .clickable(onClick = onToggleTheme),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(
                            if (darkTheme) TablerOutline.drawable.tabler_ic_sun_outline
                            else TablerOutline.drawable.tabler_ic_moon_outline,
                        ),
                        contentDescription = if (darkTheme) "切换到浅色" else "切换到深色",
                        colorFilter = ColorFilter.tint(colors.onSurface),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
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
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .shadow(12.dp, shape, clip = false)
                .textureBlur(
                    backdrop = backdrop,
                    shape = shape,
                    blurRadius = 25f,
                    colors = BlurDefaults.blurColors(
                        blendColors = listOf(
                            BlendColorEntry(color = colors.surfaceContainer.copy(alpha = 0.74f)),
                        ),
                    ),
                )
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, (label, iconRes) ->
                val selected = selectedIndex == index
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (selected) colors.surfaceContainerHighest else Color.Transparent,
                        )
                        .clickable { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Image(
                        painter = painterResource(iconRes),
                        contentDescription = label,
                        colorFilter = ColorFilter.tint(
                            if (selected) colors.onSurface
                            else colors.onSurfaceContainer.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.onSurface
                        else colors.onSurfaceContainer.copy(alpha = 0.55f),
                    )
                }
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
            .background(MiuixTheme.colorScheme.surface)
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
