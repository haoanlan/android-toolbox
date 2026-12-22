package com.haoanlan.toolbox.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.gifTools
import com.haoanlan.toolbox.videoTools

@Composable
fun VideoToolsScreen(onOpen: (Tool) -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 132.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { BrandBar() }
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
        item { FooterNote("文件只在本机处理，不上传。") }
    }
}

@Composable
fun GifToolsScreen(onOpen: (Tool) -> Unit) {
    val moreTools = gifTools.drop(2)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 132.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { BrandBar() }
        item {
            PageHeader(
                title = "GIF 工具",
                subtitle = "12 个本地工具，制作、裁剪、压缩与编辑",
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
        item { SectionHeader(title = "更多工具", countLabel = "10 项") }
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
        item { FooterNote("文件只在本机处理，不上传。") }
    }
}
