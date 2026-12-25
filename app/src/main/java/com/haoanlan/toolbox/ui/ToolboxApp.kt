package com.haoanlan.toolbox.ui

import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import com.haoanlan.toolbox.ui.theme.lerpColors
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.toImageVector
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

    val lightController = remember {
        ThemeController(colorSchemeMode = ColorSchemeMode.Light, isDark = false)
    }
    val darkController = remember {
        ThemeController(colorSchemeMode = ColorSchemeMode.Dark, isDark = true)
    }
    val lightColors = lightController.currentColors()
    val darkColors = darkController.currentColors()
    // 深浅切换时逐字段插值配色，避免整屏颜色瞬间跳变
    val themeFraction by animateFloatAsState(
        targetValue = if (darkTheme) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "themeFraction",
    )
    val colors = remember(lightColors, darkColors, themeFraction) {
        lerpColors(lightColors, darkColors, themeFraction)
    }
    MiuixTheme(colors = colors) {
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

    val backdrop = rememberLayerBackdrop()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
    ) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally(tween(300)) { it } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(300)) { -it / 4 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(tween(300)) { -it / 4 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(300)) { it } + fadeOut(tween(180)))
                }
            },
            label = "detail",
        ) { tool ->
            if (tool != null) {
                ToolDetailScreen(tool = tool, onBack = { selectedId = null })
            } else {
                ToolboxHome(
                    tabIndex = tabIndex,
                    onTabSelected = { tabIndex = it },
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onOpen = { selectedId = it.id },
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
    var douyinResetAvailable by remember(tool.id) { mutableStateOf(false) }
    var douyinResetToken by remember(tool.id) { mutableIntStateOf(0) }
    val backdrop = rememberLayerBackdrop()
    val colors = MiuixTheme.colorScheme
    val backIcon = MiuixIcons.Symbol.ChevronBackward.toImageVector()

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = tool.title,
                expandable = false,
                backdrop = backdrop,
                isContentScrolled = true,
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        Image(
                            imageVector = backIcon,
                            contentDescription = "返回",
                            colorFilter = ColorFilter.tint(colors.onSurface),
                            modifier = Modifier.size(24.dp),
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
                    if (tool.id == "douyin" && douyinResetAvailable) {
                        MiuixButton(
                            onClick = { douyinResetToken += 1 },
                            colors = ButtonDefaults.buttonColors(
                                color = colors.tertiaryContainer,
                                contentColor = colors.onTertiaryContainer,
                            ),
                            minHeight = 36.dp,
                            insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(text = "重新解析", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = paddingValues.calculateTopPadding())
                    .navigationBarsPadding(),
            ) {
        when (tool.id) {
            "douyin" -> DouyinDownloadScreen(
                tool = tool,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                resetToken = douyinResetToken,
                onResetAvailableChange = { douyinResetAvailable = it },
            )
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
    }
}
