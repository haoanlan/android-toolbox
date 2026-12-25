// Copyright 2026, compose-miuix-ui contributors (ported from compose-miuix-ui/miuix example)
// SPDX-License-Identifier: Apache-2.0

package com.haoanlan.toolbox.ui.effect

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.floor

/**
 * 复刻 HyperOS「关于本机」的动态背景（AGSL runtime shader）。
 * 移植自 compose-miuix-ui/miuix 示例工程 example/.../component/effect/（Apache-2.0），
 * 去掉 PAD / 多窗口分支，只保留手机预设。
 *
 * 注意：整个页面只应保留一个实例（放在页面切换容器外层），背景动画状态才能跨 tab 连贯。
 */
@Composable
fun BgEffectBackground(
    dynamicBackground: Boolean,
    darkFraction: Float,
    modifier: Modifier = Modifier,
    bgModifier: Modifier = Modifier,
    isFullSize: Boolean = false,
    effectBackground: Boolean = true,
    isOs3Effect: Boolean = true,
    alpha: () -> Float = { 1f },
    content: @Composable (BoxScope.() -> Unit),
) {
    val shaderSupported = remember { isRuntimeShaderSupported() }
    if (!shaderSupported) {
        Box(modifier = modifier, content = content)
        return
    }
    Box(
        modifier = modifier,
    ) {
        val surface = MiuixTheme.colorScheme.surface
        val deviceType = DeviceType.PHONE
        val painter = remember(isOs3Effect) { BgEffectPainter(isOs3Effect) }

        // darkFraction 随主题切换动画变化，预设每一帧都会不同；避免它重启颜色循环
        val preset = remember(deviceType, darkFraction, isOs3Effect) {
            BgEffectConfig.get(deviceType, isOs3Effect, darkFraction)
        }
        val currentPreset by rememberUpdatedState(preset)

        val colorStage = remember { Animatable(0f) }

        LaunchedEffect(dynamicBackground) {
            if (!dynamicBackground) return@LaunchedEffect

            var targetStage = floor(colorStage.value) + 1f
            while (isActive) {
                delay((currentPreset.colorInterpPeriod * 500).toLong())
                colorStage.animateTo(
                    targetValue = targetStage,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 35f),
                )
                targetStage += 1f
            }
        }

        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .then(bgModifier)
                .bgEffectDraw(
                    painter = painter,
                    preset = preset,
                    deviceType = deviceType,
                    darkFraction = darkFraction,
                    surface = surface,
                    effectBackground = effectBackground,
                    isFullSize = isFullSize,
                    playing = dynamicBackground,
                    colorStage = { colorStage.value },
                    alpha = alpha,
                ),
        )
        content()
    }
}
