package com.haoanlan.toolbox.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.composables.icons.tabler.outline.R as TablerOutline
import com.haoanlan.toolbox.R
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.gifTools
import com.haoanlan.toolbox.videoTools
import com.haoanlan.toolbox.ui.effect.BgEffectBackground
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Gif
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Video
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val TabTitles = listOf("视频工具", "GIF 工具", "设置")

@Composable
fun ToolboxHome(
    tabIndex: Int,
    onTabSelected: (Int) -> Unit,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpen: (Tool) -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    val pagerState = rememberPagerState(initialPage = tabIndex, pageCount = { TabTitles.size })
    val listStates = listOf(
        rememberLazyListState(),
        rememberLazyListState(),
        rememberLazyListState(),
    )
    val scrollBehaviors = listOf(
        MiuixScrollBehavior(),
        MiuixScrollBehavior(),
        MiuixScrollBehavior(),
    )
    val scope = rememberCoroutineScope()
    val currentTab = pagerState.currentPage
    // 与 ToolboxRoot 配色插值同节奏，动态背景的预设跟着深浅切换一起过渡
    val darkFraction by animateFloatAsState(
        targetValue = if (darkTheme) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "homeDarkFraction",
    )

    LaunchedEffect(pagerState.currentPage) {
        onTabSelected(pagerState.currentPage)
    }

    val navItems = remember {
        listOf(
            GlassNavigationItem(icon = MiuixIcons.Symbol.Video.toImageVector(), label = "视频"),
            GlassNavigationItem(icon = MiuixIcons.Symbol.Gif.toImageVector(), label = "GIF"),
            GlassNavigationItem(icon = MiuixIcons.Symbol.Settings.toImageVector(), label = "设置"),
        )
    }

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = TabTitles[currentTab],
                largeTitle = TabTitles[currentTab],
                backdrop = backdrop,
                isContentScrolled = listStates[currentTab].canScrollBackward,
                scrollBehavior = scrollBehaviors[currentTab],
                actions = {
                    val dark = isDarkTheme()
                    GlassIconButton(onClick = onToggleTheme) {
                        Image(
                            painter = painterResource(
                                if (dark) TablerOutline.drawable.tabler_ic_sun_outline
                                else TablerOutline.drawable.tabler_ic_moon_outline,
                            ),
                            contentDescription = if (dark) "切换到浅色" else "切换到深色",
                            colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurface),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            GlassNavigationBar(
                items = navItems,
                selectedIndex = currentTab,
                onSelect = { index ->
                    scope.launch { pagerState.animateScrollToPage(index) }
                },
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )
        },
    ) { paddingValues ->
        val pagePadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = paddingValues.calculateTopPadding() + 12.dp,
            bottom = paddingValues.calculateBottomPadding() + 16.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
        ) {
            // 动态背景只在这一层创建一次：切 tab 只换 pager 里的内容，shader 动画不重建、不断档。
            BgEffectBackground(
                dynamicBackground = true,
                darkFraction = darkFraction,
                modifier = Modifier.fillMaxSize(),
                isFullSize = true,
                // 浅色很淡、只当流动的柔光；深色预设自身颜色深、alpha 低，需要更高叠加才看得见
                alpha = { 0.50f + 0.50f * darkFraction },
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                ) { page ->
                    when (page) {
                        0 -> VideoToolsContent(
                            onOpen = onOpen,
                            listState = listStates[0],
                            scrollBehavior = scrollBehaviors[0],
                            contentPadding = pagePadding,
                        )
                        1 -> GifToolsContent(
                            onOpen = onOpen,
                            listState = listStates[1],
                            scrollBehavior = scrollBehaviors[1],
                            contentPadding = pagePadding,
                        )
                        else -> SettingsContent(
                            themeMode = themeMode,
                            onThemeModeChange = onThemeModeChange,
                            listState = listStates[2],
                            scrollBehavior = scrollBehaviors[2],
                            contentPadding = pagePadding,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoToolsContent(
    onOpen: (Tool) -> Unit,
    listState: LazyListState,
    scrollBehavior: ScrollBehavior,
    contentPadding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            FeaturedToolCard(
                tool = videoTools[0],
                onClick = { onOpen(videoTools[0]) },
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MediumToolCard(
                    tool = videoTools[1],
                    onClick = { onOpen(videoTools[1]) },
                    modifier = Modifier.weight(1f),
                )
                MediumToolCard(
                    tool = videoTools[2],
                    onClick = { onOpen(videoTools[2]) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun GifToolsContent(
    onOpen: (Tool) -> Unit,
    listState: LazyListState,
    scrollBehavior: ScrollBehavior,
    contentPadding: PaddingValues,
) {
    val moreTools = gifTools.drop(2)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MediumToolCard(
                    tool = gifTools[0],
                    onClick = { onOpen(gifTools[0]) },
                    modifier = Modifier.weight(1f),
                    emphasized = true,
                )
                MediumToolCard(
                    tool = gifTools[1],
                    onClick = { onOpen(gifTools[1]) },
                    modifier = Modifier.weight(1f),
                    emphasized = true,
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SmallTitle(
                    text = "更多工具",
                    modifier = Modifier.weight(1f),
                    insideMargin = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                )
                Text(
                    text = "${moreTools.size} 项",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                moreTools.chunked(2).forEach { rowTools ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowTools.forEach { tool ->
                            CompactToolCard(
                                tool = tool,
                                onClick = { onOpen(tool) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (rowTools.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsContent(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    listState: LazyListState,
    scrollBehavior: ScrollBehavior,
    contentPadding: PaddingValues,
) {
    val uriHandler = LocalUriHandler.current
    val colors = MiuixTheme.colorScheme
    val modes = listOf(
        Triple("system", "跟随系统", "system"),
        Triple("light", "浅色", "light"),
        Triple("dark", "深色", "dark"),
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground_png),
                    contentDescription = null,
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(24.dp)),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "工具箱",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "v0.17.0-miuix20",
                    style = MiuixTheme.textStyles.footnote2,
                    color = colors.onSurfaceVariantSummary,
                )
            }
        }
        item {
            SmallTitle(
                text = "外观",
                insideMargin = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                modes.forEach { (mode, label, preview) ->
                    ThemeModeCard(
                        label = label,
                        preview = preview,
                        selected = themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        item {
            SmallTitle(
                text = "关于",
                insideMargin = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = "GitHub 仓库",
                    summary = "haoanlan/android-toolbox",
                    onClick = {
                        uriHandler.openUri("https://github.com/haoanlan/android-toolbox")
                    },
                )
            }
        }
    }
}

@Composable
private fun ThemeModeCard(
    label: String,
    preview: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainer,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) colors.primary else colors.dividerLine,
        ),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(10.dp)),
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    when (preview) {
                        "system" -> {
                            MiniThemePreview(dark = false, modifier = Modifier.weight(1f).fillMaxHeight())
                            MiniThemePreview(dark = true, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                        "dark" -> MiniThemePreview(dark = true, modifier = Modifier.fillMaxSize())
                        else -> MiniThemePreview(dark = false, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.primary else colors.onSurface,
            )
        }
    }
}

@Composable
private fun MiniThemePreview(
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val background = if (dark) Color(0xFF14161A) else Color(0xFFF2F3F5)
    val bar = if (dark) Color(0xFF2B2F36) else Color(0xFFFFFFFF)
    val accent = Color(0xFF3482FF)
    Box(
        modifier = modifier
            .background(background)
            .padding(7.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(accent),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(bar),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(bar.copy(alpha = 0.65f)),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(8.dp)
                .clip(CircleShape)
                .background(if (dark) Color(0xFF3A82FF) else Color(0xFF3482FF)),
        )
    }
}
