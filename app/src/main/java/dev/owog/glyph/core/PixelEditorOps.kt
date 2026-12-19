package dev.owog.glyph.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class EditorTool {
    BRUSH,
    FILL,
    LINE,
    CIRCLE,
}

/**
 * Pure immutable-friendly undo/redo stack for editor frame snapshots.
 */
class EditorHistory<T>(
    initialState: T,
    private val maxEntries: Int = 40,
) {
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()
    var current: T = initialState
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun push(next: T) {
        if (next == current) return
        undoStack.addLast(current)
        while (undoStack.size > maxEntries) undoStack.removeFirst()
        current = next
        redoStack.clear()
    }

    fun undo(): T? {
        if (undoStack.isEmpty()) return null
        redoStack.addLast(current)
        current = undoStack.removeLast()
        return current
    }

    fun redo(): T? {
        if (redoStack.isEmpty()) return null
        undoStack.addLast(current)
        current = redoStack.removeLast()
        return current
    }

    fun reset(state: T) {
        undoStack.clear()
        redoStack.clear()
        current = state
    }
}

/**
 * Pure 25x25 circular LED matrix editing operations:
 * brush with optional horizontal symmetry, 4-way flood fill, 4-way frame shift,
 * Bresenham line, circular outline, and contrast/threshold luma conversion for GIF/image import.
 */
object PixelEditorOps {

    fun paintBrush(
        frame: GlyphFrame,
        x: Int,
        y: Int,
        brightness: Int,
        mirrorHorizontal: Boolean = false,
    ): GlyphFrame {
        var next = frame.withPixel(x, y, brightness)
        if (mirrorHorizontal) {
            val mx = MatrixGeometry.SIZE - 1 - x
            next = next.withPixel(mx, y, brightness)
        }
        return next
    }

    /** 4-connected BFS flood fill restricted to active LEDs inside the circular mask. */
    fun floodFill(
        frame: GlyphFrame,
        startX: Int,
        startY: Int,
        newBrightness: Int,
    ): GlyphFrame {
        if (!MatrixGeometry.isInside(startX, startY)) return frame
        val pixels = MatrixGeometry.normalizePixels(frame.pixels).toMutableList()
        val target = newBrightness.coerceIn(0, MatrixGeometry.MAX_INTERNAL_BRIGHTNESS)
        val startIdx = MatrixGeometry.indexOf(startX, startY)
        val original = pixels[startIdx]
        if (original == target) return frame

        val visited = BooleanArray(MatrixGeometry.PIXEL_COUNT)
        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.addLast(Pair(startX, startY))
        visited[startIdx] = true

        val dirs = arrayOf(Pair(1, 0), Pair(-1, 0), Pair(0, 1), Pair(0, -1))
        while (queue.isNotEmpty()) {
            val (cx, cy) = queue.removeFirst()
            pixels[MatrixGeometry.indexOf(cx, cy)] = target
            for ((dx, dy) in dirs) {
                val nx = cx + dx
                val ny = cy + dy
                if (!MatrixGeometry.isInside(nx, ny)) continue
                val nIdx = MatrixGeometry.indexOf(nx, ny)
                if (!visited[nIdx] && pixels[nIdx] == original) {
                    visited[nIdx] = true
                    queue.addLast(Pair(nx, ny))
                }
            }
        }
        return frame.copy(pixels = pixels).normalized()
    }

    /** Shifts all pixels by ([dx], [dy]), clipping cleanly to the circular LED mask. */
    fun shift(frame: GlyphFrame, dx: Int, dy: Int): GlyphFrame {
        if (dx == 0 && dy == 0) return frame
        val src = MatrixGeometry.normalizePixels(frame.pixels)
        val dst = MutableList(MatrixGeometry.PIXEL_COUNT) { 0 }
        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                val nx = x + dx
                val ny = y + dy
                if (MatrixGeometry.isInside(nx, ny)) {
                    dst[MatrixGeometry.indexOf(nx, ny)] = src[MatrixGeometry.indexOf(x, y)]
                }
            }
        }
        return frame.copy(pixels = dst).normalized()
    }

    /** Draws a crisp Bresenham line onto [frame], optionally mirrored horizontally. */
    fun drawLine(
        frame: GlyphFrame,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        brightness: Int,
        mirrorHorizontal: Boolean = false,
    ): GlyphFrame {
        val pixels = MatrixGeometry.normalizePixels(frame.pixels).toMutableList()
        val clampedB = brightness.coerceIn(0, MatrixGeometry.MAX_INTERNAL_BRIGHTNESS)

        fun plot(px: Int, py: Int) {
            if (MatrixGeometry.isInside(px, py)) {
                pixels[MatrixGeometry.indexOf(px, py)] = clampedB
            }
            if (mirrorHorizontal) {
                val mx = MatrixGeometry.SIZE - 1 - px
                if (MatrixGeometry.isInside(mx, py)) {
                    pixels[MatrixGeometry.indexOf(mx, py)] = clampedB
                }
            }
        }

        var cx = x0
        var cy = y0
        val dx = abs(x1 - x0)
        val dy = -abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            plot(cx, cy)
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
        return frame.copy(pixels = pixels).normalized()
    }

    /** Draws a circular ring centered at ([cx], [cy]) passing through ([edgeX], [edgeY]). */
    fun drawCircleOutline(
        frame: GlyphFrame,
        cx: Int,
        cy: Int,
        edgeX: Int,
        edgeY: Int,
        brightness: Int,
    ): GlyphFrame {
        val pixels = MatrixGeometry.normalizePixels(frame.pixels).toMutableList()
        val clampedB = brightness.coerceIn(0, MatrixGeometry.MAX_INTERNAL_BRIGHTNESS)
        val radius = hypot((edgeX - cx).toDouble(), (edgeY - cy).toDouble())
        if (radius < 0.5) {
            if (MatrixGeometry.isInside(cx, cy)) pixels[MatrixGeometry.indexOf(cx, cy)] = clampedB
            return frame.copy(pixels = pixels).normalized()
        }

        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                if (!MatrixGeometry.isInside(x, y)) continue
                val dist = abs(hypot((x - cx).toDouble(), (y - cy).toDouble()) - radius)
                if (dist <= 0.58) {
                    pixels[MatrixGeometry.indexOf(x, y)] = clampedB
                }
            }
        }
        return frame.copy(pixels = pixels).normalized()
    }

    /**
     * Converts raw 25x25 grayscale luminance samples (0..255) into a clean circular
     * monochrome LED frame using user-adjustable contrast, cut-off threshold, and invert.
     */
    fun convertLumaToPixels(
        luma25x25: IntArray,
        threshold: Int = 28,
        contrast: Float = 1.15f,
        invert: Boolean = false,
    ): List<Int> {
        val safeContrast = contrast.coerceIn(0.4f, 3.0f)
        val safeThreshold = threshold.coerceIn(0, 220)
        return List(MatrixGeometry.PIXEL_COUNT) { idx ->
            if (!MatrixGeometry.circularMask[idx]) {
                0
            } else {
                val raw = if (idx < luma25x25.size) luma25x25[idx].coerceIn(0, 255) else 0
                val base = if (invert) 255 - raw else raw
                val contrasted = (((base - 128f) * safeContrast) + 128f).roundToInt().coerceIn(0, 255)
                if (contrasted < safeThreshold) 0 else contrasted
            }
        }
    }
}
