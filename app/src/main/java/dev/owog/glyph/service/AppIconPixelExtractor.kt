package dev.owog.glyph.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import dev.owog.glyph.core.AudioGlyphRenderer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Extracts crisp 11x11 monochrome pixel silhouettes from any installed Android app's
 * launcher icon (preferring Android 13+ AdaptiveIcon monochrome layer when available),
 * cached per package name so runtime rendering costs zero allocations.
 */
object AppIconPixelExtractor {

    private val iconCache = ConcurrentHashMap<String, IntArray>()
    private val EMPTY_SENTINEL = IntArray(0)

    /**
     * Returns an 11x11 (121-element, 0..255) pixel map for [packageName], or null if
     * the app has a built-in logo or its icon cannot be cleanly simplified.
     */
    fun getCenterIcon(context: Context, packageName: String?): IntArray? {
        if (packageName.isNullOrBlank()) return null
        if (AudioGlyphRenderer.resolveBuiltInLogo(packageName) != null) return null

        val cached = iconCache[packageName]
        if (cached != null) return if (cached.isEmpty()) null else cached

        val extracted = extractFromPackageManager(context, packageName)
        iconCache[packageName] = extracted ?: EMPTY_SENTINEL
        return extracted
    }

    private fun extractFromPackageManager(context: Context, packageName: String): IntArray? {
        return runCatching {
            val rawDrawable = context.packageManager.getApplicationIcon(packageName)
            val preferred = extractPreferredLayer(rawDrawable)
            val size = AudioGlyphRenderer.ICON_SIZE
            // Render at 4x resolution first for clean downsampling, then sample down to 11x11
            val hiRes = 44
            val bmp = createBitmap(hiRes, hiRes)
            val canvas = Canvas(bmp)
            // Inset adaptive foreground slightly so launcher safe zone fits nicely in 11x11
            val inset = if (rawDrawable is AdaptiveIconDrawable) -6 else 2
            preferred.setBounds(inset, inset, hiRes - inset, hiRes - inset)
            preferred.draw(canvas)

            val small = bmp.scale(size, size)
            bmp.recycle()

            val lumas = FloatArray(size * size)
            val alphas = FloatArray(size * size)
            var minVal = Float.MAX_VALUE
            var maxVal = 0f
            var alphaLit = 0

            for (y in 0 until size) {
                for (x in 0 until size) {
                    val c = small[x, y]
                    val a = Color.alpha(c) / 255f
                    val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) * a
                    val idx = y * size + x
                    alphas[idx] = a
                    lumas[idx] = lum
                    if (a > 0.25f) {
                        alphaLit++
                        if (lum < minVal) minVal = lum
                        if (lum > maxVal) maxVal = lum
                    }
                }
            }
            small.recycle()

            if (alphaLit < 6) return null

            val out = IntArray(size * size)
            val spread = (maxVal - minVal).coerceAtLeast(1f)
            val useAlphaOnly = spread < 22f && alphaLit in 8..(size * size - 15)

            var litCount = 0
            for (i in out.indices) {
                if (alphas[i] < 0.22f) {
                    out[i] = 0
                    continue
                }
                val v = if (useAlphaOnly) {
                    (alphas[i] * 255f).roundToInt()
                } else {
                    val norm = ((lumas[i] - minVal) / spread).coerceIn(0f, 1f)
                    if (norm < 0.26f) 0 else (90 + norm * 165f).roundToInt()
                }.coerceIn(0, 255)
                out[i] = v
                if (v > 0) litCount++
            }

            // Reject solid blank or solid-filled blocks so fallback music note looks better
            if (litCount < 8 || litCount > (size * size - 10)) null else out
        }.getOrNull()
    }

    private fun extractPreferredLayer(drawable: Drawable): Drawable {
        if (drawable is AdaptiveIconDrawable) {
            drawable.monochrome?.let { return it }
            drawable.foreground?.let { return it }
        }
        return drawable
    }
}
