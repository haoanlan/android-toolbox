package com.haoanlan.toolbox.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.tabler.outline.R as TablerOutline
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.LocalDismissState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlin.math.roundToInt

data class UiResult(val text: String, val error: Boolean)

fun Throwable.describe(): String {
    return message?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(180)
        ?: "操作失败"
}

@Composable
fun FeatureColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
fun PickFileCard(
    title: String,
    subtitle: String,
    fileName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainer,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(14.dp),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(TablerOutline.drawable.tabler_ic_upload_outline),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colors.onPrimaryContainer),
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                val detail = fileName ?: subtitle
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = detail,
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "选择",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
            )
        }
    }
}

@Composable
fun ResultDialog(
    result: UiResult?,
    onDismiss: () -> Unit,
) {
    val current = result ?: UiResult("", false)
    val raw = current.text
    val splitAt = raw.indexOf('：')
    val headline = if (splitAt > 0) raw.substring(0, splitAt) else raw
    val detail = if (splitAt > 0) raw.substring(splitAt + 1) else null
    val summary = if (detail.isNullOrBlank()) headline else "$headline\n$detail"

    WindowDialog(
        show = result != null,
        title = if (current.error) "操作失败" else "操作完成",
        summary = summary,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismiss,
    ) {
        val colors = MiuixTheme.colorScheme
        val dismiss = LocalDismissState.current
        Button(
            onClick = { dismiss?.invoke() ?: onDismiss() },
            modifier = Modifier.fillMaxWidth(),
            colors = if (current.error) {
                ButtonDefaults.buttonColors(
                    color = colors.error,
                    contentColor = colors.onError,
                )
            } else {
                ButtonDefaults.buttonColorsPrimary()
            },
            insideMargin = PaddingValues(vertical = 13.dp, horizontal = 16.dp),
        ) {
            Text(text = "好", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun PrimaryActionButton(
    text: String,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    if (busy && progress != null) {
        // 进度态：按钮底色填充 + 文字反色，跟下载按钮同一套观感
        val shape = RoundedCornerShape(16.dp)
        val primary = MiuixTheme.colorScheme.primary
        val onPrimary = MiuixTheme.colorScheme.onPrimary
        val fraction = progress.coerceIn(0f, 1f)
        val label = "$text ${(fraction * 100).roundToInt().coerceIn(0, 100)}%"
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(shape)
                .background(primary.copy(alpha = 0.18f))
                .border(BorderStroke(1.dp, primary.copy(alpha = 0.5f)), shape),
            contentAlignment = Alignment.Center,
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawWithContent {
                            clipRect(right = size.width * fraction) {
                                this@drawWithContent.drawContent()
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(primary),
                    )
                }
            }
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawWithContent {
                            clipRect(right = size.width * fraction) {
                                this@drawWithContent.drawContent()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onPrimary,
                    )
                }
            }
        }
        return
    }
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColorsPrimary(),
        insideMargin = PaddingValues(vertical = 14.dp, horizontal = 16.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(
                size = 18.dp,
                strokeWidth = 2.dp,
                colors = ProgressIndicatorDefaults.progressIndicatorColors(
                    foregroundColor = MiuixTheme.colorScheme.onPrimary,
                    backgroundColor = Color.Transparent,
                ),
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun StatusBanner(
    text: String,
    error: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val background = if (error) colors.errorContainer else colors.secondaryContainer
    val content = if (error) colors.onErrorContainer else colors.onSurface
    val icon = if (error) {
        TablerOutline.drawable.tabler_ic_alert_circle_outline
    } else {
        TablerOutline.drawable.tabler_ic_check_outline
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = background,
        contentColor = content,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                colorFilter = ColorFilter.tint(content),
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = content,
            )
        }
    }
}

@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = value,
        onValueChange = { input ->
            if (input.length <= 6 && (input.isEmpty() || input.matches(Regex("\\d{0,4}(\\.\\d{0,2})?")))) {
                onValueChange(input)
            }
        },
        label = label,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
