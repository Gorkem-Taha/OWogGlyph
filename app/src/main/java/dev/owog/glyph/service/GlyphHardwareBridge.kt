package dev.owog.glyph.service

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphMatrixManager
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.MatrixGeometry
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Process-wide ref-counted session over Nothing's singleton [GlyphMatrixManager].
 *
 * CRITICAL: [GlyphMatrixManager.getInstance] returns a single shared instance with one
 * ServiceConnection for the whole process. If ToyService (e.g., on AOD unbind) or Editor
 * called `unInit()` directly while LiveGlyphMonitorService was still active, it unbound
 * the shared ServiceConnection and silently froze all subsequent LED frames!
 *
 * This coordinator keeps the underlying connection alive as long as ANY bridge holds it,
 * avoids invoking external callbacks while holding synchronization locks, and gracefully
 * skips binding on non-Nothing devices (running in preview/simulator mode).
 */
internal object SharedGlyphSession {
    private const val TAG = "OWogGlyphSession"
    private const val NOTHING_SERVICE_PACKAGE = "com.nothing.thirdparty"
    private const val RECONNECT_COOLDOWN_MS = 1_500L
    private const val CONNECT_TIMEOUT_MS = 4_000L

    private val holders: MutableSet<GlyphHardwareBridge> =
        Collections.newSetFromMap(IdentityHashMap())

    // Always initialized strictly with applicationContext via GlyphMatrixManager.getInstance(appCtx)
    @SuppressLint("StaticFieldLeak")
    @Volatile
    private var manager: GlyphMatrixManager? = null

    @Volatile
    private var connected = false

    @Volatile
    private var connecting = false

    @Volatile
    private var connectStartedMs = 0L

    @Volatile
    private var lastReconnectAttemptMs = 0L

    fun isHardwareServiceInstalled(context: Context): Boolean {
        val available = runCatching {
            context.applicationContext.packageManager.getPackageInfo(NOTHING_SERVICE_PACKAGE, 0)
            true
        }.getOrDefault(false)
        GlyphRuntimeCoordinator.setHardwareSupported(available)
        return available
    }

    fun acquire(context: Context, holder: GlyphHardwareBridge, onConnected: (() -> Unit)?) {
        val appCtx = context.applicationContext
        val hardwareInstalled = isHardwareServiceInstalled(appCtx)
        var invokeImmediately = false

        synchronized(this) {
            holders.add(holder)
            if (!hardwareInstalled) {
                // Non-Nothing device (e.g. preview / emulator): allow caller loop to run in preview mode
                invokeImmediately = true
            } else if (connected && manager != null) {
                invokeImmediately = true
            } else {
                val now = System.currentTimeMillis()
                if (connecting && now - connectStartedMs > CONNECT_TIMEOUT_MS) {
                    connecting = false
                }
                if (!connecting) {
                    initInternal(appCtx)
                }
            }
        }

        if (invokeImmediately) {
            onConnected?.invoke()
        }
    }

    @Synchronized
    fun release(holder: GlyphHardwareBridge, mode: GlyphHardwareBridge.Mode) {
        holders.remove(holder)
        val gm = manager
        if (holders.isEmpty()) {
            if (gm != null && connected) {
                runCatching {
                    when (mode) {
                        GlyphHardwareBridge.Mode.TOY -> gm.turnOff()
                        GlyphHardwareBridge.Mode.APP_LIVE -> gm.closeAppMatrix()
                    }
                }
            }
            runCatching { gm?.unInit() }
            connected = false
            connecting = false
            manager = null
            Log.i(TAG, "Shared GlyphMatrix session released (no remaining holders)")
        } else {
            if (gm != null && connected) {
                runCatching { gm.register(resolveTargetDevice()) }
            }
            Log.i(TAG, "Holder released ($mode), keeping shared session alive for ${holders.size} remaining holder(s)")
        }
    }

    @Synchronized
    fun reclaim(context: Context) {
        if (holders.isEmpty() || !isHardwareServiceInstalled(context)) return
        val gm = manager
        if (gm == null || !connected) {
            ensureConnected(context)
            return
        }
        val ok = runCatching { gm.register(resolveTargetDevice()) }.getOrDefault(false)
        Log.i(TAG, "Reclaimed GlyphMatrix session: register=$ok")
        if (!ok) {
            connected = false
            ensureConnected(context)
        }
    }

    @Synchronized
    fun ensureConnected(context: Context) {
        if (holders.isEmpty() || connected) return
        if (!isHardwareServiceInstalled(context)) return
        val now = System.currentTimeMillis()
        if (connecting && now - connectStartedMs <= CONNECT_TIMEOUT_MS) return
        if (now - lastReconnectAttemptMs < RECONNECT_COOLDOWN_MS) return
        connecting = false
        lastReconnectAttemptMs = now
        runCatching { manager?.unInit() }
        manager = null
        initInternal(context.applicationContext)
    }

