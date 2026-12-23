package com.haoanlan.toolbox.ui

import android.content.Context
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.media.MediaFiles
import com.haoanlan.toolbox.media.interp.InterpolationMode
import com.haoanlan.toolbox.media.interp.InterpolationOptions
import com.haoanlan.toolbox.media.interp.InterpolationProgress
import com.haoanlan.toolbox.media.interp.OutputCodec
import com.haoanlan.toolbox.media.interp.Stage
import com.haoanlan.toolbox.media.interp.VideoInterpolator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun FrameInterpolationScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<InterpolationProgress?>(null) }
    var result by remember { mutableStateOf<UiResult?>(null) }
    val cancelFlag = remember { AtomicBoolean(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = MediaFiles.fromUri(context, uri)
            result = null
            progress = null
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
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Text(
                text = "输出 60fps · 保持原分辨率和时长 · 保留原音轨\n首次使用会下载约 28.5 MB 的 RIFE 模型，之后离线可用。",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    val p = progress
                    val percent = ((p?.fraction ?: 0f) * 100f).coerceIn(0f, 100f).toInt()
                    val stageText = when (p?.stage) {
                        null -> "准备补帧…"
                        Stage.DOWNLOADING_MODEL -> "下载 RIFE 模型 $percent%"
                        Stage.PREPARING_MODEL -> "加载 RIFE 模型${p?.backend?.label?.let { "（$it）" } ?: ""}…"
                        Stage.PROCESSING -> "补帧中 $percent%"
                    }
                    Text(
                        text = stageText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    when (p?.stage) {
                        Stage.PROCESSING -> if (p != null && p.etaSeconds >= 0) {
                            Text(
                                text = "已处理 ${p?.framesWritten ?: 0} 帧 · 预计剩余 ${formatEta(p?.etaSeconds ?: 0)}",
                                modifier = Modifier.padding(top = 4.dp),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Stage.DOWNLOADING_MODEL -> Text(
                            text = "模型只需下载一次，可以取消；下载完自动开始补帧",
                            modifier = Modifier.padding(top = 4.dp),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Stage.PREPARING_MODEL -> Text(
                            text = "正在尝试 GPU 加速，失败会自动回退 CPU",
                            modifier = Modifier.padding(top = 4.dp),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        else -> Unit
                    }
                    TextButton(
                        onClick = { cancelFlag.set(true) },
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Text("取消")
                    }
                }
            }
        }
        PrimaryActionButton(
            text = if (busy) "补帧处理中…" else "补帧到 60fps",
            enabled = picked != null,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    cancelFlag.set(false)
                    progress = null
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val name = interpolateTo60(
                                context = context,
                                picked = file,
                                onProgress = { p ->
                                    scope.launch(Dispatchers.Main.immediate) { progress = p }
                                },
                                isCancelled = { cancelFlag.get() },
                            )
                            result = UiResult("已保存到 视频/工具箱：$name", false)
                        } catch (t: Throwable) {
                            if (!cancelFlag.get()) {
                                result = UiResult("补帧失败：${t.describe()}", true)
                            }
                        } finally {
                            busy = false
                            progress = null
                        }
                    }
                }
            },
        )
    }
    ResultDialog(result = result, onDismiss = { result = null })
}

private fun formatEta(seconds: Long): String {
    if (seconds < 60) return "${seconds} 秒"
    return "${seconds / 60} 分 ${seconds % 60} 秒"
}

private suspend fun interpolateTo60(
    context: Context,
    picked: MediaFiles.PickedFile,
    onProgress: (InterpolationProgress) -> Unit,
    isCancelled: () -> Boolean,
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val output = File(work, "output.mp4")
        VideoInterpolator(
            context = context,
            input = picked.uri,
            output = output,
            options = InterpolationOptions(
                mode = InterpolationMode.RIFE,
                codec = OutputCodec.AVC,
                targetFps = 60,
                highQuality = true,
            ),
            onProgress = onProgress,
            isCancelled = isCancelled,
        ).run()
        if (!output.exists() || output.length() == 0L) {
            error("没有生成补帧视频")
        }
        val name = "${MediaFiles.baseName(picked.name)}_60fps.mp4"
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
