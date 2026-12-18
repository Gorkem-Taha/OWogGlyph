package dev.owog.glyph.core

import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Core 25x25 circular LED matrix geometry and data model for Nothing Phone (3).
 * Internal pixel brightness is stored in 0..255 (monochrome) and scaled to
 * hardware 0..4095 when pushed to Nothing GlyphMatrixManager.
 */
object MatrixGeometry {
    const val SIZE = 25
    const val PIXEL_COUNT = SIZE * SIZE
    const val MAX_INTERNAL_BRIGHTNESS = 255
    const val MAX_HARDWARE_BRIGHTNESS = 4095
    const val MIN_FRAME_DURATION_MS = 50
    const val MAX_FRAME_DURATION_MS = 10_000

    private const val CENTER = 12.0
    private const val RADIUS = 12.55

    /** Precomputed circular mask matching Nothing Phone (3)'s 25x25 round Glyph Matrix. */
    val circularMask: BooleanArray = BooleanArray(PIXEL_COUNT) { idx ->
        val x = idx % SIZE
        val y = idx / SIZE
        hypot(x - CENTER, y - CENTER) <= RADIUS
    }

    val activeLedCount: Int = circularMask.count { it }

    fun indexOf(x: Int, y: Int): Int = y * SIZE + x

    fun isInside(x: Int, y: Int): Boolean {
        if (x !in 0 until SIZE || y !in 0 until SIZE) return false
        return circularMask[indexOf(x, y)]
    }

    fun toHardwareBrightness(internal: Int, masterPercent: Int = 100): Int {
        val clampedInternal = internal.coerceIn(0, MAX_INTERNAL_BRIGHTNESS)
        val clampedMaster = masterPercent.coerceIn(0, 100)
        if (clampedInternal == 0 || clampedMaster == 0) return 0
        val scaled = (clampedInternal.toDouble() / MAX_INTERNAL_BRIGHTNESS) *
            (clampedMaster.toDouble() / 100.0) * MAX_HARDWARE_BRIGHTNESS
        return scaled.roundToInt().coerceIn(0, MAX_HARDWARE_BRIGHTNESS)
    }

    /**
     * Converts a 25x25 internal 0..255 array to a hardware 0..4095 array,
     * optionally downsampling to [targetLength] (e.g. 13 for Nothing Phone (4a) Pro).
     */
    fun toHardwareFrame(
        pixels: List<Int>,
        masterPercent: Int = 100,
        targetLength: Int = SIZE,
    ): IntArray {
        val normalized = normalizePixels(pixels)
        if (targetLength == SIZE) {
            return IntArray(PIXEL_COUNT) { i ->
                if (!circularMask[i]) 0 else toHardwareBrightness(normalized[i], masterPercent)
            }
        }
        val safeLen = targetLength.coerceAtLeast(1)
        val out = IntArray(safeLen * safeLen)
        val scale = SIZE.toDouble() / safeLen.toDouble()
        for (ty in 0 until safeLen) {
            for (tx in 0 until safeLen) {
                val sx = ((tx + 0.5) * scale).toInt().coerceIn(0, SIZE - 1)
                val sy = ((ty + 0.5) * scale).toInt().coerceIn(0, SIZE - 1)
                val idx = indexOf(sx, sy)
                out[ty * safeLen + tx] =
                    if (!circularMask[idx]) 0 else toHardwareBrightness(normalized[idx], masterPercent)
            }
        }
        return out
    }

    fun normalizePixels(pixels: List<Int>): List<Int> {
        return List(PIXEL_COUNT) { i ->
            val raw = if (i < pixels.size) pixels[i] else 0
            if (circularMask[i]) raw.coerceIn(0, MAX_INTERNAL_BRIGHTNESS) else 0
        }
    }

    fun emptyPixels(): List<Int> = List(PIXEL_COUNT) { 0 }

    const val CANVAS_PADDING_FRACTION = 0.04f

    /**
     * Maps a touch coordinate inside a square canvas (with [CANVAS_PADDING_FRACTION] padding)
     * to a valid circular (x, y) LED cell, or null if outside the circular matrix.
     */
    fun mapTouchToCell(touchX: Float, touchY: Float, canvasWidth: Float, canvasHeight: Float): Pair<Int, Int>? {
        val minDim = minOf(canvasWidth, canvasHeight)
        if (minDim <= 0f) return null
        val pad = minDim * CANVAS_PADDING_FRACTION
        val usable = minDim - pad * 2f
        if (usable <= 0f) return null
        val cell = usable / SIZE
        val offsetX = (canvasWidth - minDim) * 0.5f + pad
        val offsetY = (canvasHeight - minDim) * 0.5f + pad
        val gx = kotlin.math.floor((touchX - offsetX) / cell).toInt()
        val gy = kotlin.math.floor((touchY - offsetY) / cell).toInt()
        return if (isInside(gx, gy)) Pair(gx, gy) else null
    }
}

