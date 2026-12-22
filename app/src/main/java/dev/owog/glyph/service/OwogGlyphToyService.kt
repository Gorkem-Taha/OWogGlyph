package dev.owog.glyph.service

import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.nothing.ketchum.GlyphToy
import dev.owog.glyph.core.AudioGlyphRenderer
import dev.owog.glyph.core.DeviceState
import dev.owog.glyph.core.DynamicGlyphRenderer
import dev.owog.glyph.core.DynamicModesRenderer
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.core.PresetAnimations
import dev.owog.glyph.core.RuleEngine
import dev.owog.glyph.core.SmartPowerPolicy
import dev.owog.glyph.data.GlyphRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Official Nothing Glyph Toy & Always-On Display (AOD) Service.
 * - Long-pressing the back Glyph Button cycles through available animations (and back to Auto mode).
 * - In AOD mode (screen off), updates calmly on EVENT_AOD ticks off the main thread.
 * - Shares [GlyphRenderLoopController] and power-event session reclaim with [LiveGlyphMonitorService].
 */
class OwogGlyphToyService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var bridge: GlyphHardwareBridge? = null
    private var audioMonitor: AudioSpectrumMonitor? = null
    private var sensorGuard: GlyphSensorGuard? = null
    private var renderController: GlyphRenderLoopController? = null
    private var reclaimJob: Job? = null
    private var settingsWatchJob: Job? = null
    private var timerWatchJob: Job? = null
    @Volatile
    private var manualCycleIndex: Int = -1 // -1 = automatic rule engine
    private var receiverRegistered = false

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    Log.i("OWogToyService", "ACTION_POWER_CONNECTED received")
                    DeviceStateReader.notifyPowerEvent(connected = true)
                    triggerImmediateRefresh(reclaimGlyph = true)
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    Log.i("OWogToyService", "ACTION_POWER_DISCONNECTED received")
                    DeviceStateReader.notifyPowerEvent(connected = false)
                    triggerImmediateRefresh(reclaimGlyph = true)
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    DeviceStateReader.notifyBatteryIntent(intent)
                    triggerImmediateRefresh(reclaimGlyph = false)
                }
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_SCREEN_OFF,
                -> {
                    triggerImmediateRefresh(reclaimGlyph = false)
                }
            }
        }
    }

    private val toyHandler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            if (msg.what == GlyphToy.MSG_GLYPH_TOY) {
                val event = msg.data?.getString(GlyphToy.MSG_GLYPH_TOY_DATA)
                when (event) {
                    GlyphToy.EVENT_CHANGE -> {
                        val anims = GlyphRepository.state.value.allAnimations
                        if (anims.isNotEmpty()) {
                            manualCycleIndex = if (manualCycleIndex + 1 >= anims.size) -1 else manualCycleIndex + 1
                            renderController?.wake(forceRefresh = true)
                            if (renderController?.isRunning != true) renderController?.start()
                        }
                    }
                    GlyphToy.EVENT_AOD -> {
                        scope.launch { renderSingleAodFrame() }
                    }
                }
            } else {
                super.handleMessage(msg)
            }
        }
    }

    private val messenger = Messenger(toyHandler)

    override fun onBind(intent: Intent?): IBinder {
        Log.i("OWogToyService", "onBind")
        GlyphRepository.init(this)
        GlyphRuntimeCoordinator.setToyServiceBound(true)
        registerStateReceiverIfNeeded()
        audioMonitor = AudioSpectrumMonitor(this)
        sensorGuard = GlyphSensorGuard(this) {
            renderController?.wake(forceRefresh = true)
        }
        renderController?.close()
        renderController = GlyphRenderLoopController(
            context = this,
            scope = scope,
            logPrefix = "TOY",
            shouldYield = {
                GlyphRuntimeCoordinator.editorLivePreviewActive.value ||
                    GlyphRuntimeCoordinator.liveServiceRunning.value
            },
            bridgeProvider = { bridge },
            audioMonitorProvider = { audioMonitor },
            sensorGuardProvider = { sensorGuard },
            resolveTarget = { deviceState -> resolveActiveWithTrigger(deviceState) },
        )

        settingsWatchJob?.cancel()
        settingsWatchJob = scope.launch {
            GlyphRepository.state.collect { st ->
                sensorGuard?.updateConfig(
                    pocketModeEnabled = st.data.pocketModeEnabled,
                    flipToGlyphOnly = st.data.flipToGlyphOnly,
                )
                renderController?.wake(forceRefresh = true)
            }
        }
        timerWatchJob?.cancel()
        timerWatchJob = scope.launch {
            GlyphRuntimeCoordinator.activeTimer.collect {
                renderController?.wake(forceRefresh = true)
            }
        }

        val hw = GlyphHardwareBridge(this, GlyphHardwareBridge.Mode.TOY)
        bridge = hw
        hw.connect {
            renderController?.start()
        }
        return messenger.binder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i("OWogToyService", "onUnbind")
        cleanupActiveResources()
        return false
    }

    override fun onDestroy() {
        cleanupActiveResources()
        scope.cancel()
        super.onDestroy()
    }

    private fun cleanupActiveResources() {
        GlyphRuntimeCoordinator.setToyServiceBound(false)
        settingsWatchJob?.cancel()
        timerWatchJob?.cancel()
        reclaimJob?.cancel()
        renderController?.close()
        renderController = null
        sensorGuard?.release()
        sensorGuard = null
        unregisterStateReceiverIfNeeded()
        audioMonitor?.stop()
        audioMonitor = null
        bridge?.disconnect()
        bridge = null
    }

    private fun registerStateReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(this, stateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    private fun unregisterStateReceiverIfNeeded() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(stateReceiver) }
        receiverRegistered = false
    }

    private fun triggerImmediateRefresh(reclaimGlyph: Boolean) {
        renderController?.wake(forceRefresh = true)
        if (reclaimGlyph) {
            reclaimJob?.cancel()
            reclaimJob = scope.launch {
                for (waitMs in listOf(450L, 900L)) {
                    delay(waitMs)
                    bridge?.reclaimSession()
                    renderController?.wake(forceRefresh = true)
                }
            }
        }
    }

    private fun resolveActiveWithTrigger(deviceState: DeviceState): Pair<GlyphTrigger?, GlyphAnimation?> {
        val appState = GlyphRepository.state.value
        val idx = manualCycleIndex
        if (idx in appState.allAnimations.indices) {
            return Pair(null, appState.allAnimations[idx])
        }
        val selectedId = appState.data.selectedToyAnimationId
        if (selectedId != null) {
            appState.allAnimations.find { it.id == selectedId }?.let { return Pair(null, it) }
        }
        val notifWindowMs = appState.data.notificationDurationSec * 1_000L
        val byId = appState.allAnimations.associateBy { it.id }
        val rule = RuleEngine.resolveRule(deviceState, appState.data.rules, byId.keys, notifWindowMs)
        val anim = rule?.let { byId[it.animationId] } ?: appState.allAnimations.firstOrNull()
        return Pair(rule?.trigger, anim)
    }

    private fun renderSingleAodFrame() {
        val appState = GlyphRepository.state.value
        val appData = appState.data
        val cal = Calendar.getInstance()
        val baseAodBrightness = (appData.masterBrightnessPercent * 0.55f).toInt().coerceIn(15, 70)
        val powerDecision = SmartPowerPolicy.evaluate(
            userPaused = appData.glyphPaused,
            pocketModeEnabled = appData.pocketModeEnabled,
            isProximityNear = sensorGuard?.isProximityNear == true,
            flipToGlyphOnly = appData.flipToGlyphOnly,
            isFaceDown = sensorGuard?.isFaceDown == true,
            schedule = appData.nightSchedule,
            currentHour = cal.get(Calendar.HOUR_OF_DAY),
            currentMinute = cal.get(Calendar.MINUTE),
            baseBrightnessPercent = baseAodBrightness,
        )
        if (!powerDecision.allowOutput) {
            bridge?.clear()
            return
        }
        val deviceState = DeviceStateReader.readCurrentState(
            this,
            allowAudioWhenScreenOff = appData.audioWaveOnScreenOff,
        ).copy(screenOn = false)
        val anim = RuleEngine.resolveAnimation(
            deviceState,
            appData.rules,
            appState.allAnimations,
            notificationWindowMs = appData.notificationDurationSec * 1_000L,
        ) ?: appState.allAnimations.firstOrNull() ?: return
        val aodBrightness = powerDecision.effectiveBrightness
        if (anim.id == PresetAnimations.ID_LIVE_CLOCK) {
            val frame = DynamicModesRenderer.renderLiveClockFrame(
                hour = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE),
                second = cal.get(Calendar.SECOND),
            )
            bridge?.renderFrame(frame, aodBrightness)
            return
        }
        if (anim.id == PresetAnimations.ID_POMODORO && deviceState.timerActive) {
            val frame = DynamicModesRenderer.renderLiveTimerFrame(
                deviceState.timerRemainingSeconds,
                deviceState.timerTotalSeconds,
                0,
            )
            bridge?.renderFrame(frame, aodBrightness)
            return
        }
        if (anim.id == PresetAnimations.ID_NAVIGATION && deviceState.navigationDirection != null) {
            val frame = DynamicModesRenderer.renderNavigationFrame(deviceState.navigationDirection!!, 0)
            bridge?.renderFrame(frame, aodBrightness)
            return
        }
        if (anim.id == PresetAnimations.ID_DOWNLOADING && deviceState.downloading) {
            val frame = DynamicGlyphRenderer.renderLiveDownloadFrame(deviceState.downloadProgressPercent, 0)
            bridge?.renderFrame(frame, aodBrightness)
            return
        }
        if (anim.id == PresetAnimations.ID_PLASMA_BATTERY && deviceState.charging) {
            val frame = DynamicGlyphRenderer.renderLiveChargingFrame(deviceState.batteryPercent, 0)
            bridge?.renderFrame(frame, aodBrightness)
            return
        }
        if (anim.id == PresetAnimations.ID_EQUALIZER && deviceState.musicPlaying) {
            val minuteTick = ((System.currentTimeMillis() / 60_000L) % 24).toInt()
            val bands = AudioGlyphRenderer.syntheticBands(minuteTick, deviceState.mediaVolumeFraction)
            val customIcon = AppIconPixelExtractor.getCenterIcon(this, deviceState.activeMediaPackage)
            val frame = AudioGlyphRenderer.renderAudioWaveFrame(
                packageName = deviceState.activeMediaPackage,
                bands = bands,
                tick = minuteTick,
                customIcon11x11 = customIcon,
                durationMs = 200,
            )
            bridge?.renderFrame(frame, aodBrightness)
            return
        }
        if (anim.frames.isEmpty()) return
        val minuteTick = ((System.currentTimeMillis() / 60_000L) % anim.frames.size).toInt()
        bridge?.renderFrame(anim.frames[minuteTick], aodBrightness)
    }
}

