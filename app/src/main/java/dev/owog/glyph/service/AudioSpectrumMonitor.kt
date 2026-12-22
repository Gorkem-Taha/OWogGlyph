package dev.owog.glyph.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.util.Log
import androidx.core.content.ContextCompat
import dev.owog.glyph.core.AudioGlyphRenderer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Low-overhead global audio output analyzer using Android's [Visualizer] on session 0.
 * - Starts only while audio is actively playing AND the user selected live audio sync.
 * - Releases immediately when playback pauses so idle CPU/battery impact is 0.
 * - Falls back cleanly (returns null) if permission is missing, DRM blocks capture,
 *   or the device's audio policy rejects session 0.
 */
class AudioSpectrumMonitor(private val context: Context) {

    private var visualizer: Visualizer? = null
    private var captureSize: Int = 128
    private var fftBuffer: ByteArray = ByteArray(128)
    private var waveBuffer: ByteArray = ByteArray(128)
    private val smoothedBands = FloatArray(AudioGlyphRenderer.BAND_COUNT)
    private var rollingPeak = 18f
    private var lastNonZeroMs = 0L
    private var nextAllowedRetryMs = 0L

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    /**
     * Reads smoothed 8-band spectrum levels (0f..1f) from global audio output.
     * Returns null when live signal is unavailable so callers can fall back to synthetic waves.
     */
    @Synchronized
    fun sampleBands(): FloatArray? {
        if (!hasPermission()) {
            stop()
            return null
        }

        val now = System.currentTimeMillis()
        if (visualizer == null) {
            if (now < nextAllowedRetryMs) return null
            nextAllowedRetryMs = now + RETRY_COOLDOWN_MS
            if (!startInternal()) return null
        }

        val vis = visualizer ?: return null
        val fftOk = runCatching { vis.getFft(fftBuffer) == Visualizer.SUCCESS }.getOrDefault(false)
        val waveOk = runCatching { vis.getWaveForm(waveBuffer) == Visualizer.SUCCESS }.getOrDefault(false)
        if (!fftOk && !waveOk) {
            stop()
            return null
        }

        // Compute waveform RMS energy (unsigned bytes centered at 128)
        var waveRms = 0f
        if (waveOk) {
            var sumSq = 0.0
            for (b in waveBuffer) {
                val centered = ((b.toInt() and 0xFF) - 128) / 128.0
                sumSq += centered * centered
            }
            waveRms = sqrt(sumSq / waveBuffer.size).toFloat()
        }

        // Compute 8 logarithmic-ish FFT frequency bands
        val rawBands = FloatArray(AudioGlyphRenderer.BAND_COUNT)
        var maxRaw = 0f
        if (fftOk) {
            val bins = captureSize / 2
            val binEdges = intArrayOf(1, 2, 4, 7, 12, 20, 32, 48, bins.coerceAtLeast(49))
            for (band in 0 until AudioGlyphRenderer.BAND_COUNT) {
                val startBin = binEdges[band].coerceIn(1, bins - 1)
                val endBin = binEdges[band + 1].coerceIn(startBin + 1, bins)
                var magSum = 0f
                var count = 0
                for (k in startBin until endBin) {
                    val rIdx = k * 2
                    val iIdx = rIdx + 1
                    if (iIdx >= fftBuffer.size) break
                    val re = fftBuffer[rIdx].toFloat()
                    val im = fftBuffer[iIdx].toFloat()
                    magSum += hypot(re.toDouble(), im.toDouble()).toFloat()
                    count++
                }
                val avgMag = if (count > 0) magSum / count else 0f
                // Log compression makes bass and treble look equally lively
                val compressed = ln1p(avgMag.toDouble()).toFloat() * 14f
                rawBands[band] = compressed
                if (compressed > maxRaw) maxRaw = compressed
            }
        }

        val hasSignalNow = waveRms > 0.008f || maxRaw > 1.8f
        if (hasSignalNow) {
            lastNonZeroMs = now
        }

        // If DRM/offload produces pure silence for >1.8s, release Visualizer so mic dot
        // turns off and back off before retrying while caller uses smooth synthetic fallback
        if (now - lastNonZeroMs > SILENCE_FALLBACK_MS) {
            stop()
            nextAllowedRetryMs = now + SILENCE_RETRY_BACKOFF_MS
            return null
        }

        // Gentle auto-gain control so quiet YouTube speech and loud EDM both animate nicely
        rollingPeak = max(rollingPeak * 0.96f, max(maxRaw, 16f)).coerceIn(16f, 80f)
        val rmsBoost = (waveRms * 2.2f).coerceIn(0f, 1f)

        for (i in 0 until AudioGlyphRenderer.BAND_COUNT) {
            val normFft = (rawBands[i] / rollingPeak).coerceIn(0f, 1f)
            val target = (normFft * 0.72f + rmsBoost * 0.28f).coerceIn(0f, 1f)
            val prev = smoothedBands[i]
            // Fast attack, smooth decay for tactile LED motion
            val alpha = if (target > prev) 0.65f else 0.28f
            smoothedBands[i] = (prev + (target - prev) * alpha).coerceIn(0f, 1f)
        }

        return smoothedBands.copyOf()
    }

    @Synchronized
    fun stop() {
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        for (i in smoothedBands.indices) smoothedBands[i] = 0f
    }

    private fun startInternal(): Boolean {
        return runCatching {
            val vis = Visualizer(0)
            val range = Visualizer.getCaptureSizeRange()
            val chosen = range[0].coerceAtLeast(128).coerceAtMost(256)
            vis.captureSize = chosen
            vis.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
            vis.enabled = true
            captureSize = chosen
            fftBuffer = ByteArray(chosen)
            waveBuffer = ByteArray(chosen)
            visualizer = vis
            lastNonZeroMs = System.currentTimeMillis()
            Log.i(TAG, "Audio Visualizer(0) started (captureSize=$chosen)")
            true
        }.onFailure { err ->
            Log.w(TAG, "Audio Visualizer(0) unavailable, falling back to synthetic waves: ${err.message}")
            stop()
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "OWogAudioSync"
        private const val RETRY_COOLDOWN_MS = 5_000L
        private const val SILENCE_FALLBACK_MS = 1_800L
        private const val SILENCE_RETRY_BACKOFF_MS = 20_000L
    }
}