@Serializable
data class GlyphFrame(
    val pixels: List<Int>,
    val durationMs: Int = 180,
) {
    fun normalized(): GlyphFrame = GlyphFrame(
        pixels = MatrixGeometry.normalizePixels(pixels),
        durationMs = durationMs.coerceIn(
            MatrixGeometry.MIN_FRAME_DURATION_MS,
            MatrixGeometry.MAX_FRAME_DURATION_MS,
        ),
    )

    fun withPixel(x: Int, y: Int, brightness: Int): GlyphFrame {
        if (!MatrixGeometry.isInside(x, y)) return this
        val mutable = MatrixGeometry.normalizePixels(pixels).toMutableList()
        mutable[MatrixGeometry.indexOf(x, y)] =
            brightness.coerceIn(0, MatrixGeometry.MAX_INTERNAL_BRIGHTNESS)
        return copy(pixels = mutable)
    }

    fun mirroredHorizontal(): GlyphFrame {
        val src = MatrixGeometry.normalizePixels(pixels)
        val dst = MutableList(MatrixGeometry.PIXEL_COUNT) { 0 }
        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                val mx = MatrixGeometry.SIZE - 1 - x
                val dstIdx = MatrixGeometry.indexOf(mx, y)
                if (MatrixGeometry.circularMask[dstIdx]) {
                    dst[dstIdx] = src[MatrixGeometry.indexOf(x, y)]
                }
            }
        }
        return copy(pixels = dst)
    }

    fun inverted(): GlyphFrame {
        val src = MatrixGeometry.normalizePixels(pixels)
        val dst = List(MatrixGeometry.PIXEL_COUNT) { i ->
            if (!MatrixGeometry.circularMask[i]) 0 else (MatrixGeometry.MAX_INTERNAL_BRIGHTNESS - src[i])
        }
        return copy(pixels = dst)
    }
}

@Serializable
data class GlyphAnimation(
    val id: String,
    val name: String,
    val description: String = "",
    val author: String = "OWog",
    val category: String = "Custom",
    val frames: List<GlyphFrame>,
    val loop: Boolean = true,
    val builtIn: Boolean = false,
) {
    fun normalized(): GlyphAnimation {
        val safeFrames = if (frames.isEmpty()) {
            listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 250))
        } else {
            frames.map { it.normalized() }
        }
        return copy(
            name = name.trim().ifEmpty { "Untitled" },
            frames = safeFrames,
        )
    }
}

/** Mutable 25x25 drawing helper used to construct presets and text frames cleanly. */
class CanvasBuilder {
    private val grid = IntArray(MatrixGeometry.PIXEL_COUNT)

    fun set(x: Int, y: Int, brightness: Int = 255): CanvasBuilder {
        if (MatrixGeometry.isInside(x, y)) {
            grid[MatrixGeometry.indexOf(x, y)] =
                brightness.coerceIn(0, MatrixGeometry.MAX_INTERNAL_BRIGHTNESS)
        }
        return this
    }

    fun blendMax(x: Int, y: Int, brightness: Int): CanvasBuilder {
        if (MatrixGeometry.isInside(x, y)) {
            val idx = MatrixGeometry.indexOf(x, y)
            val clamped = brightness.coerceIn(0, MatrixGeometry.MAX_INTERNAL_BRIGHTNESS)
            if (clamped > grid[idx]) grid[idx] = clamped
        }
        return this
    }

    fun rect(x: Int, y: Int, w: Int, h: Int, brightness: Int = 255): CanvasBuilder {
        for (dy in 0 until h) {
            for (dx in 0 until w) {
                set(x + dx, y + dy, brightness)
            }
        }
        return this
    }

    fun circleRing(cx: Double, cy: Double, r: Double, thickness: Double = 0.85, brightness: Int = 255): CanvasBuilder {
        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                val dist = kotlin.math.abs(hypot(x - cx, y - cy) - r)
                if (dist <= thickness) {
                    val falloff = (1.0 - (dist / (thickness + 0.01))).coerceIn(0.25, 1.0)
                    blendMax(x, y, (brightness * falloff).roundToInt())
                }
            }
        }
        return this
    }

    fun filledCircle(cx: Double, cy: Double, r: Double, brightness: Int = 255): CanvasBuilder {
        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                if (hypot(x - cx, y - cy) <= r) {
                    blendMax(x, y, brightness)
                }
            }
        }
        return this
    }

    fun line(x0: Int, y0: Int, x1: Int, y1: Int, brightness: Int = 255): CanvasBuilder {
        var cx = x0
        var cy = y0
        val dx = kotlin.math.abs(x1 - x0)
        val dy = -kotlin.math.abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            blendMax(cx, cy, brightness)
            if (cx == x1 && cy == y1) break
            val e2 = 2 * err
            if (e2 >= dy) {
                err += dy
                cx += sx
            }
            if (e2 <= dx) {
                err += dx
                cy += sy
            }
        }
        return this
    }

    fun buildFrame(durationMs: Int = 180): GlyphFrame =
        GlyphFrame(grid.toList(), durationMs).normalized()
}
