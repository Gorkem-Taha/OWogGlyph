package dev.owog.glyph.service

import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphMatrixManager
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.MatrixGeometry

/**
 * Safe wrapper around Nothing's official [GlyphMatrixManager] supporting both
 * Toy mode ([setMatrixFrame]) and live app-driven mode ([setAppMatrixFrame]),
 * with automatic reconnection and session reclaim after system Glyph takeovers
 * (such as plug/unplug charging animations on Nothing OS).
 */
class GlyphHardwareBridge(
    private val context: Context,
    private val mode: Mode,
) {
    enum class Mode {
        TOY,
        APP_LIVE,
    }

    @Volatile
    private var manager: GlyphMatrixManager? = null

    @Volatile
    private var connected = false

    @Volatile
    private var disposed = false

    @Volatile
    private var lastReconnectAttemptMs = 0L

    private var onConnectedCallback: (() -> Unit)? = null

    val matrixLength: Int
        get() = runCatching {
            val len = Common.getDeviceMatrixLength()
            if (len > 0) len else MatrixGeometry.SIZE
        }.getOrDefault(MatrixGeometry.SIZE)

    @Synchronized
    fun connect(onConnected: (() -> Unit)? = null) {
        disposed = false
        if (onConnected != null) onConnectedCallback = onConnected
        if (manager != null && connected) {
            onConnected?.invoke()
            return
        }
        initManagerInternal()
    }

    /**
     * Re-registers the device target with Nothing's Glyph service (or reconnects if dropped).
     * Used after power plug/unplug or screen events where Nothing OS temporarily claims the matrix.
     */
    @Synchronized
    fun reclaimSession() {
        if (disposed) return
        val gm = manager
        if (gm == null || !connected) {
            ensureConnected()
            return
        }
        val ok = runCatching {
            gm.register(resolveTargetDevice())
            true
        }.getOrDefault(false)
        if (!ok) {
            connected = false
            ensureConnected()
        }
    }

    @Synchronized
    fun ensureConnected() {
        if (disposed || connected) return
        val now = System.currentTimeMillis()
        if (now - lastReconnectAttemptMs < RECONNECT_COOLDOWN_MS) return
        lastReconnectAttemptMs = now
        runCatching { manager?.unInit() }
        manager = null
        initManagerInternal()
    }

    private fun initManagerInternal() {
        runCatching {
            val gm = GlyphMatrixManager.getInstance(context.applicationContext)
            manager = gm
            gm.init(object : GlyphMatrixManager.Callback {
                override fun onServiceConnected(name: ComponentName?) {
                    if (disposed) return
                    val target = resolveTargetDevice()
                    val ok = runCatching { gm.register(target) }.getOrDefault(false)
                    connected = true
                    Log.i(TAG, "GlyphMatrix connected ($mode), target=$target, register=$ok")
                    onConnectedCallback?.invoke()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    connected = false
                    Log.i(TAG, "GlyphMatrix disconnected ($mode)")
                }
            })
        }.onFailure {
            connected = false
            Log.w(TAG, "GlyphMatrix unavailable on this device: ${it.message}")
        }
    }

    fun renderFrame(frame: GlyphFrame, masterBrightnessPercent: Int) {
        if (disposed) return
        if (!connected) {
            ensureConnected()
            return
        }
        val gm = manager ?: return
        val hw = MatrixGeometry.toHardwareFrame(
            pixels = frame.pixels,
            masterPercent = masterBrightnessPercent,
            targetLength = matrixLength,
        )
        runCatching {
            when (mode) {
                Mode.TOY -> gm.setMatrixFrame(hw)
                Mode.APP_LIVE -> gm.setAppMatrixFrame(hw)
            }
        }.onFailure {
            Log.w(TAG, "Failed to render frame ($mode), reconnecting: ${it.message}")
            connected = false
            ensureConnected()
        }
    }

    fun clear() {
        val gm = manager ?: return
        runCatching {
            when (mode) {
                Mode.TOY -> gm.turnOff()
                Mode.APP_LIVE -> gm.closeAppMatrix()
            }
        }
    }

    @Synchronized
    fun disconnect() {
        disposed = true
        onConnectedCallback = null
        clear()
        runCatching { manager?.unInit() }
        manager = null
        connected = false
    }

    private fun resolveTargetDevice(): String = runCatching {
        when {
            Common.is25111p() -> Glyph.DEVICE_25111p
            else -> Glyph.DEVICE_23112
        }
    }.getOrDefault(Glyph.DEVICE_23112)

    companion object {
        private const val TAG = "OWogGlyphBridge"
        private const val RECONNECT_COOLDOWN_MS = 1_500L
    }
}
