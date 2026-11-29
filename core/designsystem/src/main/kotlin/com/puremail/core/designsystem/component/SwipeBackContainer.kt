package com.puremail.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 叠加页面通用手势容器：
 * - 往右滑动：跟手向右滑动返回上一页，伴随柔和遮罩与弹性回弹；
 * - 往左滑动（当提供 onSwipeLeft 时，如邮件详情页）：滑过阈值松手触发切换下一封邮件。
 */
@Composable
fun SwipeBackContainer(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSwipeLeft: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var leftDragAccumulated by remember { mutableFloatStateOf(0f) }
    var containerWidthPx by remember { mutableFloatStateOf(1080f) }
    val latestOnBack by rememberUpdatedState(onBack)
    val latestOnSwipeLeft by rememberUpdatedState(onSwipeLeft)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width > 0) containerWidthPx = size.width.toFloat()
            },
    ) {
        val progress = (offsetX.value / containerWidthPx).coerceIn(0f, 1f)
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f * (1f - progress))),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .shadow(elevation = if (offsetX.value > 0f) 14.dp else 0.dp)
                .pointerInput(enabled, containerWidthPx) {
                    if (!enabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { leftDragAccumulated = 0f },
                        onDragEnd = {
                            val leftTriggered = latestOnSwipeLeft != null &&
                                offsetX.value <= 0f &&
                                leftDragAccumulated >= (containerWidthPx * 0.22f)
                            leftDragAccumulated = 0f
                            scope.launch {
                                val rightThreshold = containerWidthPx * 0.26f
                                when {
                                    offsetX.value >= rightThreshold -> {
                                        offsetX.animateTo(
                                            targetValue = containerWidthPx,
                                            animationSpec = tween(durationMillis = 160),
                                        )
                                        latestOnBack()
                                    }
                                    leftTriggered -> {
                                        offsetX.snapTo(0f)
                                        latestOnSwipeLeft?.invoke()
                                    }
                                    else -> {
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            leftDragAccumulated = 0f
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (offsetX.value > 0f || dragAmount > 0f) {
                                leftDragAccumulated = 0f
                                val next = (offsetX.value + dragAmount).coerceIn(0f, containerWidthPx)
                                change.consume()
                                scope.launch { offsetX.snapTo(next) }
                            } else if (latestOnSwipeLeft != null && dragAmount < 0f) {
                                leftDragAccumulated += -dragAmount
                                change.consume()
                            }
                        },
                    )
                },
        ) {
            content()
        }
    }
}
