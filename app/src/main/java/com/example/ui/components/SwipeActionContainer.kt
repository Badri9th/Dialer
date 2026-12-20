package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CallAcceptEmerald
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Smooth horizontal swipe wrapper that triggers Call on swipe-right and Message on swipe-left,
 * then springs cleanly back into place without dismissing the row.
 */
@Composable
fun SwipeCallMessageRow(
    onSwipeCall: () -> Unit,
    onSwipeMessage: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val thresholdPx = with(density) { 88.dp.toPx() }
    val maxOffsetPx = with(density) { 126.dp.toPx() }
    val offsetX = remember { Animatable(0f) }
    var triggeredHaptic by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.clip(RoundedCornerShape(16.dp)),
    ) {
        val currentOffset = offsetX.value
        if (abs(currentOffset) > 4f) {
            val isCall = currentOffset > 0f
            val bgColor = if (isCall) CallAcceptEmerald else MaterialTheme.colorScheme.primary
            val progress = (abs(currentOffset) / thresholdPx).coerceIn(0.25f, 1f)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(bgColor.copy(alpha = 0.22f + 0.78f * progress)),
                contentAlignment = if (isCall) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    if (isCall) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "Swipe to call",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Call",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    } else {
                        Text(
                            text = "Message",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Filled.Message,
                            contentDescription = "Swipe to message",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .then(
                    if (enabled) {
                        Modifier.pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { triggeredHaptic = false },
                                onDragEnd = {
                                    val finalOffset = offsetX.value
                                    scope.launch {
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                    if (finalOffset >= thresholdPx) {
                                        onSwipeCall()
                                    } else if (finalOffset <= -thresholdPx) {
                                        onSwipeMessage()
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { offsetX.animateTo(0f) }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    val next = (offsetX.value + dragAmount).coerceIn(-maxOffsetPx, maxOffsetPx)
                                    if (abs(next) > 6f) change.consume()
                                    if (!triggeredHaptic && abs(next) >= thresholdPx) {
                                        triggeredHaptic = true
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    } else if (triggeredHaptic && abs(next) < thresholdPx * 0.85f) {
                                        triggeredHaptic = false
                                    }
                                    scope.launch { offsetX.snapTo(next) }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            content()
        }
    }
}