    fun render(
        context: Context,
        mode: GlyphHardwareBridge.Mode,
        hwFrame: IntArray,
    ) {
        val gm = manager
        if (!connected || gm == null) {
            ensureConnected(context)
            return
        }
        runCatching {
            when (mode) {
                GlyphHardwareBridge.Mode.TOY -> gm.setMatrixFrame(hwFrame)
                GlyphHardwareBridge.Mode.APP_LIVE -> gm.setAppMatrixFrame(hwFrame)
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to render frame ($mode), forcing reconnect: ${err.message}")
            connected = false
            ensureConnected(context)
        }
    }

    fun clearActiveMode(mode: GlyphHardwareBridge.Mode) {
        val gm = manager ?: return
        if (!connected) return
        runCatching {
            when (mode) {
                GlyphHardwareBridge.Mode.TOY -> gm.turnOff()
                GlyphHardwareBridge.Mode.APP_LIVE -> gm.closeAppMatrix()
            }
        }
    }

    private fun initInternal(appCtx: Context) {
        connecting = true
        connectStartedMs = System.currentTimeMillis()
        runCatching {
            val gm = GlyphMatrixManager.getInstance(appCtx)
            manager = gm
            gm.init(object : GlyphMatrixManager.Callback {
                override fun onServiceConnected(name: ComponentName?) {
                    val toNotify: List<GlyphHardwareBridge>
                    synchronized(this@SharedGlyphSession) {
                        connecting = false
                        if (holders.isEmpty()) {
                            runCatching { gm.unInit() }
                            connected = false
                            return
                        }
                        val target = resolveTargetDevice()
                        val ok = runCatching { gm.register(target) }.getOrDefault(false)
                        connected = true
                        Log.i(TAG, "Shared GlyphMatrix connected, target=$target, register=$ok, holders=${holders.size}")
                        toNotify = holders.toList()
                    }
                    // Notify outside the lock to prevent re-entrancy deadlocks
                    toNotify.forEach { it.notifyConnected() }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    synchronized(this@SharedGlyphSession) {
                        connected = false
                        connecting = false
                        Log.i(TAG, "Shared GlyphMatrix disconnected")
                    }
                }
            })
        }.onFailure {
            connected = false
            connecting = false
            Log.w(TAG, "GlyphMatrix unavailable on this device: ${it.message}")
        }
    }

    fun resolveTargetDevice(): String = runCatching {
        when {
            Common.is25111p() -> Glyph.DEVICE_25111p
            else -> Glyph.DEVICE_23112
        }
    }.getOrDefault(Glyph.DEVICE_23112)
}

/**
 * Safe per-caller handle over [SharedGlyphSession] supporting both Toy mode
 * ([setMatrixFrame]) and live app-driven mode ([setAppMatrixFrame]).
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
    private var disposed = false

    @Volatile
    private var onConnectedCallback: (() -> Unit)? = null

    val matrixLength: Int
        get() = runCatching {
            val len = Common.getDeviceMatrixLength()
            if (len > 0) len else MatrixGeometry.SIZE
        }.getOrDefault(MatrixGeometry.SIZE)

    fun connect(onConnected: (() -> Unit)? = null) {
        disposed = false
        if (onConnected != null) onConnectedCallback = onConnected
        SharedGlyphSession.acquire(context, this, onConnected)
    }

    internal fun notifyConnected() {
        if (!disposed) {
            onConnectedCallback?.invoke()
        }
    }

    fun reclaimSession() {
        if (!disposed) {
            SharedGlyphSession.reclaim(context)
        }
    }

    fun ensureConnected() {
        if (!disposed) {
            SharedGlyphSession.ensureConnected(context)
        }
    }

    fun renderFrame(frame: GlyphFrame, masterBrightnessPercent: Int) {
        if (disposed) return
        val hw = MatrixGeometry.toHardwareFrame(
            pixels = frame.pixels,
            masterPercent = masterBrightnessPercent,
            targetLength = matrixLength,
        )
        SharedGlyphSession.render(context, mode, hw)
    }

    fun clear() {
        if (!disposed) {
            SharedGlyphSession.clearActiveMode(mode)
        }
    }

    fun disconnect() {
        if (disposed) return
        disposed = true
        onConnectedCallback = null
        SharedGlyphSession.release(this, mode)
    }

    companion object {
        fun isHardwareSupported(context: Context): Boolean =
            SharedGlyphSession.isHardwareServiceInstalled(context)
    }
}