/** Shared rootless device state reader used by both Toy and Live Monitor services. */
object DeviceStateReader {
    private const val DOWNLOAD_STALE_MS = 15_000L
    private const val LAST_MEDIA_STALE_MS = 20_000L
    private const val POWER_OVERRIDE_MS = 2_500L
    private const val INITIAL_USAGE_LOOKBACK_MS = 300_000L // 5 min initial lookback

    @Volatile
    private var lastKnownMediaPackage: String? = null

    @Volatile
    private var lastKnownMediaAtMs: Long = 0L

    @Volatile
    private var powerEventConnected: Boolean? = null

    @Volatile
    private var powerEventAtMs: Long = 0L

    @Volatile
    private var lastBroadcastPlugged: Boolean? = null

    @Volatile
    private var lastBroadcastBatteryPct: Int? = null

    @Volatile
    private var lastBroadcastBatteryAtMs: Long = 0L

    @Volatile
    private var cachedForegroundPackage: String? = null

    @Volatile
    private var lastUsageQueryMs: Long = 0L

    fun notifyPowerEvent(connected: Boolean) {
        powerEventConnected = connected
        powerEventAtMs = System.currentTimeMillis()
        lastBroadcastPlugged = connected
        lastBroadcastBatteryAtMs = powerEventAtMs
    }

