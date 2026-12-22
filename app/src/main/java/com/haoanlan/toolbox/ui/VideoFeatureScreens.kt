package com.haoanlan.toolbox.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.media.FFmpegRunner
import com.haoanlan.toolbox.media.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        result?.let { StatusBanner(text = it.text, error = it.error) }
    }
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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var intervalMs by rememberSaveable { mutableIntStateOf(1000) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            result = null
        }
    }
    val intervals = listOf(500 to "0.5 秒", 1000 to "1 秒", 2000 to "2 秒")

    FeatureColumn(modifier = modifier) {
        Text(
            text = tool.summary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PickFileCard(
            title = "选择视频文件",
            subtitle = "MP4 / MOV / MKV 等",
            fileName = picked?.name,
            onClick = { picker.launch(arrayOf("video/*")) },
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "导出间隔",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                intervals.forEachIndexed { index, (ms, label) ->
                    SegmentedButton(
                        selected = intervalMs == ms,
                        onClick = { intervalMs = ms },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = intervals.size),
                        modifier = Modifier.weight(1f),
                        icon = {},
                    ) {
                        Text(label, fontSize = 12.sp)
                    }
                }
            }
        }
        PrimaryActionButton(
            text = "导出帧",
            enabled = picked != null,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val count = exportFrames(context, file, intervalMs.toLong())
                            result = UiResult("已导出 $count 张到 相册/工具箱", false)
                        } catch (t: Throwable) {
                            result = UiResult("导出失败：${t.describe()}", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
        if (busy) {
            Text(
                text = "正在解码画面并保存…",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        result?.let { StatusBanner(text = it.text, error = it.error) }
    }
}

private suspend fun exportFrames(
    context: Context,
    picked: MediaFiles.PickedFile,
    intervalMs: Long,
): Int = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, picked.uri)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?: error("无法读取视频时长")
        if (durationMs <= 0L) error("视频时长为 0")
        val total = ((durationMs + intervalMs - 1) / intervalMs).toInt()
        if (total > 120) {
            error("间隔太小，会导出 $total 张，超过 120 张上限")
        }
        val base = MediaFiles.baseName(picked.name)
        var saved = 0
        var time = 0L
        while (time < durationMs) {
            val bitmap = retriever.getFrameAtTime(
                time * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST,
            ) ?: retriever.getFrameAtTime(
                time * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            )
            if (bitmap != null) {
                try {
                    val stream = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)
                    MediaFiles.saveBytes(
                        context = context,
                        bytes = stream.toByteArray(),
                        mime = "image/jpeg",
                        directory = Environment.DIRECTORY_PICTURES,
                        displayName = "${base}_${String.format("%03d", saved + 1)}.jpg",
                    )
                    saved++
                } finally {
                    bitmap.recycle()
                }
            }
            time += intervalMs
        }
        if (saved == 0) error("没有导出到画面")
        saved
    } finally {
        retriever.release()
    }
}
