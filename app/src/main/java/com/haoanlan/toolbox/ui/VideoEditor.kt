package com.haoanlan.toolbox.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.haoanlan.toolbox.media.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import top.yukonga.miuix.kmp.theme.MiuixTheme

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

data class CropFrame(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

fun cropFrameFor(
    videoAspect: Float,
    targetAspect: Float,
    scale: Float,
    centerX: Float,
    centerY: Float,
): CropFrame {
    val safeVideo = videoAspect.takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
    val safeTarget = targetAspect.takeIf { it.isFinite() && it > 0f } ?: safeVideo
    val maxWidth: Float
    val maxHeight: Float
    if (safeVideo > safeTarget) {
        maxWidth = safeTarget / safeVideo
        maxHeight = 1f
    } else {
        maxWidth = 1f
        maxHeight = safeVideo / safeTarget
    }
    val s = scale.coerceIn(0.2f, 1f)
    val width = (maxWidth * s).coerceIn(0.01f, 1f)
    val height = (maxHeight * s).coerceIn(0.01f, 1f)
    val left = (centerX - width / 2f).coerceIn(0f, (1f - width).coerceAtLeast(0f))
    val top = (centerY - height / 2f).coerceIn(0f, (1f - height).coerceAtLeast(0f))
    return CropFrame(left, top, width, height)
}

@Composable
fun VideoPreviewBox(
    aspectRatio: Float,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 260.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val safeAspect = aspectRatio.takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val naturalHeight = maxWidth / safeAspect
        val boxModifier = if (naturalHeight > maxHeight) {
            Modifier.height(maxHeight).aspectRatio(safeAspect)
        } else {
            Modifier.fillMaxWidth().aspectRatio(safeAspect)
        }
        Box(
            modifier = boxModifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

@Composable
fun VideoPlayerBox(
    uri: Uri,
    playing: Boolean,
    onVideoView: (VideoView?) -> Unit,
    onDuration: (Long) -> Unit,
    onCompleted: () -> Unit,
    aspectRatio: Float,
    cropRatio: Float? = null,
    cropScale: Float = 1f,
    cropCenterX: Float = 0.5f,
    cropCenterY: Float = 0.5f,
    onCropChange: (Float, Float, Float) -> Unit = { _, _, _ -> },
    pausedFrame: ImageBitmap? = null,
    maxHeight: Dp = 260.dp,
    modifier: Modifier = Modifier,
) {
    VideoPreviewBox(aspectRatio = aspectRatio, modifier = modifier, maxHeight = maxHeight) {
        VideoPreviewPlayer(
            uri = uri,
            playing = playing,
            onVideoView = onVideoView,
            onDuration = onDuration,
            onCompleted = onCompleted,
            modifier = Modifier.fillMaxSize(),
        )
        if (!playing && pausedFrame != null) {
            Image(
                bitmap = pausedFrame,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
        if (cropRatio != null) {
            CropOverlay(
                videoAspect = aspectRatio,
                cropAspect = cropRatio,
                cropScale = cropScale,
                cropCenterX = cropCenterX,
                cropCenterY = cropCenterY,
                onCropChange = onCropChange,
            )
        }
    }
}

@Composable
fun CropOverlay(
    videoAspect: Float,
    cropAspect: Float,
    cropScale: Float,
    cropCenterX: Float,
    cropCenterY: Float,
    onCropChange: (Float, Float, Float) -> Unit,
) {
    val accent = MiuixTheme.colorScheme.primary
    val scaleNow by rememberUpdatedState(cropScale)
    val centerXNow by rememberUpdatedState(cropCenterX)
    val centerYNow by rememberUpdatedState(cropCenterY)
    val onChangeNow by rememberUpdatedState(onCropChange)
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(videoAspect, cropAspect) {
                var mode = 0
                var cornerIndex = 0
                var baseScale = 1f
                var baseCenterX = 0.5f
                var baseCenterY = 0.5f
                var baseFrame = CropFrame(0f, 0f, 1f, 1f)
                var startPt = Offset.Zero
                var oppositeX = 0.5f
                var oppositeY = 0.5f
                var maxFrame = CropFrame(0f, 0f, 1f, 1f)
                detectDragGestures(
                    onDragStart = { position ->
                        val frame = cropFrameFor(
                            videoAspect, cropAspect, scaleNow, centerXNow, centerYNow,
                        )
                        baseFrame = frame
                        baseScale = scaleNow
                        baseCenterX = centerXNow
                        baseCenterY = centerYNow
                        startPt = position
                        maxFrame = cropFrameFor(videoAspect, cropAspect, 1f, 0.5f, 0.5f)
                        val corners = listOf(
                            Offset(frame.left * size.width, frame.top * size.height),
                            Offset((frame.left + frame.width) * size.width, frame.top * size.height),
                            Offset(frame.left * size.width, (frame.top + frame.height) * size.height),
                            Offset(
                                (frame.left + frame.width) * size.width,
                                (frame.top + frame.height) * size.height,
                            ),
                        )
                        val threshold = 28.dp.toPx()
                        val hit = corners.indexOfFirst { corner ->
                            val dx = position.x - corner.x
                            val dy = position.y - corner.y
                            dx * dx + dy * dy <= threshold * threshold
                        }
                        val inside = position.x >= frame.left * size.width &&
                            position.x <= (frame.left + frame.width) * size.width &&
                            position.y >= frame.top * size.height &&
                            position.y <= (frame.top + frame.height) * size.height
                        if (hit >= 0) {
                            mode = 2
                            cornerIndex = hit
                            oppositeX = if (hit == 0 || hit == 2) {
                                frame.left + frame.width
                            } else {
                                frame.left
                            }
                            oppositeY = if (hit == 0 || hit == 1) {
                                frame.top + frame.height
                            } else {
                                frame.top
                            }
                        } else if (inside) {
                            mode = 1
                        } else {
                            mode = 0
                        }
                    },
                    onDrag = { change, _ ->
                        if (mode != 0 && size.width > 0 && size.height > 0) {
                            change.consume()
                            val nx = change.position.x / size.width
                            val ny = change.position.y / size.height
                            if (mode == 1) {
                                val dx = (change.position.x - startPt.x) / size.width
                                val dy = (change.position.y - startPt.y) / size.height
                                val halfW = baseFrame.width / 2f
                                val halfH = baseFrame.height / 2f
                                val newCx = (baseCenterX + dx).coerceIn(halfW, 1f - halfW)
                                val newCy = (baseCenterY + dy).coerceIn(halfH, 1f - halfH)
                                onChangeNow(baseScale, newCx, newCy)
                            } else {
                                val normAspect = (maxFrame.width / maxFrame.height)
                                    .coerceAtLeast(0.01f)
                                val signX = if (cornerIndex == 0 || cornerIndex == 2) -1f else 1f
                                val signY = if (cornerIndex == 0 || cornerIndex == 1) -1f else 1f
                                val vx = nx - oppositeX
                                val vy = ny - oppositeY
                                val denominator = 1f + 1f / (normAspect * normAspect)
                                val rawWidth = (vx * signX + vy * signY / normAspect) / denominator
                                val boundX = if (signX > 0f) 1f - oppositeX else oppositeX
                                val boundY = if (signY > 0f) 1f - oppositeY else oppositeY
                                val minWidth = maxFrame.width * 0.25f
                                val maxWidth = minOf(
                                    maxFrame.width,
                                    boundX,
                                    boundY * normAspect,
                                ).coerceAtLeast(minWidth)
                                val width = rawWidth.coerceIn(minWidth, maxWidth)
                                val height = width / normAspect
                                val newScale = (width / maxFrame.width).coerceIn(0.25f, 1f)
                                val newCx = (oppositeX + signX * width / 2f)
                                    .coerceIn(width / 2f, 1f - width / 2f)
                                val newCy = (oppositeY + signY * height / 2f)
                                    .coerceIn(height / 2f, 1f - height / 2f)
                                onChangeNow(newScale, newCx, newCy)
                            }
                        }
                    },
                    onDragEnd = { mode = 0 },
                    onDragCancel = { mode = 0 },
                )
            },
    ) {
        val frame = cropFrameFor(videoAspect, cropAspect, cropScale, cropCenterX, cropCenterY)
        val left = size.width * frame.left
        val top = size.height * frame.top
        val right = size.width * (frame.left + frame.width)
        val bottom = size.height * (frame.top + frame.height)
        val dim = Color.Black.copy(alpha = 0.55f)

        if (left > 0f) drawRect(dim, topLeft = Offset.Zero, size = Size(left, size.height))
        if (right < size.width) {
            drawRect(dim, topLeft = Offset(right, 0f), size = Size(size.width - right, size.height))
        }
        if (top > 0f) drawRect(dim, topLeft = Offset(left, 0f), size = Size(right - left, top))
        if (bottom < size.height) {
            drawRect(dim, topLeft = Offset(left, bottom), size = Size(right - left, size.height - bottom))
        }

        val stroke = 1.5.dp.toPx()
        drawRect(
            color = accent,
            topLeft = Offset(left + stroke / 2f, top + stroke / 2f),
            size = Size(
                (right - left - stroke).coerceAtLeast(0f),
                (bottom - top - stroke).coerceAtLeast(0f),
            ),
            style = Stroke(width = stroke),
        )

        val mark = 16.dp.toPx()
        val markStroke = 2.5.dp.toPx()
        fun cornerMark(x: Float, y: Float, horizontal: Float, vertical: Float) {
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(x, y),
                end = Offset(x + horizontal * mark, y),
                strokeWidth = markStroke + 2.dp.toPx(),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(x, y),
                end = Offset(x, y + vertical * mark),
                strokeWidth = markStroke + 2.dp.toPx(),
            )
            drawLine(
                color = accent,
                start = Offset(x, y),
                end = Offset(x + horizontal * mark, y),
                strokeWidth = markStroke,
            )
            drawLine(
                color = accent,
                start = Offset(x, y),
                end = Offset(x, y + vertical * mark),
                strokeWidth = markStroke,
            )
        }
        cornerMark(left, top, 1f, 1f)
        cornerMark(right, top, -1f, 1f)
        cornerMark(left, bottom, 1f, -1f)
        cornerMark(right, bottom, -1f, -1f)
    }
}

@Composable
fun ScrubFilmstrip(
    frames: List<ImageBitmap>,
    durationMs: Long,
    positionMs: Long,
    onPositionChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = durationMs.coerceAtLeast(1L)
    val fraction = positionMs.coerceIn(0L, duration).toFloat() / duration
    val durationNow by rememberUpdatedState(duration)
    val onPositionNow by rememberUpdatedState(onPositionChange)
    val accent = MiuixTheme.colorScheme.primary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(
                color = MiuixTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
            )
            .pointerInput(durationMs) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val totalWidth = size.width.toFloat().coerceAtLeast(1f)
                    fun msAt(x: Float): Long {
                        val f = (x / totalWidth).coerceIn(0f, 1f)
                        return (f * durationNow).roundToLong()
                            .coerceIn(0L, (durationNow - 1L).coerceAtLeast(0L))
                    }
                    down.consume()
                    onPositionNow(msAt(down.position.x))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        onPositionNow(msAt(change.position.x))
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(16.dp)),
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                if (frames.isEmpty()) {
                    Box(Modifier.fillMaxSize())
                } else {
                    frames.forEach { frame ->
                        Image(
                            bitmap = frame,
                            contentDescription = null,
                            modifier = Modifier
                                .weight(1.001f)
                                .fillMaxHeight(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
            Canvas(Modifier.matchParentSize().clip(RoundedCornerShape(16.dp))) {
                val x = size.width * fraction.coerceIn(0f, 1f)
                drawLine(
                    color = Color.Black.copy(alpha = 0.28f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 4.dp.toPx(),
                )
                drawLine(
                    color = Color.White,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(x, 7.dp.toPx()),
                )
                drawCircle(
                    color = accent,
                    radius = 1.8.dp.toPx(),
                    center = Offset(x, 7.dp.toPx()),
                )
            }
        }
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
            .background(MiuixTheme.colorScheme.surfaceContainer),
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
    frames: List<ImageBitmap>,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    positionMs: Long,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    onPositionChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = durationMs.coerceAtLeast(1L)
    val startFraction = startMs.toFloat().div(duration).coerceIn(0f, 1f)
    val endFraction = endMs.toFloat().div(duration).coerceIn(0f, 1f)
    val clampedPosition = positionMs.coerceIn(
        minOf(startMs, endMs),
        maxOf(startMs, endMs),
    )
    val positionFraction = clampedPosition.toFloat().div(duration).coerceIn(0f, 1f)
    val accent = Color(0xFFFF9F0A)

    val startNow by rememberUpdatedState(startMs)
    val endNow by rememberUpdatedState(endMs)
    val durationNow by rememberUpdatedState(duration)
    val onStartNow by rememberUpdatedState(onStartChange)
    val onEndNow by rememberUpdatedState(onEndChange)
    val onPositionNow by rememberUpdatedState(onPositionChange)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .pointerInput(durationMs) {
                val insetPx = 6.dp.toPx()
                val contentWidthPx = (size.width.toFloat() - insetPx * 2f).coerceAtLeast(1f)
                val edgeSnapPx = 18.dp.toPx()
                var activeHandle = 0
                var baseStart = 0L
                var baseEnd = 0L
                var dragPx = 0f
                detectDragGestures(
                    onDragStart = { position ->
                        val dur = durationNow.coerceAtLeast(1L)
                        val localX = position.x - insetPx
                        val startX = startNow.toFloat() / dur * contentWidthPx
                        val endX = endNow.toFloat() / dur * contentWidthPx
                        val startDistance = abs(localX - startX)
                        val endDistance = abs(localX - endX)
                        val threshold = 30.dp.toPx()
                        val nearest = minOf(startDistance, endDistance)
                        val insideSelection = localX >= startX && localX <= endX
                        activeHandle = when {
                            nearest <= threshold && startDistance <= endDistance -> 1
                            nearest <= threshold -> 2
                            insideSelection -> 3
                            else -> 0
                        }
                        if (activeHandle == 1 || activeHandle == 2) {
                            baseStart = startNow
                            baseEnd = endNow
                            dragPx = 0f
                        } else if (activeHandle == 3) {
                            val picked = localX.coerceIn(startX, endX)
                            onPositionNow(
                                ((picked / contentWidthPx) * dur).roundToLong()
                                    .coerceIn(0L, (dur - 1).coerceAtLeast(0L)),
                            )
                        }
                    },
                    onDrag = { change, drag ->
                        if (activeHandle != 0) {
                            change.consume()
                            val dur = durationNow.coerceAtLeast(1L)
                            val localX = change.position.x - insetPx
                            when (activeHandle) {
                                1, 2 -> {
                                    dragPx += drag.x
                                    val deltaMs = (dragPx / contentWidthPx * dur).roundToLong()
                                    val minGap = 100L.coerceAtMost(dur)
                                    if (activeHandle == 1) {
                                        val value = if (localX <= edgeSnapPx) {
                                            0L
                                        } else {
                                            (baseStart + deltaMs)
                                                .coerceIn(0L, (baseEnd - minGap).coerceAtLeast(0L))
                                        }
                                        onStartNow(value)
                                    } else {
                                        val value = if (localX >= contentWidthPx - edgeSnapPx) {
                                            dur
                                        } else {
                                            (baseEnd + deltaMs)
                                                .coerceIn((baseStart + minGap).coerceAtMost(dur), dur)
                                        }
                                        onEndNow(value)
                                    }
                                }
                                else -> {
                                    val startX = startNow.toFloat() / dur * contentWidthPx
                                    val endX = endNow.toFloat() / dur * contentWidthPx
                                    val picked = localX.coerceIn(startX, endX)
                                    onPositionNow(
                                        ((picked / contentWidthPx) * dur).roundToLong()
                                            .coerceIn(0L, (dur - 1).coerceAtLeast(0L)),
                                    )
                                }
                            }
                        }
                    },
                    onDragEnd = { activeHandle = 0 },
                    onDragCancel = { activeHandle = 0 },
                )
            },
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat()
        val gutterPx = with(LocalDensity.current) { 6.dp.toPx() }
        val handlePx = with(LocalDensity.current) { 10.dp.toPx() }
        val contentWidthPx = (totalWidthPx - gutterPx * 2f).coerceAtLeast(1f)

        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    if (frames.isEmpty()) {
                        Box(Modifier.fillMaxSize())
                    } else {
                        frames.forEach { frame ->
                            Image(
                                bitmap = frame,
                                contentDescription = null,
                                modifier = Modifier
                                    .weight(1.001f)
                                    .fillMaxHeight(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(16.dp)),
            ) {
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
                    val stroke = 2.5.dp.toPx()
                    val corner = (16.dp.toPx() - stroke / 2f).coerceAtLeast(0f)
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(startX + stroke / 2f, stroke / 2f),
                        size = Size(
                            (endX - startX - stroke).coerceAtLeast(0f),
                            (size.height - stroke).coerceAtLeast(0f),
                        ),
                        cornerRadius = CornerRadius(corner, corner),
                        style = Stroke(width = stroke),
                    )
                }
                val playheadX = size.width * positionFraction
                drawLine(
                    color = Color.Black.copy(alpha = 0.28f),
                    start = Offset(playheadX, 0f),
                    end = Offset(playheadX, size.height),
                    strokeWidth = 4.dp.toPx(),
                )
                drawLine(
                    color = Color.White,
                    start = Offset(playheadX, 0f),
                    end = Offset(playheadX, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(playheadX, 7.dp.toPx()),
                )
                drawCircle(
                    color = accent,
                    radius = 1.8.dp.toPx(),
                    center = Offset(playheadX, 7.dp.toPx()),
                )
            }
        }

        val startEdgePx = gutterPx + startFraction.coerceIn(0f, 1f) * contentWidthPx
        val endEdgePx = gutterPx + endFraction.coerceIn(0f, 1f) * contentWidthPx
        val strokePx = with(LocalDensity.current) { 2.5.dp.toPx() }
        val startHandleX = startEdgePx + strokePx / 2f - handlePx / 2f
        val endHandleX = endEdgePx - strokePx / 2f - handlePx / 2f
        RangeHandle(
            modifier = Modifier.offset { IntOffset(startHandleX.roundToInt(), 0) },
        )
        RangeHandle(
            modifier = Modifier.offset { IntOffset(endHandleX.roundToInt(), 0) },
        )
    }
}

@Composable
private fun RangeHandle(
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier = modifier
            .width(10.dp)
            .fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(46.dp)
                .shadow(2.dp, shape, clip = false)
                .clip(shape)
                .background(Color(0xFFFF9F0A)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(1.5.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Color.White.copy(alpha = 0.92f)),
            )
        }
    }
}


internal suspend fun generateFilmstrip(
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

fun android.widget.VideoView.seekFrame(ms: Long) {
    seekTo(ms.coerceAtLeast(0L).toInt())
}

fun formatTime(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val tenthsTotal = safe / 100
    val minutes = tenthsTotal / 600
    val seconds = (tenthsTotal / 10) % 60
    val tenths = tenthsTotal % 10
    return "%02d:%02d.%d".format(minutes, seconds, tenths)
}

fun formatTimeMs(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val millis = safe % 1000
    return "%02d:%02d.%03d".format(minutes, seconds, millis)
}

fun formatSeconds(ms: Long): String {
    return "%.1f".format(ms.coerceAtLeast(0L) / 1000.0)
}
