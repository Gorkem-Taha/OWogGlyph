package dev.owog.glyph.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.MatrixGeometry
import kotlinx.coroutines.delay

object NothingColors {
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF111113)
    val SurfaceAlt = Color(0xFF1B1B1F)
    val Border = Color(0xFF2B2B31)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextMuted = Color(0xFF9A9AA4)
    val Red = Color(0xFFD71921)
    val LedOff = Color(0xFF1E1E22)
}

/**
 * Circular 25x25 Glyph Matrix preview & interactive touch/drag canvas.
 * Supports optional [onionSkinFrame] ghost overlay and stroke lifecycle callbacks
 * ([onStrokeStart], [onStrokeMove], [onStrokeEnd]) for brush, fill, line, and circle tools.
 */
@Composable
fun GlyphMatrixCanvas(
    frame: GlyphFrame,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    onionSkinFrame: GlyphFrame? = null,
    onPaintPixel: ((x: Int, y: Int) -> Unit)? = null,
    onStrokeStart: ((x: Int, y: Int) -> Unit)? = null,
    onStrokeMove: ((x: Int, y: Int) -> Unit)? = null,
    onStrokeEnd: (() -> Unit)? = null,
) {
    val pixels = remember(frame) { MatrixGeometry.normalizePixels(frame.pixels) }
    val onionPixels = remember(onionSkinFrame) {
        onionSkinFrame?.let { MatrixGeometry.normalizePixels(it.pixels) }
    }
    val latestOnPaint by rememberUpdatedState(onPaintPixel)
    val latestOnStart by rememberUpdatedState(onStrokeStart)
    val latestOnMove by rememberUpdatedState(onStrokeMove)
    val latestOnEnd by rememberUpdatedState(onStrokeEnd)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(Color(0xFF08080A))
            .border(1.5.dp, NothingColors.Border, CircleShape),
    ) {
        val gestureModifier = if (interactive) {
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val cell = MatrixGeometry.mapTouchToCell(
                            offset.x,
                            offset.y,
                            size.width.toFloat(),
                            size.height.toFloat(),
                        )
                        if (cell != null) {
                            if (latestOnStart != null) {
                                latestOnStart?.invoke(cell.first, cell.second)
                                latestOnEnd?.invoke()
                            } else {
                                latestOnPaint?.invoke(cell.first, cell.second)
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    var lastCell: Pair<Int, Int>? = null
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val cell = MatrixGeometry.mapTouchToCell(
                                startOffset.x,
                                startOffset.y,
                                size.width.toFloat(),
                                size.height.toFloat(),
                            )
                            lastCell = cell
                            if (cell != null) {
                                if (latestOnStart != null) {
                                    latestOnStart?.invoke(cell.first, cell.second)
                                } else {
                                    latestOnPaint?.invoke(cell.first, cell.second)
                                }
                            }
                        },
                        onDragEnd = {
                            lastCell = null
                            latestOnEnd?.invoke()
                        },
                        onDragCancel = {
                            lastCell = null
                            latestOnEnd?.invoke()
                        },
                    ) { change, _ ->
                        change.consume()
                        val cell = MatrixGeometry.mapTouchToCell(
                            change.position.x,
                            change.position.y,
                            size.width.toFloat(),
                            size.height.toFloat(),
                        )
                        if (cell != null && cell != lastCell) {
                            lastCell = cell
                            if (latestOnMove != null) {
                                latestOnMove?.invoke(cell.first, cell.second)
                            } else {
                                latestOnPaint?.invoke(cell.first, cell.second)
                            }
                        }
                    }
                }
        } else {
            Modifier.fillMaxSize()
        }

        Canvas(modifier = gestureModifier) {
            val pad = size.minDimension * MatrixGeometry.CANVAS_PADDING_FRACTION
            val usable = size.minDimension - pad * 2f
            val cell = usable / MatrixGeometry.SIZE
            val radius = cell * 0.36f
            val offsetX = (size.width - size.minDimension) * 0.5f + pad
            val offsetY = (size.height - size.minDimension) * 0.5f + pad

            for (y in 0 until MatrixGeometry.SIZE) {
                for (x in 0 until MatrixGeometry.SIZE) {
                    val idx = MatrixGeometry.indexOf(x, y)
                    if (!MatrixGeometry.circularMask[idx]) continue
                    val v = pixels[idx]
                    val ov = onionPixels?.get(idx) ?: 0
                    val cx = offsetX + (x + 0.5f) * cell
                    val cy = offsetY + (y + 0.5f) * cell

                    val color = when {
                        v > 0 -> {
                            val alpha = (0.22f + 0.78f * (v / 255f)).coerceIn(0f, 1f)
                            Color.White.copy(alpha = alpha)
                        }
                        ov > 0 -> {
                            val ghostAlpha = (0.16f + 0.30f * (ov / 255f)).coerceIn(0.12f, 0.46f)
                            NothingColors.Red.copy(alpha = ghostAlpha)
                        }
                        else -> NothingColors.LedOff
                    }
                    if (v > 140) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.14f * (v / 255f)),
                            radius = radius * 1.65f,
                            center = Offset(cx, cy),
                        )
                    }
                    drawCircle(
                        color = color,
                        radius = radius,
                        center = Offset(cx, cy),
                    )
                }
            }
        }
    }
}

/** Auto-playing thumbnail preview of a [GlyphAnimation]. */
@Composable
fun AnimatedGlyphPreview(
    animation: GlyphAnimation,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    onFrameChanged: ((GlyphFrame) -> Unit)? = null,
) {
    var frameIndex by remember(animation.id, animation.frames.size) { mutableIntStateOf(0) }
    val latestOnFrameChanged by rememberUpdatedState(onFrameChanged)

    LaunchedEffect(animation.id, animation.frames, playing) {
        if (!playing || animation.frames.size <= 1) return@LaunchedEffect
        while (true) {
            val safeIdx = frameIndex.coerceIn(0, animation.frames.lastIndex)
            val frame = animation.frames[safeIdx]
            latestOnFrameChanged?.invoke(frame)
            delay(frame.durationMs.toLong().coerceAtLeast(60L))
            if (animation.loop) {
                frameIndex = (safeIdx + 1) % animation.frames.size
            } else if (safeIdx < animation.frames.lastIndex) {
                frameIndex = safeIdx + 1
            } else {
                break
            }
        }
    }

    val currentFrame = animation.frames.getOrNull(frameIndex % animation.frames.size.coerceAtLeast(1))
        ?: GlyphFrame(MatrixGeometry.emptyPixels(), 200)

    GlyphMatrixCanvas(frame = currentFrame, modifier = modifier, interactive = false)
}
