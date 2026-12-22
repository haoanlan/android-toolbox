package com.haoanlan.toolbox.ui

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.using
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.tabler.outline.R as TablerOutline
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.media.DouyinDownloader
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun DouyinDownloadScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var link by rememberSaveable { mutableStateOf("") }
    var parsing by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var result by remember { mutableStateOf<UiResult?>(null) }
    var media by remember { mutableStateOf<DouyinDownloader.Media?>(null) }
    var playing by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf(0) }
    var showInput by rememberSaveable { mutableStateOf(true) }
    val busy = parsing || downloading

    fun startDownload(
        statusText: String,
        block: suspend (onProgress: (Float) -> Unit) -> DouyinDownloader.Saved,
    ) {
        if (busy) return
        downloading = true
        result = null
        status = statusText
        progress = 0f
        scope.launch {
            try {
                val saved = block { value ->
                    mainHandler.post { progress = value.coerceIn(0f, 1f) }
                }
                result = when {
                    saved.video -> UiResult("已保存到 视频/工具箱：${saved.names.first()}", false)
                    saved.names.size > 1 -> UiResult(
                        "已保存到 相册/工具箱：${saved.names.first()} 等 ${saved.names.size} 张",
                        false,
                    )
                    else -> UiResult("已保存到 相册/工具箱：${saved.names.first()}", false)
                }
            } catch (t: Throwable) {
                result = UiResult("下载失败：${t.describe()}", true)
            } finally {
                downloading = false
                status = null
                progress = null
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        FeatureColumn(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = showInput,
                transitionSpec = {
                    (fadeIn(tween(240)) + expandVertically(tween(300), expandFrom = Alignment.Top)) togetherWith
                        (fadeOut(tween(160)) + shrinkVertically(tween(260), shrinkTowards = Alignment.Top)) using
                        SizeTransform(clip = false)
                },
                label = "douyinInputArea",
            ) { inputVisible ->
                if (inputVisible) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "先解析，确认预览后再下载。支持无水印视频和图集，图集可下载当前一张或全部。",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = link,
                            onValueChange = { value ->
                                link = value
                                media = null
                                playing = false
                                selectedImage = 0
                                if (result != null) result = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("抖音分享链接") },
                            placeholder = { Text("粘贴复制好的分享链接") },
                            minLines = 2,
                            maxLines = 4,
                            enabled = !busy,
                            shape = RoundedCornerShape(20.dp),
                        )
                        PrimaryActionButton(
                            text = "解析",
                            enabled = link.isNotBlank() && !busy,
                            busy = parsing,
                            onClick = {
                                if (!busy) {
                                    val input = link
                                    scope.launch {
                                        parsing = true
                                        result = null
                                        media = null
                                        playing = false
                                        selectedImage = 0
                                        status = "正在解析分享链接…"
                                        progress = null
                                        try {
                                            media = DouyinDownloader.parse(input)
                                            showInput = false
                                        } catch (t: Throwable) {
                                            result = UiResult("解析失败：${t.describe()}", true)
                                        } finally {
                                            parsing = false
                                            status = null
                                            progress = null
                                        }
                                    }
                                }
                            },
                        )
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(TablerOutline.drawable.tabler_ic_check_outline),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "已解析",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    showInput = true
                                    media = null
                                    playing = false
                                    selectedImage = 0
                                    result = null
                                },
                            ) {
                                Text("重新解析", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            val current = media
            if (current != null) {
                DouyinPreview(
                    media = current,
                    selectedImage = selectedImage,
                    onSelectImage = { selectedImage = it },
                    playing = playing,
                    onTogglePlay = { playing = !playing },
                    onPlaybackEnded = { playing = false },
                )
                if (current.imageUrls.isNotEmpty()) {
                    if (current.imageUrls.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    startDownload("正在下载当前图片…") { report ->
                                        DouyinDownloader.downloadImageAt(
                                            context,
                                            current,
                                            selectedImage,
                                            report,
                                        )
                                    }
                                },
                                enabled = !busy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text("下载当前", fontSize = 13.sp)
                            }
                            Button(
                                onClick = {
                                    startDownload("正在下载 ${current.imageUrls.size} 张图片…") { report ->
                                        DouyinDownloader.download(context, current, report)
                                    }
                                },
                                enabled = !busy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text("下载全部 (${current.imageUrls.size})", fontSize = 13.sp)
                            }
                        }
                    } else {
                        PrimaryActionButton(
                            text = "下载图片",
                            enabled = !busy,
                            busy = downloading,
                            onClick = {
                                startDownload("正在下载图片…") { report ->
                                    DouyinDownloader.downloadImageAt(context, current, 0, report)
                                }
                            },
                        )
                    }
                } else {
                    PrimaryActionButton(
                        text = "下载视频",
                        enabled = !busy,
                        busy = downloading,
                        onClick = {
                            startDownload("正在下载视频…") { report ->
                                DouyinDownloader.download(context, current, report)
                            }
                        },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = status != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            enter = slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(140)),
        ) {
            val value = progress
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                shadowElevation = 18.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 12.dp, bottom = 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = status ?: "处理中",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (value != null) {
                            Text(
                                text = "${(value * 100).roundToInt().coerceIn(0, 100)}%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (value != null) {
                        LinearProgressIndicator(
                            progress = { value.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
            }
        }
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

@Composable
private fun DouyinPreview(
    media: DouyinDownloader.Media,
    selectedImage: Int,
    onSelectImage: (Int) -> Unit,
    playing: Boolean,
    onTogglePlay: () -> Unit,
    onPlaybackEnded: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = media.title.ifBlank { "抖音作品" },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = media.author.ifBlank { "未知作者" },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (media.imageUrls.isNotEmpty()) {
                    Text(
                        text = "图集 ${media.imageUrls.size} 张",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    media.qualityLabel?.let { label ->
                        Text(
                            text = "视频 · $label",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (media.imageUrls.isNotEmpty()) {
                val selectedUrl = media.imageUrls.getOrNull(selectedImage)
                if (selectedUrl != null) {
                    RemoteImage(
                        url = selectedUrl,
                        maxSide = 1200,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(18.dp)),
                        contentScale = ContentScale.Fit,
                        showLoading = true,
                    )
                }
                if (media.imageUrls.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(media.imageUrls) { index, url ->
                            val selected = index == selectedImage
                            Surface(
                                onClick = { onSelectImage(index) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                            ) {
                                RemoteImage(
                                    url = url,
                                    maxSide = 180,
                                    modifier = Modifier
                                        .width(52.dp)
                                        .height(70.dp)
                                        .clip(RoundedCornerShape(11.dp)),
                                    contentScale = ContentScale.Crop,
                                    showLoading = false,
                                )
                            }
                        }
                    }
                    Text(
                        text = "${selectedImage + 1} / ${media.imageUrls.size}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val previewUrl = media.previewVideoUrl ?: media.videoUrl
                if (previewUrl != null) {
                    key(media.awemeId) {
                        VideoPlayerBox(
                            uri = Uri.parse(previewUrl),
                            playing = playing,
                            onVideoView = {},
                            onDuration = {},
                            onCompleted = onPlaybackEnded,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onTogglePlay) {
                            Image(
                                painter = painterResource(
                                    if (playing) {
                                        TablerOutline.drawable.tabler_ic_player_pause_outline
                                    } else {
                                        TablerOutline.drawable.tabler_ic_player_play_outline
                                    },
                                ),
                                contentDescription = if (playing) "暂停" else "播放",
                                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Text(
                            text = if (playing) "正在预览" else "点击播放预览",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteImage(
    url: String,
    maxSide: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    showLoading: Boolean = false,
) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = DouyinDownloader.loadImage(url, maxSide)?.asImageBitmap()
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        } else if (showLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
            )
        }
    }
}
