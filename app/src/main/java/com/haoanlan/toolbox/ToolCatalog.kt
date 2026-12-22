package com.haoanlan.toolbox

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrandingWatermark
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.ui.graphics.vector.ImageVector

data class Tool(
    val id: String,
    val title: String,
    val summary: String,
    val icon: ImageVector,
)

data class ToolSection(
    val title: String,
    val countLabel: String,
    val tools: List<Tool>,
)

val toolSections = listOf(
    ToolSection(
        title = "视频工具",
        countLabel = "3 项",
        tools = listOf(
            Tool(
                id = "douyin",
                title = "抖音无水印下载",
                summary = "粘贴分享链接，保存无水印视频或图集",
                icon = Icons.Outlined.Download,
            ),
            Tool(
                id = "extract_audio",
                title = "视频提取音频",
                summary = "无损抽出原始音轨，输出 M4A",
                icon = Icons.Outlined.MusicNote,
            ),
            Tool(
                id = "export_frames",
                title = "视频导出帧",
                summary = "按时间点或间隔批量导出 PNG / JPG",
                icon = Icons.Outlined.PhotoLibrary,
            ),
        ),
    ),
    ToolSection(
        title = "GIF 工具",
        countLabel = "12 项",
        tools = listOf(
            Tool(
                id = "video_to_gif",
                title = "视频转 GIF",
                summary = "选时间段与尺寸，生成循环动图",
                icon = Icons.Outlined.GifBox,
            ),
            Tool(
                id = "images_to_gif",
                title = "图片制作 GIF",
                summary = "多张图片排序，逐帧合成 GIF",
                icon = Icons.Outlined.Collections,
            ),
            Tool(
                id = "edit_gif",
                title = "编辑 GIF",
                summary = "预览并调整帧、时长与画布",
                icon = Icons.Outlined.Edit,
            ),
            Tool(
                id = "compress_gif",
                title = "GIF 压缩",
                summary = "降分辨率 / 抽帧 / 减色，压到目标大小",
                icon = Icons.Outlined.Compress,
            ),
            Tool(
                id = "gif_to_video",
                title = "GIF 转视频",
                summary = "导出 MP4，方便发送和二次剪辑",
                icon = Icons.Outlined.Movie,
            ),
            Tool(
                id = "split_gif",
                title = "GIF 分解",
                summary = "把每一帧导出成图片",
                icon = Icons.Outlined.GridView,
            ),
            Tool(
                id = "crop_gif",
                title = "GIF 裁剪",
                summary = "裁掉多余边缘，保留主体",
                icon = Icons.Outlined.Crop,
            ),
            Tool(
                id = "rotate_gif",
                title = "GIF 旋转",
                summary = "90° / 180° / 270° 旋转",
                icon = Icons.Outlined.RotateRight,
            ),
            Tool(
                id = "reverse_gif",
                title = "GIF 倒放",
                summary = "反转播放顺序",
                icon = Icons.Outlined.SwapVert,
            ),
            Tool(
                id = "play_gif",
                title = "GIF 播放",
                summary = "本地预览，逐帧查看",
                icon = Icons.Outlined.PlayCircle,
            ),
            Tool(
                id = "watermark_gif",
                title = "添加水印",
                summary = "叠加文字水印，位置和透明度可调",
                icon = Icons.Outlined.BrandingWatermark,
            ),
            Tool(
                id = "live_to_gif",
                title = "实况照片转 GIF",
                summary = "读取安卓动态照片里的视频并转成 GIF",
                icon = Icons.Outlined.MotionPhotosOn,
            ),
        ),
    ),
)

val allTools = toolSections.flatMap { it.tools }
