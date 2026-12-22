package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.local.CallThemePreset
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.CallEndCrimson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

data class CallThemePalette(
    val topColor: Color,
    val midColor: Color,
    val bottomColor: Color,
    val primaryGlow: Color,
    val secondaryGlow: Color,
)

object CallThemePalettes {
    fun of(preset: CallThemePreset): CallThemePalette = when (preset) {
        CallThemePreset.MIDNIGHT -> CallThemePalette(
            topColor = Color(0xFF0A1020),
            midColor = Color(0xFF080A0F),
            bottomColor = Color(0xFF050608),
            primaryGlow = Color(0xFF3B82F6),
            secondaryGlow = Color(0xFF10B981),
        )
        CallThemePreset.AURORA -> CallThemePalette(
            topColor = Color(0xFF052E2B),
            midColor = Color(0xFF071A24),
            bottomColor = Color(0xFF050A14),
            primaryGlow = Color(0xFF14B8A6),
            secondaryGlow = Color(0xFF38BDF8),
        )
        CallThemePreset.SUNSET -> CallThemePalette(
            topColor = Color(0xFF3B0D2B),
            midColor = Color(0xFF1E0B1A),
            bottomColor = Color(0xFF0C070E),
            primaryGlow = Color(0xFFEC4899),
            secondaryGlow = Color(0xFFF59E0B),
        )
        CallThemePreset.OCEAN -> CallThemePalette(
            topColor = Color(0xFF0B254A),
            midColor = Color(0xFF071429),
            bottomColor = Color(0xFF040914),
            primaryGlow = Color(0xFF2563EB),
            secondaryGlow = Color(0xFF06B6D4),
        )
        CallThemePreset.AMETHYST -> CallThemePalette(
            topColor = Color(0xFF28104E),
            midColor = Color(0xFF130926),
            bottomColor = Color(0xFF080512),
            primaryGlow = Color(0xFF8B5CF6),
            secondaryGlow = Color(0xFFD946EF),
        )
        CallThemePreset.CRIMSON -> CallThemePalette(
            topColor = Color(0xFF3B0B19),
            midColor = Color(0xFF1B070E),
            bottomColor = Color(0xFF0B0508),
            primaryGlow = Color(0xFFF43F5E),
            secondaryGlow = Color(0xFFEA580C),
        )
        CallThemePreset.CUSTOM_PHOTO -> CallThemePalette(
            topColor = Color(0xFF0E131E),
            midColor = Color(0xFF090C12),
            bottomColor = Color(0xFF05070A),
            primaryGlow = Color(0xFF3B82F6),
            secondaryGlow = Color(0xFF10B981),
        )
    }

    val curatedPresets: List<CallThemePreset> = listOf(
        CallThemePreset.MIDNIGHT,
        CallThemePreset.AURORA,
        CallThemePreset.OCEAN,
        CallThemePreset.AMETHYST,
        CallThemePreset.SUNSET,
        CallThemePreset.CRIMSON,
    )
}

@Composable
fun rememberDecodedWallpaper(path: String, maxDimensionPx: Int = 1280): ImageBitmap? {
    var bitmap by remember(path, maxDimensionPx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path, maxDimensionPx) {
        bitmap = if (path.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                decodeSampledBitmap(path, maxDimensionPx)?.asImageBitmap()
            }
        }
    }
    return bitmap
}

