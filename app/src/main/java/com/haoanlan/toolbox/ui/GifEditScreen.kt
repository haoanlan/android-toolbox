package com.haoanlan.toolbox.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Environment
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.haoanlan.toolbox.Tool
import com.haoanlan.toolbox.media.FFmpegRunner
import com.haoanlan.toolbox.media.Gifsicle
import com.haoanlan.toolbox.media.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 编辑 GIF 的“施工图”：所有操作只记参数，导出时按 裁剪 → 旋转 → 抽帧/变速/倒放 → 水印 一次算出来。 */
private data class GifEditParams(
    val cropAspectIndex: Int = 0,
    val cropScale: Float = 1f,
    val cropCenterX: Float = 0.5f,
    val cropCenterY: Float = 0.5f,
    val rotate: Int = 0,
    val reverse: Boolean = false,
    val step: Int = 1,
    val speed: Float = 1f,
    val wmText: String = "",
    val wmPosition: Int = 3,
    val wmOpacity: Float = 0.85f,
)

private data class GifCropAspect(val label: String, val aspect: Float?)

private val editCropAspects = listOf(
    GifCropAspect("原图", null),
    GifCropAspect("1:1", 1f),
    GifCropAspect("4:5", 4f / 5f),
    GifCropAspect("16:9", 16f / 9f),
)

private val editTabs = listOf("裁剪", "旋转", "倒放", "帧率", "水印")
private val editRotateOptions = listOf(0 to "0°", 90 to "90°", 180 to "180°", 270 to "270°")
private val editStepOptions = listOf(1 to "全部", 2 to "每 2 帧", 3 to "每 3 帧")
private val editSpeedOptions = listOf(0.5f to "0.5×", 1f to "1×", 2f to "2×")
private val editWmPositions = listOf("左上", "右上", "左下", "右下")

