package com.haoanlan.toolbox.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.media.FFmpegRunner
import com.haoanlan.toolbox.media.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults

@Composable
fun ExtractAudioScreen(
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
            title = "选择视频文件",
            subtitle = "MP4 / MOV / MKV 等",
            fileName = picked?.name,
            onClick = { picker.launch(arrayOf("video/*")) },
        )
        PrimaryActionButton(
            text = "提取音频",
            enabled = picked != null,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val name = extractAudio(context, file)
                            result = UiResult("已保存到 音乐/工具箱：$name", false)
                        } catch (t: Throwable) {
                            result = UiResult("提取失败：${t.describe()}", true)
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

private suspend fun extractAudio(
    context: Context,
    picked: MediaFiles.PickedFile,
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val input = File(work, "input${MediaFiles.extensionFor(context, picked)}")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        val output = File(work, "audio.m4a")
        var result = FFmpegRunner.run(
            "-y -i ${input.absolutePath} -vn -map 0:a:0 -c:a copy -movflags +faststart ${output.absolutePath}",
        )
        if (result.isFailure) {
            result = FFmpegRunner.run(
                "-y -i ${input.absolutePath} -vn -map 0:a:0 -c:a aac -b:a 256k -movflags +faststart ${output.absolutePath}",
            )
        }
        result.getOrThrow()
        if (!output.exists() || output.length() == 0L) {
            error("没有提取到音轨")
        }
        val name = "${MediaFiles.baseName(picked.name)}_audio.m4a"
        MediaFiles.saveFile(
            context = context,
            source = output,
            mime = "audio/mp4",
            directory = Environment.DIRECTORY_MUSIC,
            displayName = name,
        )
        name
    } finally {
        work.deleteRecursively()
    }
}

@Composable
fun ExportFramesScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
    replaceToken: Int = 0,
    onPickedStateChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var meta by remember { mutableStateOf<VideoMeta?>(null) }
    var positionMs by remember { mutableStateOf(0L) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var filmstripFrames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var png by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }
    val retrieverState = remember { mutableStateOf<MediaMetadataRetriever?>(null) }
    val frameMutex = remember { Mutex() }

    DisposableEffect(Unit) {
        onDispose {
            retrieverState.value?.release()
            retrieverState.value = null
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            meta = null
            positionMs = 0L
            preview = null
            filmstripFrames = emptyList()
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
        val file = picked
        if (file == null) {
            filmstripFrames = emptyList()
            return@LaunchedEffect
        }
        retrieverState.value?.release()
        retrieverState.value = null
        filmstripFrames = emptyList()
        try {
            meta = loadVideoMeta(context, file)
            retrieverState.value = withContext(Dispatchers.IO) {
                runCatching {
                    MediaMetadataRetriever().apply { setDataSource(context, file.uri) }
                }.getOrNull()
            }
        } catch (t: Throwable) {
            result = UiResult("读取视频失败：${t.describe()}", true)
        }
        filmstripFrames = runCatching { generateFilmstrip(context, file, 8) }.getOrDefault(emptyList())
    }

    val frameRetriever = retrieverState.value
    LaunchedEffect(picked?.uri, meta, positionMs, frameRetriever) {
        val videoMeta = meta ?: return@LaunchedEffect
        val retriever = frameRetriever ?: return@LaunchedEffect
        if (preview == null) previewLoading = true
        val safeTime = positionMs.coerceIn(0L, (videoMeta.durationMs - 1).coerceAtLeast(0L))
        val bitmap = withContext(Dispatchers.IO) {
            frameMutex.withLock {
                runCatching {
                    retriever.getFrameAtTime(
                        safeTime * 1000,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                    )
                }.getOrNull()
            }
        }
        if (bitmap != null) {
            preview = bitmap.asImageBitmap()
        }
        previewLoading = false
    }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val previewMaxHeight = (maxHeight - 216.dp).coerceAtLeast(120.dp)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (picked == null) {
                    PickFileCard(
                        title = "选择视频文件",
                        subtitle = "",
                        fileName = null,
                        onClick = { picker.launch(arrayOf("video/*")) },
                    )
                }

                val videoMeta = meta
                if (picked != null && videoMeta != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewMaxHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        VideoPreviewBox(
                            aspectRatio = videoMeta.displayWidth.toFloat() / videoMeta.displayHeight.toFloat(),
                            maxHeight = previewMaxHeight,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val frame = preview
                            if (frame != null) {
                                Image(
                                    bitmap = frame,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                            if (frame == null && previewLoading) {
                                CircularProgressIndicator(
                                    size = 26.dp,
                                    strokeWidth = 2.dp,
                                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                                        foregroundColor = Color.White,
                                        backgroundColor = Color.Transparent,
                                    ),
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MiuixTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.7f)),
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
                                Text(
                                    text = formatTimeMs(positionMs),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.weight(1f))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MiuixTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                ) {
                                    Text(
                                        text = "共 ${formatTime(videoMeta.durationMs)}",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            ScrubFilmstrip(
                                frames = filmstripFrames,
                                durationMs = videoMeta.durationMs,
                                positionMs = positionMs,
                                onPositionChange = { value ->
                                    positionMs = value.coerceIn(
                                        0L,
                                        (videoMeta.durationMs - 1).coerceAtLeast(0L),
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ExportFormatOption(
                            title = "PNG",
                            selected = png,
                            onClick = { png = true },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        ExportFormatOption(
                            title = "JPG",
                            selected = !png,
                            onClick = { png = false },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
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

        if (picked != null && meta != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MiuixTheme.colorScheme.background)
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 14.dp),
            ) {
                PrimaryActionButton(
                    text = "导出当前帧",
                    enabled = !busy,
                    busy = busy,
                    onClick = {
                        val file = picked
                        if (file != null && !busy) {
                            val current = positionMs
                            scope.launch {
                                busy = true
                                result = null
                                try {
                                    val name = exportSingleFrame(context, file, current, png)
                                    result = UiResult("已保存到 相册/工具箱：$name", false)
                                } catch (t: Throwable) {
                                    result = UiResult("导出失败：${t.describe()}", true)
                                } finally {
                                    busy = false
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

@Composable
private fun ExportFormatOption(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (selected) {
        MiuixTheme.colorScheme.onTertiaryContainer
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MiuixTheme.colorScheme.tertiaryContainer
        } else {
            MiuixTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.dividerLine,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .border(
                        width = 1.5.dp,
                        color = if (selected) {
                            MiuixTheme.colorScheme.onTertiaryContainer
                        } else {
                            MiuixTheme.colorScheme.outline
                        },
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.onTertiaryContainer),
                    )
                }
            }
        }
    }
}

private suspend fun exportSingleFrame(
    context: Context,
    picked: MediaFiles.PickedFile,
    timeMs: Long,
    png: Boolean,
): String = withContext(Dispatchers.IO) {
    val bitmap = loadFrameBitmap(context, picked.uri, timeMs)
        ?: error("无法读取该位置的画面")
    try {
        val stream = ByteArrayOutputStream()
        val format = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (png) 100 else 95
        bitmap.compress(format, quality, stream)
        val ext = if (png) "png" else "jpg"
        val mime = if (png) "image/png" else "image/jpeg"
        val stamp = formatTime(timeMs).replace(":", "-").replace(".", "_")
        val name = "${MediaFiles.baseName(picked.name)}_frame_$stamp.$ext"
        MediaFiles.saveBytes(
            context = context,
            bytes = stream.toByteArray(),
            mime = mime,
            directory = Environment.DIRECTORY_PICTURES,
            displayName = name,
        )
        name
    } finally {
        bitmap.recycle()
    }
}
