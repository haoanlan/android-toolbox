package com.haoanlan.toolbox.ui

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.VideoView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.onSizeChanged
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.delay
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

    FeatureColumn(modifier = modifier) {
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
                                    try {
                                        media = DouyinDownloader.parse(input)
                                        showInput = false
                                    } catch (t: Throwable) {
                                        result = UiResult("解析失败：${t.describe()}", true)
                                    } finally {
                                        parsing = false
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

            AnimatedVisibility(
                visible = status != null,
                enter = fadeIn(tween(160)) + expandVertically(tween(220), expandFrom = Alignment.Top),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(180), shrinkTowards = Alignment.Top),
            ) {
                DownloadProgressCard(
                    statusText = status.orEmpty(),
                    progress = progress,
                )
            }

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
    ResultDialog(result = result, onDismiss = { result = null })
}

@Composable
private fun DownloadProgressCard(
    statusText: String,
    progress: Float?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (progress != null) {
                    Text(
                        text = "${(progress * 100).roundToInt().coerceIn(0, 100)}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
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
                    var videoView by remember(media.awemeId) { mutableStateOf<VideoView?>(null) }
                    var duration by remember(media.awemeId) { mutableStateOf(0L) }
                    var position by remember(media.awemeId) { mutableStateOf(0L) }
                    var scrubbing by remember(media.awemeId) { mutableStateOf<Long?>(null) }
                    var resumeAfterScrub by remember(media.awemeId) { mutableStateOf(false) }
                    var lastSeekAt by remember(media.awemeId) { mutableStateOf(0L) }
                    LaunchedEffect(playing, videoView) {
                        while (playing) {
                            val player = videoView
                            if (player != null) {
                                val total = player.duration
                                if (total > 0) duration = total.toLong()
                                position = player.currentPosition.toLong().coerceIn(0L, duration)
                            }
                            delay(100)
                        }
                    }
                    key(media.awemeId) {
                        VideoPlayerBox(
                            uri = Uri.parse(previewUrl),
                            playing = playing,
                            onVideoView = { player -> videoView = player },
                            onDuration = { ms -> if (ms > 0L) duration = ms },
                            onCompleted = {
                                onPlaybackEnded()
                                scrubbing = null
                                if (duration > 0L) position = duration
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    val maxDuration = maxOf(duration, 1L)
                    val shown = (scrubbing ?: position).coerceIn(0L, maxDuration)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (!playing && duration > 0L && position >= duration - 80L) {
                                    position = 0L
                                    videoView?.seekTo(0)
                                }
                                onTogglePlay()
                            },
                        ) {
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
                            text = formatClock(shown),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PreviewSeekBar(
                            value = shown,
                            duration = duration,
                            onScrubStart = {
                                if (playing) {
                                    resumeAfterScrub = true
                                    onTogglePlay()
                                }
                                lastSeekAt = 0L
                            },
                            onScrub = { ms ->
                                scrubbing = ms
                                position = ms
                                val now = SystemClock.uptimeMillis()
                                if (now - lastSeekAt >= 80L) {
                                    lastSeekAt = now
                                    videoView?.seekTo(ms.toInt())
                                }
                            },
                            onScrubEnd = {
                                val target = (scrubbing ?: position).coerceIn(0L, maxDuration)
                                scrubbing = null
                                position = target
                                videoView?.seekTo(target.toInt())
                                if (resumeAfterScrub) {
                                    resumeAfterScrub = false
                                    onTogglePlay()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp),
                        )
                        Text(
                            text = formatClock(duration),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewSeekBar(
    value: Long,
    duration: Long,
    onScrubStart: () -> Unit,
    onScrub: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val innerColor = MaterialTheme.colorScheme.surface
    val fraction = if (duration > 0L) {
        (value.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Canvas(
        modifier = modifier
            .height(40.dp)
            .pointerInput(duration) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val totalWidth = size.width.toFloat().coerceAtLeast(1f)
                    fun msAt(x: Float): Long {
                        val fractionAt = (x / totalWidth).coerceIn(0f, 1f)
                        return (fractionAt * duration).toLong().coerceIn(0L, duration)
                    }
                    down.consume()
                    onScrubStart()
                    onScrub(msAt(down.position.x))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        onScrub(msAt(change.position.x))
                    }
                    onScrubEnd()
                }
            },
    ) {
        val cy = size.height / 2f
        val trackHeight = 4.dp.toPx()
        val radius = trackHeight / 2f
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, cy - radius),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius),
        )
        val progressWidth = size.width * fraction
        if (progressWidth > 0f) {
            drawRoundRect(
                color = primary,
                topLeft = Offset(0f, cy - radius),
                size = Size(progressWidth, trackHeight),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
        val thumbRadius = 6.dp.toPx()
        val cx = (size.width * fraction).coerceIn(
            thumbRadius,
            (size.width - thumbRadius).coerceAtLeast(thumbRadius),
        )
        drawCircle(color = primary, radius = thumbRadius, center = Offset(cx, cy))
        drawCircle(color = innerColor, radius = thumbRadius * 0.42f, center = Offset(cx, cy))
    }
}

private fun formatClock(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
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
