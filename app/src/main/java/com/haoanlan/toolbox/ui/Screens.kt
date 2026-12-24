package com.haoanlan.toolbox.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.tabler.outline.R as TablerOutline
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.gifTools
import com.haoanlan.toolbox.videoTools
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
private fun ToolboxPageScaffold(
    title: String,
    subtitle: String,
    backdrop: LayerBackdrop,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    val scrollBehavior = MiuixScrollBehavior()
    val videoIcon = ImageVector.vectorResource(TablerOutline.drawable.tabler_ic_video_outline)
    val gifIcon = ImageVector.vectorResource(TablerOutline.drawable.tabler_ic_photo_video_outline)
    val settingsIcon = ImageVector.vectorResource(TablerOutline.drawable.tabler_ic_settings_outline)
    val navItems = remember(videoIcon, gifIcon, settingsIcon) {
        listOf(
            GlassNavigationItem(icon = videoIcon, label = "视频"),
            GlassNavigationItem(icon = gifIcon, label = "GIF"),
            GlassNavigationItem(icon = settingsIcon, label = "设置"),
        )
    }

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = title,
                largeTitle = title,
                subtitle = subtitle,
                backdrop = backdrop,
                isContentScrolled = listState.canScrollBackward,
                scrollBehavior = scrollBehavior,
                actions = {
                    GlassIconButton(onClick = onToggleTheme) {
                        Image(
                            painter = painterResource(
                                if (darkTheme) TablerOutline.drawable.tabler_ic_sun_outline
                                else TablerOutline.drawable.tabler_ic_moon_outline,
                            ),
                            contentDescription = if (darkTheme) "切换到浅色" else "切换到深色",
                            colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurface),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            GlassNavigationBar(
                items = navItems,
                selectedIndex = selectedTab,
                onSelect = onSelectTab,
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = paddingValues.calculateTopPadding() + 12.dp,
                    bottom = paddingValues.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
fun VideoToolsScreen(
    onOpen: (Tool) -> Unit,
    backdrop: LayerBackdrop,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    ToolboxPageScaffold(
        title = "视频工具",
        subtitle = "抖音下载、提取音轨、导出画面帧",
        backdrop = backdrop,
        darkTheme = darkTheme,
        onToggleTheme = onToggleTheme,
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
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
fun GifToolsScreen(
    onOpen: (Tool) -> Unit,
    backdrop: LayerBackdrop,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    val moreTools = gifTools.drop(2)
    ToolboxPageScaffold(
        title = "GIF 工具",
        subtitle = "${gifTools.size} 个本地工具，制作、编辑与转换",
        backdrop = backdrop,
        darkTheme = darkTheme,
        onToggleTheme = onToggleTheme,
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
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
                    insideMargin = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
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
fun SettingsScreen(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    backdrop: LayerBackdrop,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val modes = listOf(
        "system" to "跟随系统",
        "light" to "浅色",
        "dark" to "深色",
    )

    ToolboxPageScaffold(
        title = "设置",
        subtitle = "外观与关于",
        backdrop = backdrop,
        darkTheme = darkTheme,
        onToggleTheme = onToggleTheme,
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallTitle(
                    text = "外观",
                    insideMargin = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
                )
                TabRow(
                    tabs = modes.map { it.second },
                    selectedTabIndex = modes.indexOfFirst { it.first == themeMode }.coerceAtLeast(0),
                    onTabSelected = { index -> onThemeModeChange(modes[index].first) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallTitle(
                    text = "关于",
                    insideMargin = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    SettingRow(label = "版本", value = "0.17.0-miuix6")
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                uriHandler.openUri("https://github.com/haoanlan/android-toolbox")
                            }
                            .padding(vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            painter = painterResource(TablerOutline.drawable.tabler_ic_brand_github_outline),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = "GitHub 仓库",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "haoanlan/android-toolbox",
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}
