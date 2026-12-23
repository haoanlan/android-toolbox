package com.haoanlan.toolbox.ui

import android.content.Context
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
fun FrameInterpolationScreen(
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
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Text(
                text = "输出 60fps · 保持原分辨率和时长 · 保留原音轨\n处理时间取决于视频长度，视频较长时需要多等一会儿。",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PrimaryActionButton(
            text = if (busy) "补帧处理中…" else "补帧到 60fps",
            enabled = picked != null,
            busy = busy,
            onClick = {
                val file = picked
                if (file != null && !busy) {
                    scope.launch {
                        busy = true
                        result = null
                        try {
                            val name = interpolateTo60(context, file)
                            result = UiResult("已保存到 视频/工具箱：$name", false)
                        } catch (t: Throwable) {
                            result = UiResult("补帧失败：${t.describe()}", true)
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

private suspend fun interpolateTo60(
    context: Context,
    picked: MediaFiles.PickedFile,
): String = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val input = File(work, "input${MediaFiles.extensionFor(context, picked)}")
        MediaFiles.copyUriToFile(context, picked.uri, input)
        val output = File(work, "output.mp4")
        val filter = "minterpolate=fps=60:mi_mode=mci:mc_mode=aobmc:me_mode=bidir:vsbmc=1"
        val command = "-y -i ${input.absolutePath} -vf $filter -map 0:v:0 -map 0:a? " +
            "-c:v mpeg4 -q:v 3 -pix_fmt yuv420p -c:a copy -movflags +faststart ${output.absolutePath}"
        FFmpegRunner.run(command).getOrThrow()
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