@Composable
private fun GifOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EditPanelLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Composable
fun EditGifScreen(
    tool: Tool,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<MediaFiles.PickedFile?>(null) }
    var source by remember { mutableStateOf<File?>(null) }
    var meta by remember { mutableStateOf<GifMeta?>(null) }
    var version by remember { mutableStateOf(0) }
    var params by remember { mutableStateOf(GifEditParams()) }
    var tab by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UiResult?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            picked = MediaFiles.fromUri(context, uri)
            source = null
            meta = null
            params = GifEditParams()
            tab = 0
            result = null
        }
    }

    LaunchedEffect(picked?.uri) {
        val file = picked ?: return@LaunchedEffect
        busy = true
        try {
            val loaded = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "gif_edit_work")
                dir.deleteRecursively()
                dir.mkdirs()
                val original = File(dir, "original.gif")
                MediaFiles.copyUriToFile(context, file.uri, original)
                val parsed = parseGif(original) ?: error("读取 GIF 失败")
                original to parsed
            }
            source = loaded.first
            meta = loaded.second
            params = GifEditParams()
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
            File(context.cacheDir, "gif_edit_out").deleteRecursively()
        }
    }

    val m = meta
    val src = source
    val videoAspect = if (m != null && m.height > 0) m.width.toFloat() / m.height.toFloat() else 1f
    val cropAspect = editCropAspects.getOrElse(params.cropAspectIndex) { editCropAspects[0] }.aspect ?: videoAspect
    val cropFrame = cropFrameFor(videoAspect, cropAspect, params.cropScale, params.cropCenterX, params.cropCenterY)
    val cropW = if (m != null) (m.width * cropFrame.width).roundToInt().coerceAtLeast(1) else 1
    val cropH = if (m != null) (m.height * cropFrame.height).roundToInt().coerceAtLeast(1) else 1
    val sideways = params.rotate == 90 || params.rotate == 270
    val outW = if (sideways) cropH else cropW
    val outH = if (sideways) cropW else cropH
    val outAspect = outW.toFloat() / outH.toFloat()
    val outFrames = if (m != null) (m.frames + params.step - 1) / params.step else 0
    val outMs = if (m != null) {
        val cs = (0 until m.frames step params.step).sumOf { index -> m.delays.getOrElse(index) { 0 } }
        cs * 10f / params.speed
    } else 0f

    FeatureColumn(modifier = modifier) {
        PickFileCard(
            title = "选择 GIF 文件",
            subtitle = "",
            fileName = picked?.name,
            onClick = { if (!busy) picker.launch(arrayOf("image/gif")) },
        )

        if (picked != null && m != null && src != null) {
            // 裁剪时显示原图 + 裁剪框；其余情况显示裁剪/旋转后的结果（Compose 变换，不重新编码）
            val cropping = tab == 0
            VideoPreviewBox(
                aspectRatio = if (cropping) videoAspect else outAspect,
                modifier = Modifier.fillMaxWidth(),
                maxHeight = 240.dp,
            ) {
                if (cropping) {
                    GifPreviewView(file = src, version = version, modifier = Modifier.fillMaxSize())
                    CropOverlay(
                        videoAspect = videoAspect,
                        cropAspect = cropAspect,
                        cropScale = params.cropScale,
                        cropCenterX = params.cropCenterX,
                        cropCenterY = params.cropCenterY,
                        onCropChange = { scale, cx, cy ->
                            params = params.copy(cropScale = scale, cropCenterX = cx, cropCenterY = cy)
                        },
                    )
                } else {
                    GifMatrixPreview(
                        file = src,
                        version = version,
                        srcWidth = m.width,
                        srcHeight = m.height,
                        crop = cropFrame,
                        rotate = params.rotate,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (params.wmText.isNotBlank()) {
                        GifWatermarkPreview(
                            text = params.wmText,
                            position = params.wmPosition,
                            opacity = params.wmOpacity,
                        )
                    }
                }
            }

            Text(
                text = "$outW × $outH · $outFrames 帧 · ${formatGifSeconds(outMs)}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )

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
                    editTabs.forEachIndexed { index, label ->
                        GifTabButton(
                            label = label,
                            selected = tab == index,
                            onClick = { if (!busy) tab = index },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp),
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MiuixTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (tab) {
                        0 -> {
                            EditPanelLabel("裁剪比例")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                editCropAspects.forEachIndexed { index, option ->
                                    GifOptionChip(
                                        label = option.label,
                                        selected = params.cropAspectIndex == index,
                                        onClick = {
                                            if (!busy) {
                                                params = params.copy(
                                                    cropAspectIndex = index,
                                                    cropScale = 1f,
                                                    cropCenterX = 0.5f,
                                                    cropCenterY = 0.5f,
                                                )
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            EditPanelLabel("在预览上拖动四角改变大小，拖动框内移动位置")
                        }
                        1 -> {
                            EditPanelLabel("旋转角度")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                editRotateOptions.forEach { (angle, label) ->
                                    GifOptionChip(
                                        label = label,
                                        selected = params.rotate == angle,
                                        onClick = { if (!busy) params = params.copy(rotate = angle) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        2 -> {
                            EditPanelLabel("播放顺序")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(false to "顺序播放", true to "倒放").forEach { (reverse, label) ->
                                    GifOptionChip(
                                        label = label,
                                        selected = params.reverse == reverse,
                                        onClick = { if (!busy) params = params.copy(reverse = reverse) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        3 -> {
                            EditPanelLabel("保留帧")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                editStepOptions.forEach { (step, label) ->
                                    GifOptionChip(
                                        label = label,
                                        selected = params.step == step,
                                        onClick = { if (!busy) params = params.copy(step = step) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            EditPanelLabel("播放速度")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                editSpeedOptions.forEach { (speed, label) ->
                                    GifOptionChip(
                                        label = label,
                                        selected = params.speed == speed,
                                        onClick = { if (!busy) params = params.copy(speed = speed) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            EditPanelLabel("抽帧和变速在导出时生效，上面的帧数/时长已按此估算")
                        }
                        else -> {
                            TextField(
                                value = params.wmText,
                                onValueChange = { params = params.copy(wmText = it) },
                                label = "水印文字",
                                singleLine = true,
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            EditPanelLabel("位置")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                editWmPositions.forEachIndexed { index, label ->
                                    GifOptionChip(
                                        label = label,
                                        selected = params.wmPosition == index,
                                        onClick = { if (!busy) params = params.copy(wmPosition = index) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    EditPanelLabel("不透明度")
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = "${(params.wmOpacity * 100).roundToInt()}%",
                                        fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = params.wmOpacity,
                                    onValueChange = { params = params.copy(wmOpacity = it) },
                                    valueRange = 0.2f..1f,
                                    enabled = !busy,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            if (params != GifEditParams()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Surface(
                        onClick = {
                            if (!busy) {
                                params = GifEditParams()
                                tab = 0
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MiuixTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MiuixTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = "还原全部修改",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            PrimaryActionButton(
                text = "导出 GIF",
                enabled = !busy,
                busy = busy,
                onClick = {
                    val current = src
                    val parsed = m
                    val snapshot = params
                    if (current != null && parsed != null && !busy) {
                        scope.launch {
                            busy = true
                            result = null
                            try {
                                val out = exportEditedGif(context, current, parsed, snapshot)
                                val name = "${MediaFiles.baseName(picked?.name ?: "gif")}_编辑.gif"
                                withContext(Dispatchers.IO) {
                                    MediaFiles.saveFile(
                                        context = context,
                                        source = out,
                                        mime = "image/gif",
                                        directory = Environment.DIRECTORY_PICTURES,
                                        displayName = name,
                                    )
                                }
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
    ResultDialog(result = result, onDismiss = { result = null })
}

private fun formatGifSeconds(ms: Float): String {
    val seconds = ms / 1000f
    return if (seconds >= 10f) "%.0f 秒".format(seconds) else "%.1f 秒".format(seconds)
}

private class MatrixImageView(context: Context) : ImageView(context) {
    var reapplyMatrix: (() -> Unit)? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        reapplyMatrix?.invoke()
    }
}

/**
 * 预览用 ImageView 的矩阵把「裁剪 + 旋转」画出来：不改文件、不重编码，改参数立刻生效。
 */
@Composable
private fun GifMatrixPreview(
    file: File,
    version: Int,
    srcWidth: Int,
    srcHeight: Int,
    crop: CropFrame,
    rotate: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var drawable by remember(file, version) { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(file, version) {
        drawable = withContext(Dispatchers.IO) { loadGifDrawable(context, file) }
    }
    AndroidView(
        factory = { ctx ->
            MatrixImageView(ctx).apply { scaleType = ImageView.ScaleType.MATRIX }
        },
        update = { view ->
            view.setImageDrawable(drawable)
            (drawable as? AnimatedImageDrawable)?.start()
            val apply = {
                val vw = view.width.toFloat()
                val vh = view.height.toFloat()
                if (vw > 0f && vh > 0f && srcWidth > 0 && srcHeight > 0) {
                    val cx = (crop.left + crop.width / 2f) * srcWidth
                    val cy = (crop.top + crop.height / 2f) * srcHeight
                    val cw = crop.width * srcWidth
                    val ch = crop.height * srcHeight
                    val rot = ((rotate % 360) + 360) % 360
                    val outW = if (rot == 90 || rot == 270) ch else cw
                    val outH = if (rot == 90 || rot == 270) cw else ch
                    val scale = minOf(vw / outW, vh / outH)
                    val matrix = Matrix()
                    matrix.postTranslate(-cx, -cy)
                    matrix.postRotate(rot.toFloat())
                    matrix.postScale(scale, scale)
                    matrix.postTranslate(vw / 2f, vh / 2f)
                    view.imageMatrix = matrix
                }
            }
            view.reapplyMatrix = apply
            apply()
        },
        modifier = modifier,
    )
}

@Composable
private fun BoxScope.GifWatermarkPreview(
    text: String,
    position: Int,
    opacity: Float,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(6.dp),
    ) {
        val fontSize = (maxWidth.value * 0.065f).sp
        val align = when (position) {
            0 -> Alignment.TopStart
            1 -> Alignment.TopEnd
            2 -> Alignment.BottomStart
            else -> Alignment.BottomEnd
        }
        Text(
            text = text,
            modifier = Modifier.align(align),
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = opacity),
            maxLines = 1,
        )
    }
}

/**
 * 从原图一次算完：裁剪（原图方向）→ 旋转 → 抽帧 / 变速 / 倒放 → 水印。
 * 前四步一条 gifsicle 命令，水印再走一次 ffmpeg。
 */
private suspend fun exportEditedGif(
    context: Context,
    source: File,
    meta: GifMeta,
    params: GifEditParams,
): File = withContext(Dispatchers.IO) {
    val work = MediaFiles.newWorkDir(context)
    try {
        val staged = File(work, "stage.gif")
        val videoAspect = meta.width.toFloat() / meta.height.toFloat()
        val cropAspect = editCropAspects.getOrElse(params.cropAspectIndex) { editCropAspects[0] }.aspect ?: videoAspect
        val frame = cropFrameFor(videoAspect, cropAspect, params.cropScale, params.cropCenterX, params.cropCenterY)
        val x = (frame.left * meta.width).roundToInt().coerceIn(0, meta.width - 1)
        val y = (frame.top * meta.height).roundToInt().coerceIn(0, meta.height - 1)
        val w = (frame.width * meta.width).roundToInt().coerceIn(1, meta.width - x)
        val h = (frame.height * meta.height).roundToInt().coerceIn(1, meta.height - y)
        val fullCrop = x == 0 && y == 0 && w == meta.width && h == meta.height

        val args = mutableListOf("-O3")
        if (!fullCrop) args += listOf("--crop", "$x,$y+${w}x${h}")
        if (params.rotate != 0) args += "--rotate-${params.rotate}"
        args += source.absolutePath
        if (params.step > 1 || params.reverse || params.speed != 1f) {
            val indices = (0 until meta.frames step params.step).toList()
                .let { if (params.reverse) it.reversed() else it }
            indices.forEach { index ->
                val raw = meta.delays.getOrElse(index) { 0 }
                val delay = if (params.speed == 1f) raw else (raw / params.speed).roundToInt().coerceAtLeast(2)
                args += "-d"
                args += delay.toString()
                args += "#$index"
            }
        }
        args += listOf("--output", staged.absolutePath)
        Gifsicle.run(context, *args.toTypedArray()).getOrThrow()
        if (!staged.exists() || staged.length() == 0L) error("没有生成 GIF")

        val text = params.wmText.trim()
        val finalInWork = if (text.isEmpty()) {
            staged
        } else {
            val withWatermark = File(work, "final.gif")
            applyWatermarkToGif(context, staged, withWatermark, text, params.wmPosition, params.wmOpacity)
            withWatermark
        }

        val outDir = File(context.cacheDir, "gif_edit_out")
        outDir.deleteRecursively()
        outDir.mkdirs()
        val out = File(outDir, "result.gif")
        finalInWork.copyTo(out, overwrite = true)
        out
    } finally {
        work.deleteRecursively()
    }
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
