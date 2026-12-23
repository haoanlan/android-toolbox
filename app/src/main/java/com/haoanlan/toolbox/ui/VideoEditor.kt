package com.haoanlan.toolbox.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.haoanlan.toolbox.media.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class VideoMeta(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotation: Int,
) {
    val displayWidth: Int
        get() = if (rotation % 180 == 90) height else width
    val displayHeight: Int
        get() = if (rotation % 180 == 90) width else height
}

suspend fun loadVideoMeta(
    context: Context,
    picked: MediaFiles.PickedFile,
): VideoMeta = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, picked.uri)
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?: 0L
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull()
            ?: 0
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull()
            ?: 0
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull()
            ?: 0
        if (duration <= 0L || width <= 0 || height <= 0) {
            error("无法读取视频信息")
        }
        VideoMeta(duration, width, height, rotation)
    } finally {
        retriever.release()
    }
}

data class FramePoint(val timeMs: Long)

suspend fun loadFrameBitmap(
    context: Context,
    uri: Uri,
    timeMs: Long,
): Bitmap? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        retriever.getFrameAtTime(
            timeMs * 1000,
            MediaMetadataRetriever.OPTION_CLOSEST,
        ) ?: retriever.getFrameAtTime(
            timeMs * 1000,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
        )
    } finally {
        retriever.release()
    }
}

@Composable
private fun VideoPreviewPlayer(
    uri: Uri,
    playing: Boolean,
    onVideoView: (VideoView?) -> Unit,
    onDuration: (Long) -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playingNow by rememberUpdatedState(playing)
    val completedNow by rememberUpdatedState(onCompleted)
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                setOnPreparedListener { mediaPlayer ->
                    mediaPlayer.isLooping = false
                    if (mediaPlayer.duration > 0) {
                        onDuration(mediaPlayer.duration.toLong())
                    }
                    if (playingNow) start()
                }
                setOnCompletionListener { completedNow() }
                setVideoURI(uri)
                onVideoView(this)
            }
        },
        update = { view ->
            if (playing) {
                if (!view.isPlaying) view.start()
            } else if (view.isPlaying) {
                view.pause()
            }
        },
        modifier = modifier,
    )
}