private fun decodeSampledBitmap(path: String, maxDim: Int): Bitmap? {
    val file = File(path)
    if (!file.exists() || !file.isFile) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val outW = bounds.outWidth
        val outH = bounds.outHeight
        if (outW <= 0 || outH <= 0) return null
        var sample = 1
        while ((outW / sample) > maxDim || (outH / sample) > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.getOrNull()
}

/**
 * Full-bleed animated gradient or blurred custom-photo backdrop used by both ActiveCallScreen
 * and the live preview inside CallThemeStudioSheet.
 */
@Composable
fun CallScreenBackground(
    preset: CallThemePreset,
    wallpaperPath: String,
    blurDp: Float,
    dimAlpha: Float,
    isRinging: Boolean,
    isRecording: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = CallThemePalettes.of(preset)
    val wallpaperBitmap = if (preset == CallThemePreset.CUSTOM_PHOTO) {
        rememberDecodedWallpaper(wallpaperPath)
    } else {
        null
    }

    val motion = rememberInfiniteTransition(label = "call_bg_motion")
    val drift by motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "call_bg_drift",
    )

    Box(modifier = modifier.fillMaxSize()) {
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = "Call screen wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurDp > 0.5f) Modifier.blur(blurDp.dp) else Modifier),
            )
            // Adaptive dark gradient scrim so caller text & action pills stay razor-legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = (dimAlpha * 0.85f).coerceIn(0.1f, 0.8f)),
                                Color.Black.copy(alpha = dimAlpha.coerceIn(0.15f, 0.78f)),
                                Color.Black.copy(alpha = (dimAlpha + 0.22f).coerceIn(0.32f, 0.90f)),
                            ),
                        ),
                    ),
            )
            if (isRecording) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFEF4444).copy(alpha = 0.08f)),
                )
            }
        } else {
            // Layered atmospheric gradient mesh with softly drifting dual radial orbs
            val orb1Color = when {
                isRecording -> Color(0xFFEF4444)
                isRinging && preset == CallThemePreset.MIDNIGHT -> CallAcceptEmerald
                else -> palette.primaryGlow
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.topColor, palette.midColor, palette.bottomColor),
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            orb1Color.copy(alpha = if (isRinging) 0.28f else 0.22f),
                            Color.Transparent,
                        ),
                        center = Offset(
                            x = size.width * (0.45f + 0.14f * drift),
                            y = size.height * (0.24f + 0.06f * drift),
                        ),
                        radius = size.minDimension * 0.88f,
                    ),
                    center = Offset(
                        x = size.width * (0.45f + 0.14f * drift),
                        y = size.height * (0.24f + 0.06f * drift),
                    ),
                    radius = size.minDimension * 0.88f,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.secondaryGlow.copy(alpha = 0.18f),
                            Color.Transparent,
                        ),
                        center = Offset(
                            x = size.width * (0.78f - 0.28f * drift),
                            y = size.height * (0.74f - 0.10f * drift),
                        ),
                        radius = size.minDimension * 0.78f,
                    ),
                    center = Offset(
                        x = size.width * (0.78f - 0.28f * drift),
                        y = size.height * (0.74f - 0.10f * drift),
                    ),
                    radius = size.minDimension * 0.78f,
                )
            }
        }
    }
}

/**
 * Compact preview swatch thumbnail reused inside Settings and CallThemeStudioSheet.
 */
