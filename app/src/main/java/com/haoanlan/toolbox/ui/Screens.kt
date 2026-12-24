package com.haoanlan.toolbox.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.gifTools
import com.haoanlan.toolbox.videoTools
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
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
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.Video
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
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
                    GlassIconButton(onClick = onToggleTheme) {
                        Image(
                            imageVector = MiuixIcons.Symbol.Theme.toImageVector(),
                            contentDescription = "切换明暗",
                            colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurface),
                            modifier = Modifier.size(24.dp),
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
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.surface),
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
    val modes = listOf(
        "system" to "跟随系统",
        "light" to "浅色",
        "dark" to "深色",
    )
    val selectedMode = modes.indexOfFirst { it.first == themeMode }.coerceAtLeast(0)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            SmallTitle(
                text = "外观",
                insideMargin = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                OverlayDropdownPreference(
                    items = modes.map { it.second },
                    selectedIndex = selectedMode,
                    title = "主题",
                    summary = modes[selectedMode].second,
                    onSelectedIndexChange = { index ->
                        onThemeModeChange(modes[index].first)
                    },
                )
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
                BasicComponent(
                    title = "版本",
                    summary = "0.17.0-miuix7",
                    endActions = {},
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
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