@Composable
fun VideoPlayerBox(
    uri: Uri,
    playing: Boolean,
    onVideoView: (VideoView?) -> Unit,
    onDuration: (Long) -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(androidx.compose.ui.graphics.Color.Black),
    ) {
        VideoPreviewPlayer(
            uri = uri,
            playing = playing,
            onVideoView = onVideoView,
            onDuration = onDuration,
            onCompleted = onCompleted,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun Filmstrip(
    picked: MediaFiles.PickedFile?,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var frames by remember(picked?.uri) { mutableStateOf<List<ImageBitmap>>(emptyList()) }

    LaunchedEffect(picked?.uri) {
        frames = if (picked == null) {
            emptyList()
        } else {
            generateFilmstrip(context, picked, 8)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (frames.isEmpty()) {
            Box(Modifier.fillMaxSize())
        } else {
            frames.forEach { frame ->
                Image(
                    bitmap = frame,
                    contentDescription = null,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

@Composable
fun RangeFilmstrip(
    picked: MediaFiles.PickedFile?,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var frames by remember(picked?.uri) { mutableStateOf<List<ImageBitmap>>(emptyList()) }

    LaunchedEffect(picked?.uri) {
        frames = if (picked == null) emptyList() else generateFilmstrip(context, picked, 16)
    }

    val duration = durationMs.coerceAtLeast(1L)
    val startFraction = startMs.toFloat().div(duration).coerceIn(0f, 1f)
    val endFraction = endMs.toFloat().div(duration).coerceIn(0f, 1f)
    val accent = MaterialTheme.colorScheme.primary
    var widthPx by remember { mutableStateOf(0f) }
    val handleWidthPx = with(LocalDensity.current) { 24.dp.toPx() }

    val startNow by rememberUpdatedState(startMs)
    val endNow by rememberUpdatedState(endMs)
    val durationNow by rememberUpdatedState(duration)
    val onStartNow by rememberUpdatedState(onStartChange)
    val onEndNow by rememberUpdatedState(onEndChange)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(durationMs, widthPx) {
                var activeHandle = 0
                var baseStart = 0L
                var baseEnd = 0L
                var dragPx = 0f
                detectDragGestures(
                    onDragStart = { position ->
                        if (widthPx > 0f) {
                            val dur = durationNow.coerceAtLeast(1L)
                            val startX = startNow.toFloat() / dur * widthPx
                            val endX = endNow.toFloat() / dur * widthPx
                            val startDistance = abs(position.x - startX)
                            val endDistance = abs(position.x - endX)
                            val threshold = 32.dp.toPx()
                            activeHandle = when {
                                minOf(startDistance, endDistance) > threshold -> 0
                                startDistance <= endDistance -> 1
                                else -> 2
                            }
                            if (activeHandle != 0) {
                                baseStart = startNow
                                baseEnd = endNow
                                dragPx = 0f
                            }
                        }
                    },
                    onDrag = { change, drag ->
                        if (activeHandle != 0 && widthPx > 0f) {
                            change.consume()
                            dragPx += drag.x
                            val dur = durationNow.coerceAtLeast(1L)
                            val deltaMs = (dragPx / widthPx * dur).roundToLong()
                            val minGap = 100L.coerceAtMost(dur)
                            if (activeHandle == 1) {
                                val value = (baseStart + deltaMs)
                                    .coerceIn(0L, (baseEnd - minGap).coerceAtLeast(0L))
                                onStartNow(value)
                            } else {
                                val value = (baseEnd + deltaMs)
                                    .coerceIn((baseStart + minGap).coerceAtMost(dur), dur)
                                onEndNow(value)
                            }
                        }
                    },
                    onDragEnd = { activeHandle = 0 },
                    onDragCancel = { activeHandle = 0 },
                )
            },
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            if (frames.isEmpty()) {
                Box(Modifier.fillMaxSize())
            } else {
                frames.forEach { frame ->
                    Image(
                        bitmap = frame,
                        contentDescription = null,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }

        Canvas(Modifier.matchParentSize()) {
            val startX = size.width * startFraction
            val endX = size.width * endFraction
            val dim = Color.Black.copy(alpha = 0.55f)
            if (startX > 0f) {
                drawRect(dim, topLeft = Offset.Zero, size = Size(startX, size.height))
            }
            if (endX < size.width) {
                drawRect(
                    dim,
                    topLeft = Offset(endX, 0f),
                    size = Size(size.width - endX, size.height),
                )
            }
            if (endX > startX) {
                drawRect(
                    accent.copy(alpha = 0.12f),
                    topLeft = Offset(startX, 0f),
                    size = Size(endX - startX, size.height),
                )
                val stroke = 2.dp.toPx()
                drawRect(
                    color = accent,
                    topLeft = Offset(startX + stroke / 2f, stroke / 2f),
                    size = Size(
                        (endX - startX - stroke).coerceAtLeast(0f),
                        (size.height - stroke).coerceAtLeast(0f),
                    ),
                    style = Stroke(width = stroke),
                )
            }
        }

        val maxHandleX = (widthPx - handleWidthPx).coerceAtLeast(0f)
        val startHandleX = (startFraction * widthPx - handleWidthPx / 2f).coerceIn(0f, maxHandleX)
        val endHandleX = (endFraction * widthPx - handleWidthPx / 2f).coerceIn(0f, maxHandleX)
        RangeHandle(
            accent = accent,
            modifier = Modifier.offset { IntOffset(startHandleX.roundToInt(), 0) },
        )
        RangeHandle(
            accent = accent,
            modifier = Modifier.offset { IntOffset(endHandleX.roundToInt(), 0) },
        )
    }
}

@Composable
private fun RangeHandle(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(24.dp)
            .fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color.White.copy(alpha = 0.94f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
        }
    }
}

private suspend fun generateFilmstrip(
    context: Context,
    picked: MediaFiles.PickedFile,
    count: Int,
): List<ImageBitmap> = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, picked.uri)
        val duration = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?: 0L
        if (duration <= 0L) return@withContext emptyList()
        val frames = mutableListOf<ImageBitmap>()
        for (index in 0 until count) {
            val timeMs = duration * index / count
            val bitmap = retriever.getFrameAtTime(
                timeMs * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            ) ?: retriever.getFrameAtTime(
                timeMs * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST,
            ) ?: continue
            val targetHeight = 180
            val targetWidth = (bitmap.width * targetHeight / bitmap.height.coerceAtLeast(1))
                .coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
            if (scaled !== bitmap) bitmap.recycle()
            frames += scaled.asImageBitmap()
        }
        frames
    } finally {
        retriever.release()
    }
}

fun formatTime(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val tenthsTotal = safe / 100
    val minutes = tenthsTotal / 600
    val seconds = (tenthsTotal / 10) % 60
    val tenths = tenthsTotal % 10
    return "%02d:%02d.%d".format(minutes, seconds, tenths)
}

fun formatSeconds(ms: Long): String {
    return "%.1f".format(ms.coerceAtLeast(0L) / 1000.0)
}
