package com.haoanlan.toolbox.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.tabler.outline.R as TablerOutline
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.gifTools
import com.haoanlan.toolbox.videoTools
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun VideoToolsScreen(
    onOpen: (Tool) -> Unit,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    onCollapsedChange: (Boolean) -> Unit = {},
) {
    val listState = rememberLazyListState()
    val collapsed by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 16
        }
    }
    LaunchedEffect(collapsed) { onCollapsedChange(collapsed) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp + topInset, bottom = 28.dp + bottomInset),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            PageHeader(
                title = "视频工具",
                subtitle = "抖音下载、提取音轨、导出画面帧",
            )
        }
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
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    onCollapsedChange: (Boolean) -> Unit = {},
) {
    val moreTools = gifTools.drop(2)
    val listState = rememberLazyListState()
    val collapsed by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 16
        }
    }
    LaunchedEffect(collapsed) { onCollapsedChange(collapsed) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp + topInset, bottom = 28.dp + bottomInset),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            PageHeader(
                title = "GIF 工具",
                subtitle = "${gifTools.size} 个本地工具，制作、编辑与转换",
            )
        }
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
        item { SectionHeader(title = "更多工具", countLabel = "${moreTools.size} 项") }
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
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
    onCollapsedChange: (Boolean) -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    val listState = rememberLazyListState()
    val collapsed by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 16
        }
    }
    LaunchedEffect(collapsed) { onCollapsedChange(collapsed) }
    val modes = listOf(
        "system" to "跟随系统",
        "light" to "浅色",
        "dark" to "深色",
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp + topInset, bottom = 28.dp + bottomInset),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            PageHeader(
                title = "设置",
                subtitle = "外观与关于",
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "外观")
                TabRow(
                    tabs = modes.map { it.second },
                    selectedTabIndex = modes.indexOfFirst { it.first == themeMode }.coerceAtLeast(0),
                    onTabSelected = { index -> onThemeModeChange(modes[index].first) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "关于")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MiuixTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                    ) {
                        SettingRow(label = "版本", value = "0.17.0-miuix5")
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
