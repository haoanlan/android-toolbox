package com.haoanlan.toolbox.ui

import android.content.Context
import android.graphics.Bitmap as AndroidBitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.ImageView
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.composables.icons.tabler.outline.R as TablerOutline
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.media.FFmpegRunner
import com.haoanlan.toolbox.media.Gifsicle
import com.haoanlan.toolbox.media.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.window.WindowBottomSheet

private const val MIN_RANGE_MS = 100L
private const val TIME_STEP_MS = 100L

private data class GifRatio(
    val key: String,
    val label: String,
    val ratio: Float?,
)

private val gifRatios = listOf(
    GifRatio("默认", "默认", null),
    GifRatio("1:1", "1:1", 1f),
    GifRatio("3:2", "3:2", 1.5f),
    GifRatio("2:3", "2:3", 2f / 3f),
    GifRatio("4:3", "4:3", 4f / 3f),
)

private fun even(value: Int): Int = (value / 2) * 2

private fun ensureGifName(raw: String): String {
    val cleaned = raw.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val withExt = if (cleaned.endsWith(".gif", ignoreCase = true)) cleaned else "$cleaned.gif"
    return withExt.ifBlank { "toolbox.gif" }
}

@Composable
fun VideoToGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
    replaceToken: Int = 0,
    onPickedStateChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var meta by remember { mutableStateOf<VideoMeta?>(null) }
    var filmstripFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var previewRetriever by remember { mutableStateOf<MediaMetadataRetriever?>(null) }
    var pausedFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    val previewMutex = remember { Mutex() }
    var startMs by remember { mutableStateOf(0L) }
    var endMs by remember { mutableStateOf(0L) }
    var positionMs by remember { mutableStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var ratioKey by rememberSaveable { mutableStateOf("默认") }
    var cropScale by rememberSaveable { mutableStateOf(1f) }
    var cropCenterX by rememberSaveable { mutableStateOf(0.5f) }
    var cropCenterY by rememberSaveable { mutableStateOf(0.5f) }
    var filename by rememberSaveable { mutableStateOf("") }
    var percent by rememberSaveable { mutableIntStateOf(50) }
    var fps by rememberSaveable { mutableIntStateOf(10) }
    var showSheet by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableStateOf<Float?>(null) }
    var result by remember { mutableStateOf<UiResult?>(null) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            meta = null
            filmstripFrames = emptyList()
            startMs = 0L
            endMs = 0L
            positionMs = 0L
            playing = false
            videoView = null
            tabIndex = 0
            ratioKey = "默认"
            cropScale = 1f
            cropCenterX = 0.5f
            cropCenterY = 0.5f
            filename = ""
            percent = 50
            fps = 10
            showSheet = false
            result = null
        }
    }

    LaunchedEffect(replaceToken) {
        if (replaceToken > 0) picker.launch(arrayOf("video/*"))
    }

    LaunchedEffect(picked != null) {
        onPickedStateChange(picked != null)
    }

    LaunchedEffect(picked?.uri) {
        val file = picked ?: run {
            filmstripFrames = emptyList()
            return@LaunchedEffect
        }
        filmstripFrames = emptyList()
        try {
            val info = loadVideoMeta(context, file)
            meta = info
            startMs = 0L
            endMs = info.durationMs
            positionMs = 0L
            cropScale = 1f
            cropCenterX = 0.5f
            cropCenterY = 0.5f
            filename = MediaFiles.baseName(file.name)
        } catch (t: Throwable) {
            result = UiResult("读取视频失败：${t.describe()}", true)
        }
        filmstripFrames = runCatching { generateFilmstrip(context, file, 8) }.getOrDefault(emptyList())
    }

    DisposableEffect(Unit) {
        onDispose {
            previewRetriever?.release()
            previewRetriever = null
        }
    }

    LaunchedEffect(picked?.uri) {
        previewRetriever?.release()
        previewRetriever = null
        pausedFrame = null
        val file = picked ?: return@LaunchedEffect
        previewRetriever = withContext(Dispatchers.IO) {
            runCatching {
                MediaMetadataRetriever().apply { setDataSource(context, file.uri) }
            }.getOrNull()
        }
    }

    LaunchedEffect(playing, positionMs, picked?.uri, previewRetriever, meta?.durationMs) {
        if (playing) return@LaunchedEffect
        val retriever = previewRetriever ?: return@LaunchedEffect
        val total = (meta?.durationMs ?: positionMs).coerceAtLeast(1L)
        val safe = positionMs.coerceIn(0L, (total - 1L).coerceAtLeast(0L))
        val bitmap = withContext(Dispatchers.IO) {
            previewMutex.withLock {
                runCatching {
                    retriever.getFrameAtTime(
                        safe * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                    )
                }.getOrNull()
            }
        }
        if (bitmap != null) pausedFrame = bitmap.asImageBitmap()
    }

    LaunchedEffect(positionMs, playing, videoView) {
        if (!playing) videoView?.seekFrame(positionMs)
    }

    LaunchedEffect(playing) {
        var initializing = true
        var initTicks = 0
        while (playing) {
            videoView?.let { view ->
                if (view.isPlaying) {
                    val pos = view.currentPosition.toLong()
                    if (initializing) {
                        if (pos in startMs until endMs) {
                            initializing = false
                            positionMs = pos
                        } else {
                            initTicks += 1
                            positionMs = startMs
                            if (initTicks >= 8) initializing = false
                        }
                    } else if (pos >= endMs) {
                        view.pause()
                        view.seekFrame(endMs)
                        positionMs = endMs
                        playing = false
                    } else if (pos >= startMs) {
                        positionMs = pos
                    } else {
                        positionMs = startMs
                    }
                }
            }
            delay(50)
        }
    }

    val info = meta
    val ratio = gifRatios.firstOrNull { it.key == ratioKey }?.ratio

    val pickedFile = picked

    Column(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val previewMaxHeight = (maxHeight - 268.dp).coerceAtLeast(120.dp)
            val panelHeight = 112.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (pickedFile == null) {
                    PickFileCard(
                        title = "选择视频文件",
                        subtitle = "",
                        fileName = null,
                        onClick = { picker.launch(arrayOf("video/*")) },
                    )
                }

                if (pickedFile != null && info != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewMaxHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        key(pickedFile.uri) {
                            VideoPlayerBox(
                                uri = pickedFile.uri,
                                playing = playing,
                                onVideoView = { videoView = it },
                                onDuration = { videoView?.seekFrame(positionMs) },
                                onCompleted = {
                                    playing = false
                                    positionMs = endMs
                                },
                                aspectRatio = info.displayWidth.toFloat() / info.displayHeight.toFloat(),
                                cropRatio = ratio,
                                cropScale = cropScale,
                                cropCenterX = cropCenterX,
                                cropCenterY = cropCenterY,
                                onCropChange = { scale, centerX, centerY ->
                                    cropScale = scale
                                    cropCenterX = centerX
                                    cropCenterY = centerY
                                },
                                pausedFrame = pausedFrame,
                                maxHeight = previewMaxHeight,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    val totalMs = info.durationMs
                    val updateStart: (Long) -> Unit = { requested ->
                        val maxStart = (endMs - MIN_RANGE_MS).coerceAtLeast(0L)
                        val next = requested.coerceIn(0L, maxStart)
                        startMs = next
                        playing = false
                        positionMs = next
                        videoView?.seekFrame(next)
                    }
                    val updateEnd: (Long) -> Unit = { requested ->
                        val minEnd = (startMs + MIN_RANGE_MS).coerceAtMost(totalMs)
                        val next = requested.coerceIn(minEnd, totalMs)
                        endMs = next
                        playing = false
                        positionMs = next
                        videoView?.seekFrame(next)
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MiuixTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GifTabButton(
                                label = "时长",
                                selected = tabIndex == 0,
                                onClick = { tabIndex = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp),
                            )
                            GifTabButton(
                                label = "比例",
                                selected = tabIndex == 1,
                                onClick = { tabIndex = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(panelHeight),
                    ) {
                        if (tabIndex == 0) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(18.dp),
                                color = MiuixTheme.colorScheme.surfaceContainer,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(30.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            onClick = {
                                                if (playing) {
                                                    playing = false
                                                } else {
                                                    positionMs = startMs
                                                    videoView?.seekFrame(startMs)
                                                    scope.launch {
                                                        delay(100)
                                                        playing = true
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = MiuixTheme.colorScheme.primary,
                                            contentColor = MiuixTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center,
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
                                                    colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onPrimary),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = formatTimeMs(positionMs),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Spacer(Modifier.weight(1f))
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MiuixTheme.colorScheme.tertiaryContainer,
                                            contentColor = MiuixTheme.colorScheme.onTertiaryContainer,
                                        ) {
                                            Text(
                                                text = "${formatSeconds(endMs - startMs)} s",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    RangeFilmstrip(
                                        frames = filmstripFrames,
                                        durationMs = totalMs,
                                        startMs = startMs,
                                        endMs = endMs,
                                        positionMs = positionMs,
                                        onStartChange = updateStart,
                                        onEndChange = updateEnd,
                                        onPositionChange = { value ->
                                            playing = false
                                            positionMs = value
                                            videoView?.seekFrame(value)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                AspectRatioRow(
                                    selectedKey = ratioKey,
                                    onSelect = { newKey ->
                                        if (newKey != ratioKey) {
                                            ratioKey = newKey
                                            cropScale = 1f
                                            cropCenterX = 0.5f
                                            cropCenterY = 0.5f
                                        }
                                    },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TimeAdjustCard(
                            label = "开始",
                            valueMs = startMs,
                            onDecrease = { updateStart(startMs - TIME_STEP_MS) },
                            onIncrease = { updateStart(startMs + TIME_STEP_MS) },
                            modifier = Modifier.weight(1f),
                        )
                        TimeAdjustCard(
                            label = "结束",
                            valueMs = endMs,
                            onDecrease = { updateEnd(endMs - TIME_STEP_MS) },
                            onIncrease = { updateEnd(endMs + TIME_STEP_MS) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else if (picked != null) {
                    Text(
                        text = "正在读取视频信息…",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        if (pickedFile != null && info != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MiuixTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 14.dp),
            ) {
                PrimaryActionButton(
                    text = "下一步",
                    enabled = endMs > startMs,
                    busy = false,
                    onClick = {
                        playing = false
                        showSheet = true
                    },
                )
            }
        }
    }

    // 不用 if (showSheet) 包住，否则点击空白关闭时整棵弹窗直接离开组合，退出动画没了
    if (picked != null && info != null) {
        val cropFrame = ratio?.let {
            cropFrameFor(
                info.displayWidth.toFloat() / info.displayHeight.toFloat(),
                it,
                cropScale,
                cropCenterX,
                cropCenterY,
            )
        }
        val cropW = cropFrame?.let {
            even((info.displayWidth * it.width).roundToInt()).coerceAtLeast(2)
        }
        val cropH = cropFrame?.let {
            even((info.displayHeight * it.height).roundToInt()).coerceAtLeast(2)
        }
        val cropX = cropFrame?.let {
            even((info.displayWidth * it.left).roundToInt())
                .coerceIn(0, (info.displayWidth - (cropW ?: info.displayWidth)).coerceAtLeast(0))
        }
        val cropY = cropFrame?.let {
            even((info.displayHeight * it.top).roundToInt())
                .coerceIn(0, (info.displayHeight - (cropH ?: info.displayHeight)).coerceAtLeast(0))
        }
        val outW = even((((cropW ?: info.displayWidth) * percent / 100f).roundToInt()).coerceAtLeast(2)).coerceAtLeast(2)
        val outH = even((((cropH ?: info.displayHeight) * percent / 100f).roundToInt()).coerceAtLeast(2)).coerceAtLeast(2)
        val durationSec = (endMs - startMs) / 1000.0
        val estimatedFrames = ceil(durationSec * fps).toInt().coerceAtLeast(1)
        val estimatedBytes = (outW.toDouble() * outH.toDouble() * estimatedFrames * 0.24).toLong().coerceAtLeast(1024L)

        WindowBottomSheet(
            show = showSheet,
            title = "导出 GIF",
            // 默认 insideMargin 是 24dp，叠加内容 20dp 会比页面「下一步」按钮窄一圈；
            // 清零让内容按 20dp 边距铺开，与「下一步」同宽。
            insideMargin = androidx.compose.ui.unit.DpSize(0.dp, 0.dp),
            onDismissRequest = { if (!busy) showSheet = false },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 2.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextField(
                    value = filename,
                    onValueChange = { value ->
                        filename = value.replace(Regex("[\\\\/:*?\"<>|]"), "")
                    },
                    label = "文件名",
                    singleLine = true,
                    enabled = !busy,
                    textStyle = MiuixTheme.textStyles.body1,
                    insideMargin = androidx.compose.ui.unit.DpSize(16.dp, 12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "分辨率",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "$outW × $outH ($percent%)",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = percent.toFloat(),
                        onValueChange = { percent = it.roundToInt() },
                        valueRange = 20f..100f,
                        steps = 15,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "抽帧",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "$fps 帧/秒",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = fps.toFloat(),
                        onValueChange = { fps = it.roundToInt() },
                        valueRange = 4f..20f,
                        steps = 15,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExportStatTile(
                        label = "视频时长",
                        value = "${formatSeconds(endMs - startMs)} 秒",
                        note = "约 $estimatedFrames 帧",
                        modifier = Modifier.weight(1f),
                    )
                    ExportStatTile(
                        label = "预计大小",
                        value = formatEstimatedSize(estimatedBytes),
                        note = "按当前参数估算",
                        modifier = Modifier.weight(1f),
                    )
                }

                if (estimatedFrames > 300) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MiuixTheme.colorScheme.errorContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(TablerOutline.drawable.tabler_ic_info_circle_outline),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onErrorContainer),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "此 GIF 可能较大。建议降低分辨率、时长或帧数。",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = MiuixTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                PrimaryActionButton(
                    text = "生成 GIF",
                    enabled = filename.isNotBlank() && endMs > startMs,
                    busy = busy,
                    progress = exportProgress,
                    onClick = {
                        if (!busy) {
                            val file = picked
                            if (file != null) {
                                scope.launch {
                                    busy = true
                                    result = null
                                    exportProgress = 0f
                                    try {
                                        val name = videoToGif(
                                            context = context,
                                            picked = file,
                                            startSec = startMs / 1000.0,
                                            durationSec = durationSec,
                                            cropW = cropW,
                                            cropH = cropH,
                                            cropX = cropX,
                                            cropY = cropY,
                                            outW = outW,
                                            outH = outH,
                                            fps = fps,
                                            displayName = ensureGifName(filename),
                                            onProgress = { value ->
                                                mainHandler.post { exportProgress = value }
                                            },
                                        )
                                        result = UiResult("已保存到 相册/工具箱：$name", false)
                                    } catch (t: Throwable) {
                                        result = UiResult("生成失败：${t.describe()}", true)
                                    } finally {
                                        busy = false
                                        exportProgress = null
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

private fun formatEstimatedSize(bytes: Long): String {
    val kb = bytes / 1024.0
    return if (kb >= 1024.0) "约 %.1f MB".format(kb / 1024.0) else "约 ${kb.roundToInt()} KB"
}

@Composable
private fun ExportStatTile(
    label: String,
    value: String,
    note: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MiuixTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = value,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = note,
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
internal fun GifTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MiuixTheme.colorScheme.tertiaryContainer
        } else {
            Color.Transparent
        },
        contentColor = if (selected) {
            MiuixTheme.colorScheme.onTertiaryContainer
        } else {
            MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun TimeAdjustCard(
    label: String,
    valueMs: Long,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MiuixTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                StepButton(text = "−", onClick = onDecrease)
                Spacer(Modifier.width(4.dp))
                StepButton(text = "+", onClick = onIncrease)
            }
            Text(
                text = formatTimeMs(valueMs),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StepButton(
    text: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MiuixTheme.colorScheme.surfaceContainerHigh,
        contentColor = MiuixTheme.colorScheme.onSurface,
        modifier = Modifier.size(26.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                fontSize = 15.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun AspectRatioRow(
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        gifRatios.forEach { option ->
            val selected = option.key == selectedKey
            Surface(
                onClick = { onSelect(option.key) },
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.surfaceContainer
                },
                contentColor = if (selected) {
                    MiuixTheme.colorScheme.onPrimary
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private suspend fun videoToGif(
    context: Context,
    picked: MediaFiles.PickedFile,
    startSec: Double,
    durationSec: Double,
    cropW: Int?,
    cropH: Int?,
    cropX: Int?,
    cropY: Int?,
    outW: Int,
    outH: Int,
    fps: Int,
    displayName: String,
    onProgress: (Float) -> Unit = {},
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        onProgress(0.04f)
        val input = File(work, "input${MediaFiles.extensionFor(context, picked)}")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        onProgress(0.10f)
        val filters = buildList {
            if (cropW != null && cropH != null) {
                add("crop=$cropW:$cropH:${cropX ?: 0}:${cropY ?: 0}")
            }
            add("fps=$fps")
            add("scale=$outW:$outH:flags=lanczos")
        }
        val filter = filters.joinToString(",") +
            ",split[s0][s1];[s0]palettegen=max_colors=256[p];[s1][p]paletteuse"
        val rawGif = File(work, "raw.gif")
        val command = "-y -ss $startSec -i ${input.absolutePath} -t $durationSec -vf $filter -loop 0 ${rawGif.absolutePath}"
        FFmpegRunner.runWithProgress(command, (durationSec * 1000).toLong()) { fraction ->
            onProgress(0.10f + 0.78f * fraction)
        }.getOrThrow()
        onProgress(0.90f)
        if (!rawGif.exists() || rawGif.length() == 0L) {
            error("没有生成 GIF")
        }
        val output = File(work, "out.gif")
        val optimized = optimizeGif(context, rawGif, output)
        onProgress(0.96f)
        val result = if (optimized) output else rawGif
        MediaFiles.saveFile(
            context = context,
            source = result,
            mime = "image/gif",
            directory = Environment.DIRECTORY_PICTURES,
            displayName = displayName,
        )
        displayName
    } finally {
        work.deleteRecursively()
    }
}

@Composable
fun ImagesToGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var images by remember { mutableStateOf<List<MediaFiles.PickedFile>>(emptyList()) }
    var thumbs by remember { mutableStateOf<List<ImageBitmap?>>(emptyList()) }
    var selectedIndex by remember { mutableStateOf(0) }
    var frameMs by rememberSaveable { mutableIntStateOf(500) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val added = uris.map { MediaFiles.fromUri(context, it) }
            val combined = images + added
            images = combined
            selectedIndex = (combined.size - 1).coerceAtLeast(0)
            result = null
        }
    }

    LaunchedEffect(images) {
        selectedIndex = selectedIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0))
        thumbs = withContext(Dispatchers.IO) {
            images.map { decodeImageThumb(context, it.uri) }
        }
    }

    FeatureColumn(modifier = modifier) {
        PickFileCard(
            title = "选择图片",
            subtitle = "",
            fileName = if (images.isEmpty()) null else "${images.size} 张图片",
            onClick = { picker.launch(arrayOf("image/*")) },
        )

        if (images.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                images.forEachIndexed { index, image ->
                    val selected = index == selectedIndex
                    Column(
                        modifier = Modifier.width(88.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Surface(
                            onClick = { selectedIndex = index },
                            shape = RoundedCornerShape(14.dp),
                            color = MiuixTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine,
                            ),
                            modifier = Modifier.size(84.dp),
                        ) {
                            val thumb = thumbs.getOrNull(index)
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb,
                                    contentDescription = image.name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "…",
                                        fontSize = 16.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${index + 1}",
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ImageActionChip(
                    label = "前移",
                    enabled = selectedIndex > 0,
                    onClick = {
                        val i = selectedIndex
                        if (i > 0) {
                            val mutable = images.toMutableList()
                            val item = mutable.removeAt(i)
                            mutable.add(i - 1, item)
                            images = mutable
                            selectedIndex = i - 1
                        }
                    },
                )
                ImageActionChip(
                    label = "后移",
                    enabled = selectedIndex < images.lastIndex,
                    onClick = {
                        val i = selectedIndex
                        if (i < images.lastIndex) {
                            val mutable = images.toMutableList()
                            val item = mutable.removeAt(i)
                            mutable.add(i + 1, item)
                            images = mutable
                            selectedIndex = i + 1
                        }
                    },
                )
                ImageActionChip(
                    label = "移除",
                    enabled = images.isNotEmpty(),
                    onClick = {
                        val i = selectedIndex
                        if (i in images.indices) {
                            val mutable = images.toMutableList()
                            mutable.removeAt(i)
                            images = mutable
                            selectedIndex = (i - 1).coerceAtLeast(0)
                        }
                    },
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MiuixTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "每张停留",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${formatSeconds(frameMs.toLong())} s",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    StepButton(
                        text = "−",
                        onClick = { frameMs = (frameMs - 100).coerceAtLeast(100) },
                    )
                    Spacer(Modifier.width(4.dp))
                    StepButton(
                        text = "+",
                        onClick = { frameMs = (frameMs + 100).coerceAtMost(2000) },
                    )
                }
            }
        }

        PrimaryActionButton(
            text = "生成 GIF",
            enabled = images.isNotEmpty() && !busy,
            busy = busy,
            onClick = {
                if (images.isNotEmpty() && !busy) {
                    val snapshot = images
                    val duration = frameMs
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val name = imagesToGif(context, snapshot, duration)
                            result = UiResult("已保存到 相册/工具箱：$name", false)
                        } catch (t: Throwable) {
                            result = UiResult("生成失败：${t.describe()}", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

@Composable
private fun ImageActionChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = { if (enabled) onClick() },
        shape = RoundedCornerShape(14.dp),
        color = MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (enabled) 1f else 0.45f),
        contentColor = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurfaceVariantSummary,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun decodeImageThumb(
    context: Context,
    uri: Uri,
    maxDim: Int = 240,
): ImageBitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDim) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, options)
        }
        bitmap?.asImageBitmap()
    }.getOrNull()
}

private fun decodeImageForGif(
    context: Context,
    uri: Uri,
    maxDim: Int = 960,
): AndroidBitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDim) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, options)
        }
    }.getOrNull()
}

private suspend fun imagesToGif(
    context: Context,
    images: List<MediaFiles.PickedFile>,
    frameMs: Int,
): String = withContext(Dispatchers.IO) {
    if (images.isEmpty()) error("请先选择图片")
    val work = MediaFiles.newWorkDir(context)
    try {
        val first = decodeImageForGif(context, images.first().uri) ?: error("读取第一张图片失败")
        val outW: Int
        val outH: Int
        run {
            val maxLong = 480f
            val scale = minOf(1f, maxLong / maxOf(first.width, first.height).toFloat())
            outW = (first.width * scale).roundToInt().coerceAtLeast(2)
            outH = (first.height * scale).roundToInt().coerceAtLeast(2)
            first.recycle()
        }
        val fps = 10
        val repeatFrames = (frameMs / 100f).roundToInt().coerceIn(1, 50)
        var frameIndex = 0
        for (image in images) {
            val bitmap = decodeImageForGif(context, image.uri) ?: error("读取图片失败：${image.name}")
            val canvasBitmap = AndroidBitmap.createBitmap(outW, outH, AndroidBitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(canvasBitmap)
            canvas.drawColor(android.graphics.Color.WHITE)
            val fit = minOf(outW.toFloat() / bitmap.width, outH.toFloat() / bitmap.height)
            val drawW = bitmap.width * fit
            val drawH = bitmap.height * fit
            val left = ((outW - drawW) / 2f).roundToInt()
            val top = ((outH - drawH) / 2f).roundToInt()
            canvas.drawBitmap(
                bitmap,
                null,
                Rect(left, top, left + drawW.roundToInt(), top + drawH.roundToInt()),
                AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG),
            )
            bitmap.recycle()
            val stream = ByteArrayOutputStream()
            canvasBitmap.compress(AndroidBitmap.CompressFormat.JPEG, 92, stream)
            canvasBitmap.recycle()
            val bytes = stream.toByteArray()
            repeat(repeatFrames) {
                File(work, "frame_%04d.jpg".format(frameIndex)).writeBytes(bytes)
                frameIndex += 1
            }
        }
        val rawOutput = File(work, "raw.gif")
        val filter = "fps=$fps,split[s0][s1];[s0]palettegen=max_colors=256[p];[s1][p]paletteuse"
        val command = "-y -framerate $fps -i ${File(work, "frame_%04d.jpg").absolutePath} " +
            "-vf \"$filter\" -loop 0 ${rawOutput.absolutePath}"
        FFmpegRunner.run(command).getOrThrow()
        if (!rawOutput.exists() || rawOutput.length() == 0L) error("没有生成 GIF")
        val output = File(work, "out.gif")
        val optimized = optimizeGif(context, rawOutput, output)
        val result = if (optimized) output else rawOutput
        val name = "${MediaFiles.baseName(images.first().name)}_合成.gif"
        MediaFiles.saveFile(
            context = context,
            source = result,
            mime = "image/gif",
            directory = Environment.DIRECTORY_PICTURES,
            displayName = name,
        )
        name
    } finally {
        work.deleteRecursively()
    }
}

data class GifMeta(
    val width: Int,
    val height: Int,
    val frames: Int,
    val delays: List<Int>,
)

fun parseGif(file: File): GifMeta? = runCatching {
    val bytes = file.readBytes()
    if (bytes.size < 13 || String(bytes, 0, 3) != "GIF") return@runCatching null
    val width = (bytes[6].toInt() and 0xFF) or ((bytes[7].toInt() and 0xFF) shl 8)
    val height = (bytes[8].toInt() and 0xFF) or ((bytes[9].toInt() and 0xFF) shl 8)
    val packed = bytes[10].toInt() and 0xFF
    var pos = 13
    if (packed and 0x80 != 0) pos += 3 * (1 shl ((packed and 0x07) + 1))
    val delays = ArrayList<Int>()
    var currentDelay = 0
    while (pos < bytes.size) {
        when (bytes[pos].toInt() and 0xFF) {
            0x3B -> break
            0x21 -> {
                pos++
                if (pos >= bytes.size) break
                val label = bytes[pos].toInt() and 0xFF
                pos++
                if (label == 0xF9 && pos < bytes.size) {
                    val size = bytes[pos].toInt() and 0xFF
                    pos++
                    if (size >= 4 && pos + 3 <= bytes.size) {
                        currentDelay = (bytes[pos + 1].toInt() and 0xFF) or ((bytes[pos + 2].toInt() and 0xFF) shl 8)
                        pos += size
                        while (pos < bytes.size) {
                            val block = bytes[pos].toInt() and 0xFF
                            pos++
                            if (block == 0) break
                            pos += block
                        }
                    } else {
                        while (pos < bytes.size) {
                            val block = bytes[pos].toInt() and 0xFF
                            pos++
                            if (block == 0) break
                            pos += block
                        }
                    }
                } else {
                    while (pos < bytes.size) {
                        val block = bytes[pos].toInt() and 0xFF
                        pos++
                        if (block == 0) break
                        pos += block
                    }
                }
            }
            0x2C -> {
                if (pos + 10 > bytes.size) break
                val imagePacked = bytes[pos + 9].toInt() and 0xFF
                pos += 10
                if (imagePacked and 0x80 != 0) {
                    pos += 3 * (1 shl ((imagePacked and 0x07) + 1))
                }
                if (pos < bytes.size) pos++ // LZW minimum code size
                while (pos < bytes.size) {
                    val block = bytes[pos].toInt() and 0xFF
                    pos++
                    if (block == 0) break
                    pos += block
                }
                delays.add(currentDelay)
                currentDelay = 0
            }
            else -> pos++
        }
    }
    GifMeta(width = width, height = height, frames = delays.size, delays = delays)
}.getOrNull()

private fun loadGifDrawable(context: Context, file: File): Drawable? {
    return runCatching {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(file)
            val drawable = ImageDecoder.decodeDrawable(source)
            if (drawable is AnimatedImageDrawable) {
                drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            }
            drawable
        } else {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            BitmapDrawable(context.resources, bitmap)
        }
    }.getOrNull()
}

@Composable
private fun GifPreviewView(
    file: File?,
    version: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var drawable by remember(file, version) { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(file, version) {
        drawable = withContext(Dispatchers.IO) {
            file?.takeIf { it.exists() }?.let { loadGifDrawable(context, it) }
        }
    }
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        },
        update = { view ->
            view.setImageDrawable(drawable)
            (drawable as? AnimatedImageDrawable)?.start()
        },
        modifier = modifier,
    )
}

private fun createWatermarkPng(
    context: Context,
    text: String,
    gifWidth: Int,
    opacity: Float,
    outFile: File,
) {
    val safeText = text.trim()
    if (safeText.isEmpty()) error("请输入水印文字")
    val textSize = (gifWidth * 0.065f).coerceIn(20f, 72f)
    val fill = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        this.textSize = textSize
        typeface = Typeface.DEFAULT_BOLD
        style = AndroidPaint.Style.FILL
    }
    val stroke = AndroidPaint(fill).apply {
        color = android.graphics.Color.BLACK
        style = AndroidPaint.Style.STROKE
        strokeWidth = (textSize * 0.12f).coerceAtLeast(2f)
        strokeJoin = AndroidPaint.Join.ROUND
    }
    val textWidth = fill.measureText(safeText)
    val metrics = fill.fontMetrics
    val padding = (textSize * 0.3f).coerceAtLeast(6f)
    val wmWidth = (textWidth + padding * 2f).toInt().coerceAtLeast(1)
    val wmHeight = ((metrics.descent - metrics.ascent) + padding * 2f).toInt().coerceAtLeast(1)
    val bitmap = AndroidBitmap.createBitmap(wmWidth, wmHeight, AndroidBitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val baseline = -metrics.ascent + padding
    canvas.drawText(safeText, padding, baseline, stroke)
    canvas.drawText(safeText, padding, baseline, fill)
    val alpha = (opacity.coerceIn(0.05f, 1f) * 255f).roundToInt()
    val faded = AndroidBitmap.createBitmap(wmWidth, wmHeight, AndroidBitmap.Config.ARGB_8888)
    val fadedCanvas = AndroidCanvas(faded)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { this.alpha = alpha }
    fadedCanvas.drawBitmap(bitmap, 0f, 0f, paint)
    bitmap.recycle()
    val png = ByteArrayOutputStream()
    faded.compress(AndroidBitmap.CompressFormat.PNG, 100, png)
    faded.recycle()
    outFile.writeBytes(png.toByteArray())
}

private data class GifCompressionLevel(
    val key: String,
    val label: String,
    val lossy: Int,
    val colors: Int? = null,
)

private val gifCompressionLevels = listOf(
    GifCompressionLevel("light", "轻度", 20),
    GifCompressionLevel("standard", "标准", 60),
    GifCompressionLevel("strong", "强力", 120, 128),
)

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "${bytes} B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.0f KB".format(kb)
    return "%.1f MB".format(kb / 1024.0)
}

private suspend fun optimizeGif(
    context: Context,
    input: File,
    output: File,
): Boolean = withContext(Dispatchers.IO) {
    val result = Gifsicle.run(context, "-O3", "--output", output.absolutePath, input.absolutePath)
    result.isSuccess && output.exists() && output.length() > 0L
}

@Composable
fun CompressGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var originalSize by remember { mutableStateOf(0L) }
    var levelKey by rememberSaveable { mutableStateOf("standard") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            result = null
        }
    }

    LaunchedEffect(picked?.uri) {
        val file = picked ?: run {
            originalSize = 0L
            return@LaunchedEffect
        }
        originalSize = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(file.uri, "r")?.use { it.length }
            }.getOrNull() ?: 0L
        }
    }

    FeatureColumn(modifier = modifier) {
        PickFileCard(
            title = "选择 GIF 文件",
            subtitle = "",
            fileName = picked?.let { file ->
                if (originalSize > 0) "${file.name} · ${formatFileSize(originalSize)}" else file.name
            },
            onClick = { picker.launch(arrayOf("image/gif")) },
        )

        if (picked != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MiuixTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "压缩强度",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        gifCompressionLevels.forEach { option ->
                            CompressionChip(
                                label = option.label,
                                selected = option.key == levelKey,
                                onClick = { levelKey = option.key },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        PrimaryActionButton(
            text = "压缩 GIF",
            enabled = picked != null && !busy,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    val option = gifCompressionLevels.firstOrNull { it.key == levelKey }
                        ?: gifCompressionLevels[1]
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val compressed = compressGif(context, file, option)
                            val detail = "（${formatFileSize(compressed.before)} → ${formatFileSize(compressed.after)}）"
                            result = UiResult("已保存到 相册/工具箱：${compressed.name}$detail", false)
                        } catch (t: Throwable) {
                            result = UiResult("压缩失败：${t.describe()}", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

@Composable
private fun CompressionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MiuixTheme.colorScheme.tertiaryContainer
        } else {
            MiuixTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = if (selected) {
            MiuixTheme.colorScheme.onTertiaryContainer
        } else {
            MiuixTheme.colorScheme.onSurfaceVariantSummary
        },
        border = BorderStroke(
            1.dp,
            if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

private data class GifCompressionResult(
    val name: String,
    val before: Long,
    val after: Long,
)

private suspend fun compressGif(
    context: Context,
    picked: MediaFiles.PickedFile,
    option: GifCompressionLevel,
): GifCompressionResult = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val input = File(work, "input.gif")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        val output = File(work, "out.gif")
        val args = mutableListOf<String>()
        args += "-O3"
        args += "--lossy=${option.lossy}"
        if (option.colors != null) {
            args += "--colors"
            args += option.colors.toString()
        }
        args += "--output"
        args += output.absolutePath
        args += input.absolutePath
        Gifsicle.run(context, *args.toTypedArray()).getOrThrow()
        if (!output.exists() || output.length() == 0L) error("没有生成压缩后的 GIF")
        val name = "${MediaFiles.baseName(picked.name)}_压缩.gif"
        MediaFiles.saveFile(
            context = context,
            source = output,
            mime = "image/gif",
            directory = Environment.DIRECTORY_PICTURES,
            displayName = name,
        )
        GifCompressionResult(name = name, before = input.length(), after = output.length())
    } finally {
        work.deleteRecursively()
    }
}

@Composable
fun SplitGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            result = null
        }
    }

    FeatureColumn(modifier = modifier) {
        PickFileCard(
            title = "选择 GIF 文件",
            subtitle = "",
            fileName = picked?.name,
            onClick = { picker.launch(arrayOf("image/gif")) },
        )
        PrimaryActionButton(
            text = "分解为图片",
            enabled = picked != null && !busy,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val count = splitGif(context, file)
                            result = UiResult("已导出 $count 张图片到 相册/工具箱", false)
                        } catch (t: Throwable) {
                            result = UiResult("分解失败：${t.describe()}", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

private suspend fun splitGif(
    context: Context,
    picked: MediaFiles.PickedFile,
): Int = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val input = File(work, "input.gif")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        val pattern = File(work, "frame_%06d.png")
        FFmpegRunner.run("-y -i ${input.absolutePath} -vsync 0 ${pattern.absolutePath}").getOrThrow()
        val frames = work.listFiles { file ->
            file.isFile && file.name.startsWith("frame_") && file.name.endsWith(".png")
        }?.sortedBy { it.name } ?: emptyList()
        if (frames.isEmpty()) error("没有解析到帧")
        val base = MediaFiles.baseName(picked.name)
        frames.forEachIndexed { index, frame ->
            MediaFiles.saveFile(
                context = context,
                source = frame,
                mime = "image/png",
                directory = Environment.DIRECTORY_PICTURES,
                displayName = "${base}_%03d.png".format(index + 1),
            )
        }
        frames.size
    } finally {
        work.deleteRecursively()
    }
}

private data class GifTransformOption(
    val label: String,
    val suffix: String,
    val args: List<String>,
    val frameSelection: String? = null,
)

private val gifRotateOptions = listOf(
    GifTransformOption("90°", "旋转90", listOf("--rotate-90")),
    GifTransformOption("180°", "旋转180", listOf("--rotate-180")),
    GifTransformOption("270°", "旋转270", listOf("--rotate-270")),
)

private val gifReverseOptions = listOf(
    GifTransformOption("倒放", "倒放", emptyList(), frameSelection = "#-1-0"),
)

@Composable
fun RotateGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) = GifTransformScreen(
    modifier = modifier,
    actionLabel = "旋转 GIF",
    options = gifRotateOptions,
)

@Composable
fun ReverseGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) = GifTransformScreen(
    modifier = modifier,
    actionLabel = "倒放 GIF",
    options = gifReverseOptions,
)

@Composable
private fun GifTransformScreen(
    modifier: Modifier = Modifier,
    actionLabel: String,
    options: List<GifTransformOption>,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var optionIndex by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            result = null
        }
    }

    FeatureColumn(modifier = modifier) {
        PickFileCard(
            title = "选择 GIF 文件",
            subtitle = "",
            fileName = picked?.name,
            onClick = { picker.launch(arrayOf("image/gif")) },
        )
        if (picked != null && options.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEachIndexed { index, option ->
                    CompressionChip(
                        label = option.label,
                        selected = index == optionIndex,
                        onClick = { optionIndex = index },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        PrimaryActionButton(
            text = actionLabel,
            enabled = picked != null && !busy,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    val option = options.getOrElse(optionIndex) { options.first() }
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val name = transformGif(context, file, option)
                            result = UiResult("已保存到 相册/工具箱：$name", false)
                        } catch (t: Throwable) {
                            result = UiResult("处理失败：${t.describe()}", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

private suspend fun transformGif(
    context: Context,
    picked: MediaFiles.PickedFile,
    option: GifTransformOption,
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val input = File(work, "input.gif")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        val output = File(work, "out.gif")
        val args = mutableListOf<String>()
        args += "-O3"
        args += option.args
        args += "--output"
        args += output.absolutePath
        args += input.absolutePath
        if (option.frameSelection != null) args += option.frameSelection
        Gifsicle.run(context, *args.toTypedArray()).getOrThrow()
        if (!output.exists() || output.length() == 0L) error("没有生成 GIF")
        val name = "${MediaFiles.baseName(picked.name)}_${option.suffix}.gif"
        MediaFiles.saveFile(
            context = context,
            source = output,
            mime = "image/gif",
            directory = Environment.DIRECTORY_PICTURES,
            displayName = name,
        )
        name
    } finally {
        work.deleteRecursively()
    }
}

private data class GifCropAspectOption(
    val label: String,
    val aspect: Float?,
)

private val gifCropAspectOptions = listOf(
    GifCropAspectOption("原图", null),
    GifCropAspectOption("1:1", 1f),
    GifCropAspectOption("4:5", 4f / 5f),
    GifCropAspectOption("16:9", 16f / 9f),
)

@Composable
fun CropGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var dimensions by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var aspectIndex by remember { mutableStateOf(1) }
    var cropScale by remember { mutableStateOf(1f) }
    var cropCenterX by remember { mutableStateOf(0.5f) }
    var cropCenterY by remember { mutableStateOf(0.5f) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            preview = null
            dimensions = null
            aspectIndex = 0
            cropScale = 1f
            cropCenterX = 0.5f
            cropCenterY = 0.5f
            result = null
        }
    }

    LaunchedEffect(picked?.uri) {
        val file = picked ?: run {
            preview = null
            dimensions = null
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching {
                context.contentResolver.openInputStream(file.uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, bounds)
                }
            }
            val dims = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                bounds.outWidth to bounds.outHeight
            } else {
                null
            }
            dims to decodeImageForGif(context, file.uri, maxDim = 640)?.asImageBitmap()
        }
        dimensions = loaded.first
        preview = loaded.second
    }

    val dims = dimensions
    val videoAspect = dims?.let { it.first.toFloat() / it.second.toFloat() } ?: 1f
    val cropAspect = gifCropAspectOptions.getOrElse(aspectIndex) { gifCropAspectOptions[0] }.aspect ?: videoAspect

    LaunchedEffect(cropAspect) {
        cropScale = 1f
        cropCenterX = 0.5f
        cropCenterY = 0.5f
    }

    FeatureColumn(modifier = modifier) {
        PickFileCard(
            title = "选择 GIF 文件",
            subtitle = "",
            fileName = picked?.name,
            onClick = { picker.launch(arrayOf("image/gif")) },
        )
        if (preview != null && dims != null) {
            VideoPreviewBox(
                aspectRatio = videoAspect,
                modifier = Modifier.fillMaxWidth(),
                maxHeight = 260.dp,
            ) {
                Image(
                    bitmap = preview!!,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds,
                )
                CropOverlay(
                    videoAspect = videoAspect,
                    cropAspect = cropAspect,
                    cropScale = cropScale,
                    cropCenterX = cropCenterX,
                    cropCenterY = cropCenterY,
                    onCropChange = { scale, centerX, centerY ->
                        cropScale = scale
                        cropCenterX = centerX
                        cropCenterY = centerY
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                gifCropAspectOptions.forEachIndexed { index, option ->
                    CompressionChip(
                        label = option.label,
                        selected = index == aspectIndex,
                        onClick = { aspectIndex = index },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        PrimaryActionButton(
            text = "裁剪 GIF",
            enabled = picked != null && dims != null && !busy,
            busy = busy,
            onClick = {
                val file = picked
                val size = dims
                if (file != null && size != null && !busy) {
                    val frame = cropFrameFor(videoAspect, cropAspect, cropScale, cropCenterX, cropCenterY)
                    val x = (frame.left * size.first).roundToInt().coerceIn(0, size.first - 1)
                    val y = (frame.top * size.second).roundToInt().coerceIn(0, size.second - 1)
                    val w = (frame.width * size.first).roundToInt().coerceIn(1, size.first - x)
                    val h = (frame.height * size.second).roundToInt().coerceIn(1, size.second - y)
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val name = cropGif(context, file, x, y, w, h)
                            result = UiResult("已保存到 相册/工具箱：$name", false)
                        } catch (t: Throwable) {
                            result = UiResult("裁剪失败：${t.describe()}", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

private suspend fun cropGif(
    context: Context,
    picked: MediaFiles.PickedFile,
    x: Int,
    y: Int,
    w: Int,
    h: Int,
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val input = File(work, "input.gif")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        val output = File(work, "out.gif")
        val args = mutableListOf<String>()
        args += "-O3"
        args += "--crop"
        args += "$x,$y+${w}x${h}"
        args += "--output"
        args += output.absolutePath
        args += input.absolutePath
        Gifsicle.run(context, *args.toTypedArray()).getOrThrow()
        if (!output.exists() || output.length() == 0L) error("没有生成 GIF")
        val name = "${MediaFiles.baseName(picked.name)}_裁剪.gif"
        MediaFiles.saveFile(
            context = context,
            source = output,
            mime = "image/gif",
            directory = Environment.DIRECTORY_PICTURES,
            displayName = name,
        )
        name
    } finally {
        work.deleteRecursively()
    }
}


private val editOperationItems = listOf(
    "crop" to "裁剪",
    "rotate" to "旋转",
    "reverse" to "倒放",
    "watermark" to "水印",
    "frames" to "帧编辑",
)

private val editRotateOptions = listOf(
    "90°" to 90,
    "180°" to 180,
    "270°" to 270,
)

private val editWatermarkPositions = listOf("左上", "右上", "左下", "右下")

private data class EditLoaded(
    val original: File,
    val current: File,
    val meta: GifMeta,
    val size: Long,
)

private suspend fun prepareEditGif(context: Context, picked: MediaFiles.PickedFile): EditLoaded =
    withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "gif_edit_work")
        dir.deleteRecursively()
        dir.mkdirs()
        val original = File(dir, "original.gif")
        MediaFiles.copyUriToFile(context, picked.uri, original)
        val current = File(dir, "current.gif")
        original.copyTo(current, overwrite = true)
        val meta = parseGif(current) ?: error("读取 GIF 失败")
        EditLoaded(original = original, current = current, meta = meta, size = current.length())
    }

private suspend fun replaceWithGifsicleResult(
    context: Context,
    input: File,
    output: File,
    args: List<String>,
    frameSelectionAfterInput: String? = null,
) = withContext(Dispatchers.IO) {
    val cmd = mutableListOf<String>()
    cmd += args
    cmd += "--output"
    cmd += output.absolutePath
    cmd += input.absolutePath
    if (frameSelectionAfterInput != null) cmd += frameSelectionAfterInput
    Gifsicle.run(context, *cmd.toTypedArray()).getOrThrow()
    if (!output.exists() || output.length() == 0L) error("没有生成 GIF")
}

private suspend fun editGifFrames(
    context: Context,
    input: File,
    output: File,
    step: Int,
    speed: Float,
) = withContext(Dispatchers.IO) {
    val meta = parseGif(input) ?: error("读取 GIF 失败")
    if (meta.frames <= 0) error("GIF 没有可用帧")
    val selected = (0 until meta.frames step step.coerceAtLeast(1)).toList()
    val cmd = mutableListOf<String>()
    cmd += "-O3"
    cmd += input.absolutePath
    selected.forEach { index ->
        val rawDelay = meta.delays.getOrElse(index) { 0 }
        val delay = if (speed == 1f) rawDelay else (rawDelay / speed).roundToInt().coerceAtLeast(2)
        cmd += "-d"
        cmd += delay.toString()
        cmd += "#$index"
    }
    cmd += "--output"
    cmd += output.absolutePath
    Gifsicle.run(context, *cmd.toTypedArray()).getOrThrow()
    if (!output.exists() || output.length() == 0L) error("没有生成 GIF")
}

private suspend fun applyWatermarkToGif(
    context: Context,
    input: File,
    output: File,
    text: String,
    position: Int,
    opacity: Float,
) = withContext(Dispatchers.IO) {
    val meta = parseGif(input) ?: error("读取 GIF 失败")
    val png = File(input.parentFile, "watermark.png")
    createWatermarkPng(context, text, meta.width, opacity, png)
    val margin = (meta.width / 32).coerceAtLeast(8)
    val overlay = when (position) {
        0 -> "$margin:$margin"
        1 -> "W-w-$margin:$margin"
        2 -> "$margin:H-h-$margin"
        else -> "W-w-$margin:H-h-$margin"
    }
    val filter = "[0:v][1:v]overlay=$overlay,split[s0][s1];[s0]palettegen=max_colors=256[p];[s1][p]paletteuse"
    val command = "-y -i ${input.absolutePath} -i ${png.absolutePath} -filter_complex \"$filter\" -loop 0 ${output.absolutePath}"
    FFmpegRunner.run(command).getOrThrow()
    png.delete()
    if (!output.exists() || output.length() == 0L) error("没有生成 GIF")
}

@Composable
private fun GifEditActionButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (enabled) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (enabled) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun GifOperationChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MiuixTheme.colorScheme.tertiaryContainer else MiuixTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MiuixTheme.colorScheme.onTertiaryContainer else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        border = BorderStroke(
            1.dp,
            if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f),
        ),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
fun EditGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var originalFile by remember { mutableStateOf<File?>(null) }
    var workingFile by remember { mutableStateOf<File?>(null) }
    var meta by remember { mutableStateOf<GifMeta?>(null) }
    var fileSize by remember { mutableStateOf(0L) }
    var version by remember { mutableStateOf(0) }
    var edited by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf<String?>(null) }
    var cropAspectIndex by remember { mutableStateOf(0) }
    var cropScale by remember { mutableStateOf(1f) }
    var cropCenterX by remember { mutableStateOf(0.5f) }
    var cropCenterY by remember { mutableStateOf(0.5f) }
    var rotateIndex by remember { mutableStateOf(0) }
    var wmText by remember { mutableStateOf("") }
    var wmPosition by remember { mutableStateOf(3) }
    var wmOpacity by remember { mutableStateOf(0.85f) }
    var frameStep by remember { mutableStateOf(1) }
    var frameSpeed by remember { mutableStateOf(1f) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            picked = MediaFiles.fromUri(context, uri)
            originalFile = null
            workingFile = null
            meta = null
            fileSize = 0L
            edited = false
            mode = null
            cropAspectIndex = 0
            cropScale = 1f
            cropCenterX = 0.5f
            cropCenterY = 0.5f
            rotateIndex = 0
            wmText = ""
            wmPosition = 3
            wmOpacity = 0.85f
            frameStep = 1
            frameSpeed = 1f
            result = null
        }
    }

    LaunchedEffect(picked?.uri) {
        val file = picked ?: return@LaunchedEffect
        busy = true
        try {
            val loaded = prepareEditGif(context, file)
            originalFile = loaded.original
            workingFile = loaded.current
            meta = loaded.meta
            fileSize = loaded.size
            version += 1
        } catch (t: Throwable) {
            result = UiResult("读取失败：${t.describe()}", true)
        } finally {
            busy = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            File(context.cacheDir, "gif_edit_work").deleteRecursively()
        }
    }

    val m = meta
    val videoAspect = if (m != null && m.height > 0) m.width.toFloat() / m.height.toFloat() else 1f
    val cropAspect = gifCropAspectOptions.getOrElse(cropAspectIndex) { gifCropAspectOptions[0] }.aspect ?: videoAspect

    LaunchedEffect(mode) {
        if (mode == "crop") {
            cropScale = 1f
            cropCenterX = 0.5f
            cropCenterY = 0.5f
        }
    }
    LaunchedEffect(cropAspect, mode) {
        if (mode == "crop") {
            cropScale = 1f
            cropCenterX = 0.5f
            cropCenterY = 0.5f
        }
    }

    fun applyOperation(block: suspend (File, File) -> Unit) {
        val current = workingFile
        if (current == null || busy) return
        scope.launch {
            busy = true
            result = null
            try {
                val next = File(current.parentFile, "next_${System.nanoTime()}.gif")
                block(current, next)
                if (!next.exists() || next.length() == 0L) error("没有生成 GIF")
                next.copyTo(current, overwrite = true)
                next.delete()
                if (!current.exists() || current.length() == 0L) error("无法保存处理结果")
                val newMeta = parseGif(current) ?: error("读取 GIF 失败")
                meta = newMeta
                fileSize = current.length()
                version += 1
                edited = true
                mode = null
            } catch (t: Throwable) {
                result = UiResult("操作失败：${t.describe()}", true)
            } finally {
                busy = false
            }
        }
    }

    FeatureColumn(modifier = modifier) {
        PickFileCard(
            title = "选择 GIF 文件",
            subtitle = "",
            fileName = picked?.name,
            onClick = { if (!busy) picker.launch(arrayOf("image/gif")) },
        )

        if (picked != null && m != null && workingFile != null) {
            VideoPreviewBox(
                aspectRatio = videoAspect,
                modifier = Modifier.fillMaxWidth(),
                maxHeight = 240.dp,
            ) {
                GifPreviewView(
                    file = workingFile,
                    version = version,
                    modifier = Modifier.fillMaxSize(),
                )
                if (mode == "crop") {
                    CropOverlay(
                        videoAspect = videoAspect,
                        cropAspect = cropAspect,
                        cropScale = cropScale,
                        cropCenterX = cropCenterX,
                        cropCenterY = cropCenterY,
                        onCropChange = { scale, centerX, centerY ->
                            cropScale = scale
                            cropCenterX = centerX
                            cropCenterY = centerY
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${m.width} × ${m.height} · ${m.frames} 帧",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatFileSize(fileSize),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                editOperationItems.forEach { (key, label) ->
                    GifOperationChip(
                        label = label,
                        selected = mode == key,
                        onClick = {
                            if (!busy) mode = if (mode == key) null else key
                        },
                    )
                }
            }

            when (mode) {
                "crop" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        gifCropAspectOptions.forEachIndexed { index, option ->
                            CompressionChip(
                                label = option.label,
                                selected = index == cropAspectIndex,
                                onClick = { cropAspectIndex = index },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    GifEditActionButton(
                        text = "应用裁剪",
                        enabled = !busy,
                        onClick = {
                            val size = meta
                            if (size != null) {
                                val frame = cropFrameFor(videoAspect, cropAspect, cropScale, cropCenterX, cropCenterY)
                                val x = (frame.left * size.width).roundToInt().coerceIn(0, size.width - 1)
                                val y = (frame.top * size.height).roundToInt().coerceIn(0, size.height - 1)
                                val w = (frame.width * size.width).roundToInt().coerceIn(1, size.width - x)
                                val h = (frame.height * size.height).roundToInt().coerceIn(1, size.height - y)
                                applyOperation { input, output ->
                                    replaceWithGifsicleResult(
                                        context = context,
                                        input = input,
                                        output = output,
                                        args = listOf("-O3", "--crop", "$x,$y+${w}x${h}"),
                                    )
                                }
                            }
                        },
                    )
                }
                "rotate" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        editRotateOptions.forEachIndexed { index, (label, _) ->
                            CompressionChip(
                                label = label,
                                selected = index == rotateIndex,
                                onClick = { rotateIndex = index },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    GifEditActionButton(
                        text = "应用旋转",
                        enabled = !busy,
                        onClick = {
                            val angle = editRotateOptions.getOrElse(rotateIndex) { editRotateOptions[0] }.second
                            val flag = when (angle) {
                                90 -> "--rotate-90"
                                180 -> "--rotate-180"
                                else -> "--rotate-270"
                            }
                            applyOperation { input, output ->
                                replaceWithGifsicleResult(
                                    context = context,
                                    input = input,
                                    output = output,
                                    args = listOf("-O3", flag),
                                )
                            }
                        },
                    )
                }
                "reverse" -> {
                    GifEditActionButton(
                        text = "应用倒放",
                        enabled = !busy,
                        onClick = {
                            applyOperation { input, output ->
                                replaceWithGifsicleResult(
                                    context = context,
                                    input = input,
                                    output = output,
                                    args = listOf("-O3"),
                                    frameSelectionAfterInput = "#-1-0",
                                )
                            }
                        },
                    )
                }
                "watermark" -> {
                    TextField(
                        value = wmText,
                        onValueChange = { wmText = it },
                        label = "水印文字",
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        editWatermarkPositions.forEachIndexed { index, label ->
                            CompressionChip(
                                label = label,
                                selected = index == wmPosition,
                                onClick = { wmPosition = index },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "不透明度",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "${(wmOpacity * 100).roundToInt()}%",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = wmOpacity,
                            onValueChange = { wmOpacity = it },
                            valueRange = 0.2f..1f,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    GifEditActionButton(
                        text = "添加水印",
                        enabled = !busy && wmText.isNotBlank(),
                        onClick = {
                            val text = wmText
                            applyOperation { input, output ->
                                applyWatermarkToGif(
                                    context = context,
                                    input = input,
                                    output = output,
                                    text = text,
                                    position = wmPosition,
                                    opacity = wmOpacity,
                                )
                            }
                        },
                    )
                }
                "frames" -> {
                    Text(
                        text = "保留帧",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1 to "全部", 2 to "每 2 帧", 3 to "每 3 帧").forEach { (step, label) ->
                            CompressionChip(
                                label = label,
                                selected = frameStep == step,
                                onClick = { frameStep = step },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Text(
                        text = "播放速度",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0.5f to "0.5×", 1f to "1×", 2f to "2×").forEach { (speed, label) ->
                            CompressionChip(
                                label = label,
                                selected = frameSpeed == speed,
                                onClick = { frameSpeed = speed },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    GifEditActionButton(
                        text = "应用帧编辑",
                        enabled = !busy,
                        onClick = {
                            applyOperation { input, output ->
                                editGifFrames(
                                    context = context,
                                    input = input,
                                    output = output,
                                    step = frameStep,
                                    speed = frameSpeed,
                                )
                            }
                        },
                    )
                }
            }

            if (edited) {
                GifEditActionButton(
                    text = "重置为原图",
                    enabled = !busy,
                    onClick = {
                        val original = originalFile
                        val current = workingFile
                        if (original != null && current != null) {
                            scope.launch {
                                busy = true
                                try {
                                    withContext(Dispatchers.IO) {
                                        original.copyTo(current, overwrite = true)
                                        val newMeta = parseGif(current) ?: error("读取 GIF 失败")
                                        meta = newMeta
                                        fileSize = current.length()
                                    }
                                    version += 1
                                    edited = false
                                    mode = null
                                    result = null
                                } catch (t: Throwable) {
                                    result = UiResult("重置失败：${t.describe()}", true)
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                )
            }

            PrimaryActionButton(
                text = "保存 GIF",
                enabled = !busy,
                busy = busy,
                onClick = {
                    val current = workingFile
                    val file = picked
                    if (current != null && file != null && !busy) {
                        scope.launch {
                            busy = true
                            try {
                                val name = "${MediaFiles.baseName(file.name)}_编辑.gif"
                                withContext(Dispatchers.IO) {
                                    MediaFiles.saveFile(
                                        context = context,
                                        source = current,
                                        mime = "image/gif",
                                        directory = Environment.DIRECTORY_PICTURES,
                                        displayName = name,
                                    )
                                }
                                result = UiResult("已保存到 相册/工具箱：$name", false)
                            } catch (t: Throwable) {
                                result = UiResult("保存失败：${t.describe()}", true)
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
            )
        }
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

private fun findEmbeddedVideo(bytes: ByteArray): Pair<Int, Int>? {
    val marker = "ftyp".toByteArray(Charsets.US_ASCII)
    var found: Int? = null
    var i = 4
    while (i + 8 <= bytes.size) {
        var match = true
        for (j in marker.indices) {
            if (bytes[i + j] != marker[j]) {
                match = false
                break
            }
        }
        if (match) {
            val brand = String(bytes, i + 4, 4, Charsets.US_ASCII).lowercase()
            val isImage = brand.startsWith("heic") || brand.startsWith("mif") || brand.startsWith("heix") || brand.startsWith("avif")
            if (!isImage) {
                val start = i - 4
                if (start >= 0) found = start
            }
        }
        i++
    }
    val start = found ?: return null
    return start to bytes.size
}

@Composable
fun LiveToGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            result = null
        }
    }

    FeatureColumn(modifier = modifier) {
        PickFileCard(
            title = "选择实况照片或视频",
            subtitle = "",
            fileName = picked?.name,
            onClick = { picker.launch(arrayOf("image/*", "video/*")) },
        )
        PrimaryActionButton(
            text = "转成 GIF",
            enabled = picked != null && !busy,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val name = liveToGif(context, file)
                            result = UiResult("已保存到 相册/工具箱：$name", false)
                        } catch (t: Throwable) {
                            result = UiResult("转换失败：${t.describe()}", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

private suspend fun liveToGif(
    context: Context,
    picked: MediaFiles.PickedFile,
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val rawInput = File(work, "input${MediaFiles.extensionFor(context, picked)}")
        MediaFiles.copyUriToFile(context, picked.uri, rawInput)
        val extension = MediaFiles.extensionFor(context, picked).lowercase()
        val isVideo = extension in listOf(".mp4", ".mov", ".m4v", ".3gp", ".webm", ".mkv") ||
            (context.contentResolver.getType(picked.uri) ?: "").startsWith("video/")
        val video = if (isVideo) {
            rawInput
        } else {
            val bytes = rawInput.readBytes()
            val range = findEmbeddedVideo(bytes) ?: error("这张图片里没有找到动态视频")
            val mp4 = File(work, "live.mp4")
            mp4.writeBytes(bytes.copyOfRange(range.first, range.second))
            mp4
        }
        val rawGif = File(work, "raw.gif")
        val filter = "fps=12,scale=480:-2:flags=lanczos,split[s0][s1];[s0]palettegen=max_colors=256[p];[s1][p]paletteuse"
        FFmpegRunner.run("-y -i ${video.absolutePath} -vf \"$filter\" -loop 0 ${rawGif.absolutePath}").getOrThrow()
        if (!rawGif.exists() || rawGif.length() == 0L) error("没有生成 GIF")
        val output = File(work, "out.gif")
        val optimized = optimizeGif(context, rawGif, output)
        val source = if (optimized) output else rawGif
        val name = "${MediaFiles.baseName(picked.name)}_实况.gif"
        MediaFiles.saveFile(
            context = context,
            source = source,
            mime = "image/gif",
            directory = Environment.DIRECTORY_PICTURES,
            displayName = name,
        )
        name
    } finally {
        work.deleteRecursively()
    }
}

@Composable
fun GifToVideoScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            result = null
        }
    }

    FeatureColumn(modifier = modifier) {
        Text(
            text = tool.summary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        PickFileCard(
            title = "选择 GIF 文件",
            subtitle = "GIF 动图",
            fileName = picked?.name,
            onClick = { picker.launch(arrayOf("image/*")) },
        )
        PrimaryActionButton(
            text = "转成 MP4",
            enabled = picked != null,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val name = gifToVideo(context, file)
                            result = UiResult("已保存到 视频/工具箱：$name", false)
                        } catch (t: Throwable) {
                            result = UiResult("转换失败：${t.describe()}", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

private suspend fun gifToVideo(
    context: Context,
    picked: MediaFiles.PickedFile,
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val input = File(work, "input${MediaFiles.extensionFor(context, picked)}")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        val output = File(work, "out.mp4")
        val command = "-y -i ${input.absolutePath} -vf scale=trunc(iw/2)*2:trunc(ih/2)*2 -r 25 -c:v mpeg4 -q:v 3 -pix_fmt yuv420p -movflags +faststart ${output.absolutePath}"
        FFmpegRunner.run(command).getOrThrow()
        if (!output.exists() || output.length() == 0L) {
            error("没有生成 MP4")
        }
        val name = "${MediaFiles.baseName(picked.name)}.mp4"
        MediaFiles.saveFile(
            context = context,
            source = output,
            mime = "video/mp4",
            directory = Environment.DIRECTORY_MOVIES,
            displayName = name,
        )
        name
    } finally {
        work.deleteRecursively()
    }
}
