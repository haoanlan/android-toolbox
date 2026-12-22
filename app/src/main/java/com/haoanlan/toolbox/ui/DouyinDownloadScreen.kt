package com.haoanlan.toolbox.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.media.DouyinDownloader
import kotlinx.coroutines.launch

@Composable
fun DouyinDownloadScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    FeatureColumn(modifier = modifier) {
        Text(
            text = "从抖音复制分享链接，粘贴到这里即可保存无水印视频或图集。",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = link,
            onValueChange = { value ->
                link = value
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
            text = "解析并下载",
            enabled = link.isNotBlank() && !busy,
            busy = busy,
            onClick = {
                if (!busy) {
                    val input = link
                    scope.launch {
                        busy = true
                        result = null
                        status = "正在解析分享链接…"
                        try {
                            val media = DouyinDownloader.parse(input)
                            status = if (media.imageUrls.isNotEmpty()) {
                                "正在下载 ${media.imageUrls.size} 张图片…"
                            } else {
                                "正在下载视频…"
                            }
                            val saved = DouyinDownloader.download(context, media)
                            result = if (saved.video) {
                                UiResult("已保存到 视频/工具箱：${saved.names.first()}", false)
                            } else {
                                UiResult(
                                    "已保存到 相册/工具箱：${saved.names.first()} 等 ${saved.names.size} 张",
                                    false,
                                )
                            }
                        } catch (t: Throwable) {
                            result = UiResult("解析失败：${t.describe()}", true)
                        } finally {
                            busy = false
                            status = null
                        }
                    }
                }
            },
        )
        status?.let { message ->
            Text(
                text = message,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    ResultDialog(result = result, onDismiss = { result = null })
}
