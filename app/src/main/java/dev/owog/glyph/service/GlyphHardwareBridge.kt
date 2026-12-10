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
 * Toy mode ([setMatrixFrame]) and live app-driven mode ([setAppMatrixFrame]).
 */
class GlyphHardwareBridge(
    private val context: Context,
    private val mode: Mode,
) {
    enum class Mode {
        TOY,
        APP_LIVE,
    }

    private var manager: GlyphMatrixManager? = null
    @Volatile
    private var connected = false

    val matrixLength: Int
        get() = runCatching {
            val len = Common.getDeviceMatrixLength()
            if (len > 0) len else MatrixGeometry.SIZE
        }.getOrDefault(MatrixGeometry.SIZE)

    fun connect(onConnected: (() -> Unit)? = null) {
        if (manager != null) return
        runCatching {
            val gm = GlyphMatrixManager.getInstance(context.applicationContext)
            manager = gm
            gm.init(object : GlyphMatrixManager.Callback {
                override fun onServiceConnected(name: ComponentName?) {
                    val target = resolveTargetDevice()
                    val ok = runCatching { gm.register(target) }.getOrDefault(false)
                    connected = ok || true
                    Log.i(TAG, "GlyphMatrix connected ($mode), target=$target, register=$ok")
                    onConnected?.invoke()
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    connected = false
                    Log.i(TAG, "GlyphMatrix disconnected ($mode)")
                }
            })
        }.onFailure {
            Log.w(TAG, "GlyphMatrix unavailable on this device: ${it.message}")
        }
    }

    fun renderFrame(frame: GlyphFrame, masterBrightnessPercent: Int) {
        if (!connected) return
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
            Log.w(TAG, "Failed to render frame ($mode): ${it.message}")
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

    fun disconnect() {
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
    }
}
