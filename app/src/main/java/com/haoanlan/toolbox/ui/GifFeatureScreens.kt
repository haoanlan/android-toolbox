package com.haoanlan.toolbox.ui

import android.content.Context
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import java.io.File

@Composable
fun VideoToGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var startText by rememberSaveable { mutableStateOf("0") }
    var durationText by rememberSaveable { mutableStateOf("4") }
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NumberField(
                value = startText,
                onValueChange = { startText = it },
                label = "开始（秒）",
                modifier = Modifier.weight(1f),
            )
            NumberField(
                value = durationText,
                onValueChange = { durationText = it },
                label = "时长（秒）",
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "480px 宽 · 12 fps · 自动调色板",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PrimaryActionButton(
            text = "生成 GIF",
            enabled = picked != null,
            busy = busy,
            onClick = {
                val file = picked
                val start = startText.toDoubleOrNull()
                val duration = durationText.toDoubleOrNull()
                if (file != null && start != null && duration != null && !busy) {
                    when {
                        start < 0 || duration <= 0 -> result = UiResult("请填写正确的开始时间和时长", true)
                        duration > 30 -> result = UiResult("单次最长支持 30 秒", true)
                        else -> scope.launch {
                            busy = true
                            result = null
                            try {
                                val name = videoToGif(context, file, start, duration)
                                result = UiResult("已保存到 相册/工具箱：$name", false)
                            } catch (t: Throwable) {
                                result = UiResult("生成失败：${t.describe()}", true)
                            } finally {
                                busy = false
                            }
                        }
                    }
                }
            },
        )
        result?.let { StatusBanner(text = it.text, error = it.error) }
    }
}

private suspend fun videoToGif(
    context: Context,
    picked: MediaFiles.PickedFile,
    startSec: Double,
    durationSec: Double,
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val input = File(work, "input${MediaFiles.extensionFor(context, picked)}")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        val output = File(work, "out.gif")
        val filter = "fps=12,scale=480:-2:flags=lanczos,split[s0][s1];[s0]palettegen=max_colors=256[p];[s1][p]paletteuse"
        val command = "-y -ss $startSec -i ${input.absolutePath} -t $durationSec -vf $filter -loop 0 ${output.absolutePath}"
        FFmpegRunner.run(command).getOrThrow()
        if (!output.exists() || output.length() == 0L) {
            error("没有生成 GIF")
        }
        val name = "${MediaFiles.baseName(picked.name)}.gif"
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        result?.let { StatusBanner(text = it.text, error = it.error) }
    }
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
