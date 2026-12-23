package com.haoanlan.toolbox

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.composables.icons.tabler.outline.R as TablerOutline

data class Tool(
    val id: String,
    val title: String,
    val summary: String,
    @DrawableRes val iconRes: Int,
    val accent: Color,
)

private val AccentAmber = Color(0xFF3F6FD8)
private val AccentCoral = Color(0xFFB45C80)
private val AccentMint = Color(0xFF2A8C86)
private val AccentSky = Color(0xFF3E86C6)
private val AccentViolet = Color(0xFF5E58C4)
private val AccentPink = Color(0xFF8C5AA8)
private val AccentTeal = Color(0xFF1F8FA8)

val videoTools = listOf(
    Tool(
        id = "douyin",
        title = "抖音无水印下载",
        summary = "粘贴分享链接，保存无水印视频或图集",
        iconRes = TablerOutline.drawable.tabler_ic_brand_tiktok_outline,
        accent = AccentCoral,
    ),
    Tool(
        id = "extract_audio",
        title = "视频提取音频",
        summary = "无损抽出原始音轨，输出 M4A",
        iconRes = TablerOutline.drawable.tabler_ic_music_outline,
        accent = AccentSky,
    ),
    Tool(
        id = "export_frames",
        title = "视频导出帧",
        summary = "选中画面，导出单帧 PNG / JPG",
        iconRes = TablerOutline.drawable.tabler_ic_photo_outline,
        accent = AccentMint,
    ),
    Tool(
        id = "frame_interp",
        title = "视频补帧",
        summary = "30 帧补到 60 帧，保持时长与音轨",
        iconRes = TablerOutline.drawable.tabler_ic_refresh_outline,
        accent = AccentViolet,
    ),
)

val gifTools = listOf(
    Tool(
        id = "video_to_gif",
        title = "视频转 GIF",
        summary = "选时间段与尺寸，生成循环动图",
        iconRes = TablerOutline.drawable.tabler_ic_gif_outline,
        accent = AccentAmber,
    ),
    Tool(
        id = "images_to_gif",
        title = "图片制作 GIF",
        summary = "多张图片排序，逐帧合成 GIF",
        iconRes = TablerOutline.drawable.tabler_ic_stack_2_outline,
        accent = AccentPink,
    ),
    Tool(
        id = "edit_gif",
        title = "编辑 GIF",
        summary = "预览并调整帧、时长与画布",
        iconRes = TablerOutline.drawable.tabler_ic_edit_outline,
        accent = AccentViolet,
    ),
    Tool(
        id = "compress_gif",
        title = "GIF 压缩",
        summary = "降分辨率 / 抽帧 / 减色，压到目标大小",
        iconRes = TablerOutline.drawable.tabler_ic_arrows_minimize_outline,
        accent = AccentSky,
    ),
    Tool(
        id = "gif_to_video",
        title = "GIF 转视频",
        summary = "导出 MP4，方便发送和二次剪辑",
        iconRes = TablerOutline.drawable.tabler_ic_movie_outline,
        accent = AccentMint,
    ),
    Tool(
        id = "split_gif",
        title = "GIF 分解",
        summary = "把每一帧导出成图片",
        iconRes = TablerOutline.drawable.tabler_ic_layout_grid_outline,
        accent = AccentAmber,
    ),
    Tool(
        id = "crop_gif",
        title = "GIF 裁剪",
        summary = "裁掉多余边缘，保留主体",
        iconRes = TablerOutline.drawable.tabler_ic_crop_outline,
        accent = AccentCoral,
    ),
    Tool(
        id = "rotate_gif",
        title = "GIF 旋转",
        summary = "90° / 180° / 270° 旋转",
        iconRes = TablerOutline.drawable.tabler_ic_rotate_clockwise_outline,
        accent = AccentTeal,
    ),
    Tool(
        id = "reverse_gif",
        title = "GIF 倒放",
        summary = "反转播放顺序",
        iconRes = TablerOutline.drawable.tabler_ic_arrows_sort_outline,
        accent = AccentViolet,
    ),
    Tool(
        id = "play_gif",
        title = "GIF 播放",
        summary = "本地预览，逐帧查看",
        iconRes = TablerOutline.drawable.tabler_ic_player_play_outline,
        accent = AccentMint,
    ),
    Tool(
        id = "watermark_gif",
        title = "添加水印",
        summary = "叠加文字水印，位置和透明度可调",
        iconRes = TablerOutline.drawable.tabler_ic_writing_outline,
        accent = AccentPink,
    ),
    Tool(
        id = "live_to_gif",
        title = "实况照片转 GIF",
        summary = "读取安卓动态照片里的视频并转成 GIF",
        iconRes = TablerOutline.drawable.tabler_ic_live_photo_outline,
        accent = AccentCoral,
    ),
)

val allTools = videoTools + gifTools
