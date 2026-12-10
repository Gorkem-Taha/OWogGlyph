package dev.owog.glyph.service

import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.PowerManager
import com.nothing.ketchum.GlyphToy
import dev.owog.glyph.core.DeviceState
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.RuleEngine
import dev.owog.glyph.data.GlyphRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Official Nothing Glyph Toy & Always-On Display (AOD) Service.
 * - Long-pressing the back Glyph Button cycles through available animations (and back to Auto mode).
 * - In AOD mode (screen off), updates calmly on EVENT_AOD ticks with low battery impact.
 */
class OwogGlyphToyService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var bridge: GlyphHardwareBridge? = null
    private var playbackJob: Job? = null
    private var manualCycleIndex: Int = -1 // -1 = automatic rule engine

    private val toyHandler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            if (msg.what == GlyphToy.MSG_GLYPH_TOY) {
                val event = msg.data?.getString(GlyphToy.MSG_GLYPH_TOY_DATA)
                when (event) {
                    GlyphToy.EVENT_CHANGE -> {
                        val anims = GlyphRepository.state.value.allAnimations
                        if (anims.isNotEmpty()) {
                            manualCycleIndex = if (manualCycleIndex + 1 >= anims.size) -1 else manualCycleIndex + 1
                            startPlaybackLoop()
                        }
                    }
                    GlyphToy.EVENT_AOD -> {
                        renderSingleAodFrame()
                    }
                }
            } else {
                super.handleMessage(msg)
            }
        }
    }

    private val messenger = Messenger(toyHandler)

    override fun onBind(intent: Intent?): IBinder {
        GlyphRepository.init(this)
        val hw = GlyphHardwareBridge(this, GlyphHardwareBridge.Mode.TOY)
        bridge = hw
        hw.connect {
            startPlaybackLoop()
        }
        return messenger.binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        playbackJob?.cancel()
        bridge?.disconnect()
        bridge = null
        return false
    }

    override fun onDestroy() {
        playbackJob?.cancel()
        bridge?.disconnect()
        scope.cancel()
        super.onDestroy()
    }

    private fun resolveActiveAnimation(): GlyphAnimation? {
        val appState = GlyphRepository.state.value
        if (manualCycleIndex in appState.allAnimations.indices) {
            return appState.allAnimations[manualCycleIndex]
        }
        val selectedId = appState.data.selectedToyAnimationId
        if (selectedId != null) {
            appState.allAnimations.find { it.id == selectedId }?.let { return it }
        }
        val deviceState = DeviceStateReader.readCurrentState(this)
        return RuleEngine.resolveAnimation(deviceState, appState.data.rules, appState.allAnimations)
            ?: appState.allAnimations.firstOrNull()
    }

    private fun startPlaybackLoop() {
        playbackJob?.cancel()
        playbackJob = scope.launch {
            var frameIndex = 0
            var lastAnimId: String? = null
            while (isActive) {
                val anim = resolveActiveAnimation()
                if (anim == null || anim.frames.isEmpty()) {
                    delay(500)
                    continue
                }
                if (anim.id != lastAnimId) {
                    lastAnimId = anim.id
                    frameIndex = 0
                }
                val frame = anim.frames[frameIndex % anim.frames.size]
                val brightness = GlyphRepository.state.value.data.masterBrightnessPercent
                bridge?.renderFrame(frame, brightness)
                frameIndex = (frameIndex + 1) % anim.frames.size
                delay(frame.durationMs.toLong())
            }
        }
    }

    private fun renderSingleAodFrame() {
        val appState = GlyphRepository.state.value
        val deviceState = DeviceStateReader.readCurrentState(this).copy(screenOn = false)
        val anim = RuleEngine.resolveAnimation(deviceState, appState.data.rules, appState.allAnimations)
            ?: appState.allAnimations.firstOrNull()
            ?: return
        val minuteTick = ((System.currentTimeMillis() / 60_000L) % anim.frames.size).toInt()
        val aodBrightness = (appState.data.masterBrightnessPercent * 0.55f).toInt().coerceIn(15, 70)
        bridge?.renderFrame(anim.frames[minuteTick], aodBrightness)
    }
}

/** Shared rootless device state reader used by both Toy and Live Monitor services. */
object DeviceStateReader {
    fun readCurrentState(context: Context): DeviceState {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val screenOn = pm.isInteractive

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val musicPlaying = audio.isMusicActive

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dndEnabled = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN

        val fgPkg = if (screenOn) detectForegroundPackage(context) else null
        val recentNotif = OwogNotificationListener.lastNotification.value
        val notifAge = if (recentNotif != null) {
            (System.currentTimeMillis() - recentNotif.timestampMs).coerceAtLeast(0L)
        } else {
            Long.MAX_VALUE
        }

        return DeviceState(
            screenOn = screenOn,
            charging = charging,
            musicPlaying = musicPlaying,
            dndEnabled = dndEnabled,
            foregroundPackage = fgPkg,
            lastNotificationPackage = recentNotif?.packageName,
            lastNotificationAgeMs = notifAge,
        )
    }

    private fun detectForegroundPackage(context: Context): String? {
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 30_000L, now)
            val event = UsageEvents.Event()
            var lastPkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    lastPkg = event.packageName
                }
            }
            lastPkg
        }.getOrNull()
    }
}