@Composable
fun CallThemeThumbnail(
    preset: CallThemePreset,
    wallpaperPath: String,
    modifier: Modifier = Modifier,
) {
    val palette = CallThemePalettes.of(preset)
    val bmp = if (preset == CallThemePreset.CUSTOM_PHOTO) {
        rememberDecodedWallpaper(wallpaperPath, maxDimensionPx = 220)
    } else {
        null
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.primaryGlow, palette.topColor, palette.secondaryGlow),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = preset.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (preset == CallThemePreset.CUSTOM_PHOTO) {
            Icon(
                imageVector = Icons.Filled.Photo,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Modern bidirectional slide-to-answer pill dock:
 * Drag right to Pick up (emerald), drag left to Hang up (crimson), with shimmering chevrons,
 * spring snap-back, and haptic threshold tick.
 */
@Composable
fun SlideToAnswerDock(
    onHangUp: () -> Unit,
    onPickUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val offsetX = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    val shimmer = rememberInfiniteTransition(label = "slider_shimmer")
    val arrowPhase by shimmer.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "slider_arrow_phase",
    )
    val wobble by shimmer.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(
            animation = tween(260, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "slider_thumb_wobble",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Answer call") {
                            onPickUp()
                            true
                        },
                        CustomAccessibilityAction("Decline call") {
                            onHangUp()
                            true
                        },
                    )
                },
        ) {
            val trackWidthPx = with(density) { maxWidth.toPx() }
            val thumbSizeDp = 66.dp
            val thumbSizePx = with(density) { thumbSizeDp.toPx() }
            val edgePaddingPx = with(density) { 7.dp.toPx() }
            val maxDragPx = ((trackWidthPx - thumbSizePx) / 2f - edgePaddingPx).coerceAtLeast(40f)
            val progress = (offsetX.value / maxDragPx).coerceIn(-1f, 1f)
            val absProgress = abs(progress)

            val trackColor = when {
                progress > 0.08f -> CallAcceptEmerald.copy(alpha = 0.16f + 0.34f * progress)
                progress < -0.08f -> CallEndCrimson.copy(alpha = 0.16f + 0.34f * (-progress))
                else -> Color.White.copy(alpha = 0.10f)
            }
            val thumbColor = when {
                progress > 0.35f -> CallAcceptEmerald
                progress < -0.35f -> CallEndCrimson
                else -> Color.White
            }
            val thumbIconTint = if (absProgress > 0.35f) Color.White else Color(0xFF0F172A)

            Surface(
                shape = RoundedCornerShape(50),
                color = trackColor,
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 1.dp,
                        color = when {
                            progress > 0.25f -> CallAcceptEmerald.copy(alpha = 0.65f)
                            progress < -0.25f -> CallEndCrimson.copy(alpha = 0.65f)
                            else -> Color.White.copy(alpha = 0.18f)
                        },
                        shape = RoundedCornerShape(50),
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    // Left decline cue & animated arrows
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .alpha((1f - (progress.coerceAtLeast(0f) * 1.4f)).coerceIn(0.25f, 1f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(CallEndCrimson.copy(alpha = 0.24f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CallEnd,
                                contentDescription = "Decline",
                                tint = Color(0xFFFFB4B4),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(Modifier.size(4.dp))
                        for (i in 2 downTo 0) {
                            val a = (((arrowPhase * 3f) - i) % 3f + 3f) % 3f
                            val chevronAlpha = (1f - a / 2.4f).coerceIn(0.18f, 0.85f)
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = Color(0xFFFFB4B4).copy(alpha = chevronAlpha),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Right answer cue & animated arrows
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .alpha((1f - ((-progress).coerceAtLeast(0f) * 1.4f)).coerceIn(0.25f, 1f)),
                    ) {
                        for (i in 0..2) {
                            val a = (((arrowPhase * 3f) - i) % 3f + 3f) % 3f
                            val chevronAlpha = (1f - a / 2.4f).coerceIn(0.18f, 0.85f)
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color(0xFFA7F3D0).copy(alpha = chevronAlpha),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.size(4.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(CallAcceptEmerald.copy(alpha = 0.24f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = "Answer",
                                tint = Color(0xFFA7F3D0),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    // Draggable centered thumb
                    Surface(
                        shape = CircleShape,
                        color = thumbColor,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                            .size(thumbSizeDp)
                            .pointerInput(maxDragPx) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (triggered) return@detectHorizontalDragGestures
                                        val current = offsetX.value
                                        val threshold = maxDragPx * 0.72f
                                        when {
                                            current >= threshold -> {
                                                triggered = true
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                scope.launch {
                                                    offsetX.animateTo(maxDragPx, tween(110))
                                                    onPickUp()
                                                }
                                            }
                                            current <= -threshold -> {
                                                triggered = true
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                scope.launch {
                                                    offsetX.animateTo(-maxDragPx, tween(110))
                                                    onHangUp()
                                                }
                                            }
                                            else -> {
                                                scope.launch {
                                                    offsetX.animateTo(
                                                        0f,
                                                        spring(
                                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                                            stiffness = Spring.StiffnessMedium,
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        scope.launch {
                                            offsetX.animateTo(
                                                0f,
                                                spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                            )
                                        }
                                    },
                                    onHorizontalDrag = { _, dragAmount ->
                                        if (!triggered) {
                                            scope.launch {
                                                val next = (offsetX.value + dragAmount).coerceIn(-maxDragPx, maxDragPx)
                                                val wasOver = abs(offsetX.value) >= maxDragPx * 0.72f
                                                val nowOver = abs(next) >= maxDragPx * 0.72f
                                                if (!wasOver && nowOver) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                offsetX.snapTo(next)
                                            }
                                        }
                                    },
                                )
                            }
                            .testTag("active_call_slide_thumb"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (progress < -0.35f) Icons.Filled.CallEnd else Icons.Filled.Call,
                                contentDescription = "Slide left to decline or right to answer",
                                tint = thumbIconTint,
                                modifier = Modifier
                                    .size(28.dp)
                                    .rotate(if (absProgress < 0.1f) wobble else 0f),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "← Decline",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFFFB4B4).copy(alpha = 0.85f),
            )
            Text(
                text = "Answer →",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFA7F3D0).copy(alpha = 0.85f),
            )
        }
    }
}
