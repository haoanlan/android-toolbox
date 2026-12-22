package com.haoanlan.toolbox.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.haoanlan.toolbox.media.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
