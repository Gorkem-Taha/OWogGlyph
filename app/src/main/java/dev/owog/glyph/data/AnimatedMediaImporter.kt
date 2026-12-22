package dev.owog.glyph.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import androidx.core.graphics.withTranslation
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.MatrixGeometry
import dev.owog.glyph.core.PixelEditorOps
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class RawLumaFrame(
    val luma25x25: IntArray,
    val durationMs: Int,
)

data class DecodedMediaImport(
    val frames: List<RawLumaFrame>,
    val isAnimated: Boolean,
) {
    fun renderFrames(
        threshold: Int,
        contrast: Float,
        invert: Boolean,
        speedMultiplier: Float = 1.0f,
    ): List<GlyphFrame> {
        val safeSpeed = speedMultiplier.coerceIn(0.4f, 2.5f)
        return frames.map { raw ->
            val pixels = PixelEditorOps.convertLumaToPixels(
                luma25x25 = raw.luma25x25,
                threshold = threshold,
                contrast = contrast,
                invert = invert,
            )
            val adjMs = (raw.durationMs / safeSpeed).roundToInt()
                .coerceIn(MatrixGeometry.MIN_FRAME_DURATION_MS, MatrixGeometry.MAX_FRAME_DURATION_MS)
            GlyphFrame(pixels = pixels, durationMs = adjMs).normalized()
        }
    }
}

/**
 * Memory-safe decoder for static images (PNG/JPEG/WebP) and animated GIFs into
 * raw 25x25 grayscale luminance frames ready for live threshold/contrast preview.
 */
object AnimatedMediaImporter {

    private const val MAX_INPUT_BYTES = 15 * 1024 * 1024 // 15 MB cap
    const val MAX_FRAMES = 32
    private const val SUPERSAMPLE = 50 // render at 2x then downsample cleanly to 25x25

    fun decodeUri(context: Context, uri: Uri): Result<DecodedMediaImport> = runCatching {
        val bytes = readBoundedBytes(context, uri)
        require(bytes.isNotEmpty()) { "Empty media file" }

        if (isGifHeader(bytes)) {
            val gifFrames = decodeGifWithMovie(bytes)
            if (gifFrames.isNotEmpty()) {
                return@runCatching DecodedMediaImport(
                    frames = gifFrames,
                    isAnimated = gifFrames.size > 1,
                )
            }
        }

        // Static image or fallback (PNG, JPEG, WebP, single-frame GIF)
        val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width.coerceAtLeast(1)
            val srcH = info.size.height.coerceAtLeast(1)
            val targetMax = 128
            val scale = min(targetMax.toFloat() / srcW, targetMax.toFloat() / srcH).coerceAtMost(1f)
            decoder.setTargetSize(
                (srcW * scale).roundToInt().coerceAtLeast(MatrixGeometry.SIZE),
                (srcH * scale).roundToInt().coerceAtLeast(MatrixGeometry.SIZE),
            )
        }
        val luma = bitmapToCenterCropLuma25x25(bmp)
        bmp.recycle()
        DecodedMediaImport(
            frames = listOf(RawLumaFrame(luma, 200)),
            isAnimated = false,
        )
    }

    private fun readBoundedBytes(context: Context, uri: Uri): ByteArray {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Cannot open selected file")
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                require(total <= MAX_INPUT_BYTES) { "File exceeds 15 MB limit" }
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    private fun isGifHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 6) return false
        return bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte()
    }

    @Suppress("DEPRECATION")
    private fun decodeGifWithMovie(bytes: ByteArray): List<RawLumaFrame> {
        val movie = android.graphics.Movie.decodeByteArray(bytes, 0, bytes.size) ?: return emptyList()
        val w = movie.width()
        val h = movie.height()
        if (w <= 0 || h <= 0) return emptyList()

        val duration = movie.duration().takeIf { it > 0 } ?: return emptyList()
        val targetCount = (duration / 90).coerceIn(2, MAX_FRAMES)
        val stepMs = max(duration / targetCount, 60)

        val renderBmp = createBitmap(SUPERSAMPLE, SUPERSAMPLE)
        val canvas = Canvas(renderBmp)
        val scale = max(SUPERSAMPLE.toFloat() / w, SUPERSAMPLE.toFloat() / h)
        val dx = (SUPERSAMPLE - w * scale) / 2f
        val dy = (SUPERSAMPLE - h * scale) / 2f

        val frames = mutableListOf<RawLumaFrame>()
        try {
            var t = 0
            while (t < duration && frames.size < MAX_FRAMES) {
                renderBmp.eraseColor(Color.TRANSPARENT)
                canvas.withTranslation(dx, dy) {
                    scale(scale, scale)
                    movie.setTime(t)
                    movie.draw(this, 0f, 0f)
                }

                val luma = bitmapToCenterCropLuma25x25(renderBmp)
                frames.add(RawLumaFrame(luma, stepMs.coerceIn(60, 1000)))
                t += stepMs
            }
        } finally {
            renderBmp.recycle()
        }
        return frames
    }

    private fun bitmapToCenterCropLuma25x25(bitmap: Bitmap): IntArray {
        val side = min(bitmap.width, bitmap.height).coerceAtLeast(1)
        val cropX = (bitmap.width - side) / 2
        val cropY = (bitmap.height - side) / 2
        val cropped = if (bitmap.width != bitmap.height) {
            Bitmap.createBitmap(bitmap, cropX, cropY, side, side)
        } else {
            bitmap
        }
        val scaled = cropped.scale(MatrixGeometry.SIZE, MatrixGeometry.SIZE)
        if (cropped !== bitmap) cropped.recycle()

        val out = IntArray(MatrixGeometry.PIXEL_COUNT)
        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                val c = scaled[x, y]
                val alpha = Color.alpha(c) / 255.0
                val lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) * alpha
                out[MatrixGeometry.indexOf(x, y)] = lum.roundToInt().coerceIn(0, 255)
            }
        }
        if (scaled !== bitmap) scaled.recycle()
        return out
    }
}