    fun notifyBatteryIntent(intent: Intent?) {
        if (intent == null) return
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
        } else {
            null
        }
        lastBroadcastPlugged = plugged
        if (pct != null) lastBroadcastBatteryPct = pct
        lastBroadcastBatteryAtMs = System.currentTimeMillis()
    }

    fun readCurrentState(context: Context, allowAudioWhenScreenOff: Boolean = true): DeviceState {
        val now = System.currentTimeMillis()
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val screenOn = pm.isInteractive

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val stickyPercent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
        } else {
            null
        }

        val bm = runCatching { context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager }.getOrNull()
        val bmCapacity = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        val batteryPercent = bmCapacity ?: lastBroadcastBatteryPct ?: stickyPercent

        val stickyPlugged = plugged != 0
        val freshBroadcastPlugged = if (now - lastBroadcastBatteryAtMs in 0L..5_000L) lastBroadcastPlugged else null
        val hwCharging = freshBroadcastPlugged ?: stickyPlugged
        val overrideVal = powerEventConnected
        val charging = if (overrideVal != null && (now - powerEventAtMs) in 0L..POWER_OVERRIDE_MS) {
            if (stickyPlugged == overrideVal) {
                powerEventConnected = null
            }
            overrideVal
        } else {
            powerEventConnected = null
            hwCharging
        }

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val audioMode = audio.mode
        val inCall = audioMode == AudioManager.MODE_IN_CALL ||
            audioMode == AudioManager.MODE_IN_COMMUNICATION

        val fgPkg = if (screenOn) {
            detectForegroundPackage(context, now)
        } else {
            cachedForegroundPackage = null
            lastUsageQueryMs = 0L
            null
        }

        val sessionPkg = detectActiveMediaSessionPackage(context)
        if (sessionPkg != null) {
            lastKnownMediaPackage = sessionPkg
            lastKnownMediaAtMs = now
        }

        val audioActive = !inCall && (audio.isMusicActive || sessionPkg != null)
        val musicPlaying = audioActive && (screenOn || allowAudioWhenScreenOff)

        val recentMediaPkg = if (now - lastKnownMediaAtMs in 0L..LAST_MEDIA_STALE_MS) {
            lastKnownMediaPackage
        } else {
            null
        }
        val activeMediaPackage = when {
            !audioActive -> null
            sessionPkg != null -> sessionPkg
            fgPkg != null -> fgPkg
            else -> recentMediaPkg
        }

        val maxVol = runCatching { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(15)
        val curVol = runCatching { audio.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(8)
        val volFraction = if (maxVol > 0) (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f) else 0.7f

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dndEnabled = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN

        val dl = OwogNotificationListener.activeDownload.value
        val dlValid = dl != null && (now - dl.updatedAtMs) in 0L..DOWNLOAD_STALE_MS

        val nav = OwogNotificationListener.activeNavigation.value
        val navDir = nav?.takeIf { (now - it.updatedAtMs) in 0L..45_000L }?.direction

        val timerSnap = GlyphRuntimeCoordinator.readTimerSnapshot(now)

        val recentNotif = OwogNotificationListener.lastNotification.value
        val notifAge = if (recentNotif != null) {
            (now - recentNotif.timestampMs).coerceAtLeast(0L)
        } else {
            Long.MAX_VALUE
        }

        return DeviceState(
            screenOn = screenOn,
            inCall = inCall,
            timerActive = timerSnap != null,
            timerRemainingSeconds = timerSnap?.first ?: 0,
            timerTotalSeconds = timerSnap?.second ?: 0,
            navigationDirection = navDir,
            typingActive = false,
            downloading = dlValid,
            downloadProgressPercent = if (dlValid) dl?.progressPercent else null,
            charging = charging,
            batteryPercent = batteryPercent,
            musicPlaying = musicPlaying,
            activeMediaPackage = activeMediaPackage,
            mediaVolumeFraction = volFraction,
            dndEnabled = dndEnabled,
            foregroundPackage = fgPkg,
            lastNotificationPackage = recentNotif?.packageName,
            lastNotificationAgeMs = notifAge,
        )
    }

    private fun detectActiveMediaSessionPackage(context: Context): String? {
        return runCatching {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val listener = ComponentName(context, OwogNotificationListener::class.java)
            val controllers = msm.getActiveSessions(listener)
            val playing = controllers.firstOrNull { ctrl ->
                val state = ctrl.playbackState?.state
                state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            }
            playing?.packageName?.takeIf { it.isNotBlank() && it != context.packageName }
        }.getOrNull()
    }

    @Synchronized
    private fun detectForegroundPackage(context: Context, now: Long): String? {
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val startMs = if (lastUsageQueryMs > 0L && now > lastUsageQueryMs) {
                (lastUsageQueryMs - 500L).coerceAtLeast(now - INITIAL_USAGE_LOOKBACK_MS)
            } else {
                now - INITIAL_USAGE_LOOKBACK_MS
            }
            val events = usm.queryEvents(startMs, now)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && !event.packageName.isNullOrBlank()) {
                    latestPkg = event.packageName
                }
            }
            lastUsageQueryMs = now
            if (latestPkg != null) {
                cachedForegroundPackage = latestPkg
            }
            cachedForegroundPackage
        }.getOrElse {
            cachedForegroundPackage = null
            null
        }
    }
}
