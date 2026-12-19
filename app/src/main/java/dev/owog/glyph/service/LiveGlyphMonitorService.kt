package dev.owog.glyph.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.owog.glyph.MainActivity
import dev.owog.glyph.R
import dev.owog.glyph.core.AudioGlyphRenderer
import dev.owog.glyph.core.AudioWaveMode
import dev.owog.glyph.core.DynamicGlyphRenderer
import dev.owog.glyph.core.DynamicModesRenderer
import dev.owog.glyph.core.PresetAnimations
import dev.owog.glyph.core.RuleEngine
import dev.owog.glyph.core.SmartPowerPolicy
import dev.owog.glyph.data.GlyphRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Rootless live background service driving Nothing Phone (3)'s Glyph Matrix via
 * [GlyphMatrixManager.setAppMatrixFrame] according to live device states, calls, typing,
 * live download progress bars, live charging percentage, audio-reactive app logos,
 * 5-second notifications, and foreground app rules.
 */
class LiveGlyphMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var bridge: GlyphHardwareBridge? = null
    private var audioMonitor: AudioSpectrumMonitor? = null
    private var sensorGuard: GlyphSensorGuard? = null
    private var loopJob: Job? = null
    private var reclaimJob: Job? = null
    private var settingsWatchJob: Job? = null

    private val forceStateRefresh = AtomicBoolean(true)
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    Log.i(TAG, "ACTION_POWER_CONNECTED received")
                    DeviceStateReader.notifyPowerEvent(connected = true)
                    triggerImmediateRefresh(reclaimGlyph = true)
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    Log.i(TAG, "ACTION_POWER_DISCONNECTED received")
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

    override fun onCreate() {
        super.onCreate()
        GlyphRepository.init(this)
        GlyphRuntimeCoordinator.setLiveServiceRunning(true)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(this, stateReceiver, filter, ContextCompat.RECEIVER_EXPORTED)

        audioMonitor = AudioSpectrumMonitor(this)
        sensorGuard = GlyphSensorGuard(this) {
            forceStateRefresh.set(true)
            wakeSignal.trySend(Unit)
        }
        settingsWatchJob = scope.launch {
            GlyphRepository.state.collect { st ->
                sensorGuard?.updateConfig(
                    pocketModeEnabled = st.data.pocketModeEnabled,
                    flipToGlyphOnly = st.data.flipToGlyphOnly,
                )
                forceStateRefresh.set(true)
                wakeSignal.trySend(Unit)
            }
        }
        scope.launch {
            GlyphRuntimeCoordinator.activeTimer.collect {
                forceStateRefresh.set(true)
                wakeSignal.trySend(Unit)
            }
        }
        val hw = GlyphHardwareBridge(this, GlyphHardwareBridge.Mode.APP_LIVE)
        bridge = hw
        hw.connect { startRenderLoop() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            GlyphRepository.setLiveMonitorEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (loopJob == null || loopJob?.isActive != true) {
            bridge?.connect { startRenderLoop() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        GlyphRuntimeCoordinator.setLiveServiceRunning(false)
        settingsWatchJob?.cancel()
        reclaimJob?.cancel()
        loopJob?.cancel()
        sensorGuard?.release()
        sensorGuard = null
        audioMonitor?.stop()
        audioMonitor = null
        runCatching { unregisterReceiver(stateReceiver) }
        bridge?.disconnect()
        bridge = null
        wakeSignal.close()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun triggerImmediateRefresh(reclaimGlyph: Boolean) {
        forceStateRefresh.set(true)
        wakeSignal.trySend(Unit)
        if (reclaimGlyph) {
            // Nothing OS can briefly claim the Glyph Matrix on charger plug/unplug;
            // reclaim our app session right after the system animation finishes so frames never freeze.
            reclaimJob?.cancel()
            reclaimJob = scope.launch {
                for (waitMs in listOf(450L, 900L)) {
                    delay(waitMs)
                    bridge?.reclaimSession()
                    forceStateRefresh.set(true)
                    wakeSignal.trySend(Unit)
                }
            }
        }
    }

    private suspend fun waitOrWake(delayMs: Long) {
        if (delayMs <= 0L) return
        withTimeoutOrNull(delayMs) {
            wakeSignal.receive()
        }
    }

    private fun startRenderLoop() {
        if (loopJob?.isActive == true) {
            forceStateRefresh.set(true)
            wakeSignal.trySend(Unit)
            return
        }
        loopJob = scope.launch {
            var frameIdx = 0
            var downloadTick = 0
            var chargeTick = 0
            var timerTick = 0
            var navTick = 0
            var audioTick = 0
            var lastAnimId: String? = null
            var lastCheckMs = 0L
            var ledClearedForSuppression = false
            var cachedState = DeviceStateReader.readCurrentState(
                this@LiveGlyphMonitorService,
                allowAudioWhenScreenOff = GlyphRepository.state.value.data.audioWaveOnScreenOff,
            )

            while (isActive) {
                try {
                    // Yield only to interactive Pixel Editor LED test so previews don't fight each other
                    if (GlyphRuntimeCoordinator.editorLivePreviewActive.value) {
                        audioMonitor?.stop()
                        waitOrWake(350L)
                        continue
                    }

                    val appState = GlyphRepository.state.value
                    val appData = appState.data
                    val now = System.currentTimeMillis()
                    val pollInterval = when {
                        cachedState.screenOn -> 350L
                        cachedState.musicPlaying -> 600L
                        else -> 1200L
                    }
                    val forced = forceStateRefresh.getAndSet(false)
                    if (forced || now - lastCheckMs >= pollInterval) {
                        cachedState = DeviceStateReader.readCurrentState(
                            this@LiveGlyphMonitorService,
                            allowAudioWhenScreenOff = appData.audioWaveOnScreenOff,
                        )
                        lastCheckMs = now
                    } else {
                        // Always refresh time-sensitive notification age & live download % immediately
                        val notif = OwogNotificationListener.lastNotification.value
                        val dl = OwogNotificationListener.activeDownload.value
                        val dlActive = dl != null && (now - dl.updatedAtMs) in 0L..15_000L
                        val nav = OwogNotificationListener.activeNavigation.value
                        val navDir = nav?.takeIf { (now - it.updatedAtMs) in 0L..45_000L }?.direction
                        val timerSnap = GlyphRuntimeCoordinator.readTimerSnapshot(now)
                        cachedState = cachedState.copy(
                            timerActive = timerSnap != null,
                            timerRemainingSeconds = timerSnap?.first ?: 0,
                            timerTotalSeconds = timerSnap?.second ?: 0,
                            navigationDirection = navDir,
                            typingActive = cachedState.screenOn && OwogTypingAccessibilityService.isTypingNow(now),
                            downloading = dlActive,
                            downloadProgressPercent = if (dlActive) dl?.progressPercent else null,
                            lastNotificationPackage = notif?.packageName,
                            lastNotificationAgeMs = if (notif != null) (now - notif.timestampMs).coerceAtLeast(0L) else Long.MAX_VALUE,
                        )
                    }

                    val baseBrightness = if (cachedState.screenOn) {
                        appData.masterBrightnessPercent
                    } else {
                        (appData.masterBrightnessPercent * 0.55f).toInt().coerceIn(15, 70)
                    }
                    val cal = Calendar.getInstance()
                    val powerDecision = SmartPowerPolicy.evaluate(
                        userPaused = appData.glyphPaused,
                        pocketModeEnabled = appData.pocketModeEnabled,
                        isProximityNear = sensorGuard?.isProximityNear == true,
                        flipToGlyphOnly = appData.flipToGlyphOnly,
                        isFaceDown = sensorGuard?.isFaceDown == true,
                        schedule = appData.nightSchedule,
                        currentHour = cal.get(Calendar.HOUR_OF_DAY),
                        currentMinute = cal.get(Calendar.MINUTE),
                        baseBrightnessPercent = baseBrightness,
                    )

                    if (!powerDecision.allowOutput) {
                        audioMonitor?.stop()
                        if (!ledClearedForSuppression) {
                            bridge?.clear()
                            ledClearedForSuppression = true
                        }
                        GlyphRuntimeCoordinator.updateLiveStatus(
                            LiveGlyphStatus(
                                activeTrigger = null,
                                activeAnimationId = null,
                                activePackage = cachedState.activeMediaPackage ?: cachedState.foregroundPackage,
                                suppressionReason = powerDecision.suppressionReason,
                                batteryPercent = cachedState.batteryPercent,
                                charging = cachedState.charging,
                                musicPlaying = cachedState.musicPlaying,
                            ),
                        )
                        waitOrWake(500L)
                        continue
                    }
                    ledClearedForSuppression = false

                    val notifWindowMs = appData.notificationDurationSec * 1_000L
                    val byId = appState.allAnimations.associateBy { it.id }
                    val matchedRule = RuleEngine.resolveRule(
                        state = cachedState,
                        rules = appData.rules,
                        availableAnimationIds = byId.keys,
                        notificationWindowMs = notifWindowMs,
                    )
                    val anim = matchedRule?.let { byId[it.animationId] }
                    if (anim?.id != lastAnimId) {
                        Log.i(
                            "OWogState",
                            "LIVE anim -> ${anim?.id} (charging=${cachedState.charging}, bat=${cachedState.batteryPercent}%, screen=${cachedState.screenOn}, music=${cachedState.musicPlaying}, fg=${cachedState.foregroundPackage})",
                        )
                    }

                    GlyphRuntimeCoordinator.updateLiveStatus(
                        LiveGlyphStatus(
                            activeTrigger = matchedRule?.trigger,
                            activeAnimationId = anim?.id,
                            activePackage = cachedState.activeMediaPackage ?: cachedState.foregroundPackage,
                            suppressionReason = null,
                            batteryPercent = cachedState.batteryPercent,
                            charging = cachedState.charging,
                            musicPlaying = cachedState.musicPlaying,
                        ),
                    )

                    if (anim == null || anim.frames.isEmpty()) {
                        audioMonitor?.stop()
                        bridge?.clear()
                        waitOrWake(500L)
                        continue
                    }

                    val brightness = powerDecision.effectiveBrightness

                    // Dynamic live digital clock
                    if (anim.id == PresetAnimations.ID_LIVE_CLOCK) {
                        lastAnimId = anim.id
                        audioMonitor?.stop()
                        val clockCal = Calendar.getInstance()
                        val clockFrame = DynamicModesRenderer.renderLiveClockFrame(
                            hour = clockCal.get(Calendar.HOUR_OF_DAY),
                            minute = clockCal.get(Calendar.MINUTE),
                            second = clockCal.get(Calendar.SECOND),
                        )
                        bridge?.renderFrame(clockFrame, brightness)
                        waitOrWake(if (cachedState.screenOn) 500L else 1_000L)
                        continue
                    }

                    // Dynamic Pomodoro / countdown timer
                    if (anim.id == PresetAnimations.ID_POMODORO && cachedState.timerActive) {
                        lastAnimId = anim.id
                        audioMonitor?.stop()
                        val timerFrame = DynamicModesRenderer.renderLiveTimerFrame(
                            remainingSeconds = cachedState.timerRemainingSeconds,
                            totalSeconds = cachedState.timerTotalSeconds,
                            tick = timerTick++,
                        )
                        bridge?.renderFrame(timerFrame, brightness)
                        waitOrWake(if (cachedState.screenOn) timerFrame.durationMs.toLong() else 600L)
                        continue
                    }

                    // Dynamic turn-by-turn navigation arrows
                    if (anim.id == PresetAnimations.ID_NAVIGATION && cachedState.navigationDirection != null) {
                        lastAnimId = anim.id
                        audioMonitor?.stop()
                        val navFrame = DynamicModesRenderer.renderNavigationFrame(
                            direction = cachedState.navigationDirection!!,
                            tick = navTick++,
                        )
                        bridge?.renderFrame(navFrame, brightness)
                        waitOrWake(if (cachedState.screenOn) navFrame.durationMs.toLong() else 350L)
                        continue
                    }

                    // Dynamic live download bar + real-time percentage
                    if (anim.id == PresetAnimations.ID_DOWNLOADING && cachedState.downloading) {
                        lastAnimId = anim.id
                        audioMonitor?.stop()
                        val liveFrame = DynamicGlyphRenderer.renderLiveDownloadFrame(
                            cachedState.downloadProgressPercent,
                            downloadTick++,
                        )
                        bridge?.renderFrame(liveFrame, brightness)
                        waitOrWake(liveFrame.durationMs.toLong())
                        continue
                    }

                    // Dynamic live charging battery + real-time percentage
                    if (anim.id == PresetAnimations.ID_PLASMA_BATTERY && cachedState.charging) {
                        lastAnimId = anim.id
                        audioMonitor?.stop()
                        val liveChargeFrame = DynamicGlyphRenderer.renderLiveChargingFrame(
                            cachedState.batteryPercent,
                            chargeTick++,
                        )
                        bridge?.renderFrame(liveChargeFrame, brightness)
                        val delayMs = if (cachedState.screenOn) {
                            liveChargeFrame.durationMs.toLong()
                        } else {
                            liveChargeFrame.durationMs.toLong().coerceAtLeast(350L)
                        }
                        waitOrWake(delayMs)
                        continue
                    }

                    // Dynamic center app logo + outer inward radial audio wave (live Visualizer sync or synthetic)
                    if (anim.id == PresetAnimations.ID_EQUALIZER && cachedState.musicPlaying) {
                        lastAnimId = anim.id
                        val bands = if (appState.data.audioWaveMode == AudioWaveMode.AUTO_SYNC) {
                            audioMonitor?.sampleBands()
                                ?: AudioGlyphRenderer.syntheticBands(audioTick, cachedState.mediaVolumeFraction)
                        } else {
                            audioMonitor?.stop()
                            AudioGlyphRenderer.syntheticBands(audioTick, cachedState.mediaVolumeFraction)
                        }
                        val customIcon = AppIconPixelExtractor.getCenterIcon(
                            this@LiveGlyphMonitorService,
                            cachedState.activeMediaPackage,
                        )
                        val frameDuration = if (cachedState.screenOn) 70 else 125
                        val audioFrame = AudioGlyphRenderer.renderAudioWaveFrame(
                            packageName = cachedState.activeMediaPackage,
                            bands = bands,
                            tick = audioTick++,
                            customIcon11x11 = customIcon,
                            durationMs = frameDuration,
                        )
                        bridge?.renderFrame(audioFrame, brightness)
                        waitOrWake(frameDuration.toLong())
                        continue
                    }

                    audioMonitor?.stop()
                    if (anim.id != lastAnimId) {
                        lastAnimId = anim.id
                        frameIdx = 0
                    }

                    val frame = anim.frames[frameIdx % anim.frames.size]
                    bridge?.renderFrame(frame, brightness)
                    frameIdx = (frameIdx + 1) % anim.frames.size

                    val delayMs = if (cachedState.screenOn) {
                        frame.durationMs.toLong()
                    } else {
                        frame.durationMs.toLong().coerceAtLeast(350L)
                    }
                    waitOrWake(delayMs)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "Render loop recovered from error: ${t.message}")
                    waitOrWake(400L)
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.service_channel_name),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = getString(R.string.service_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LiveGlyphMonitorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_owog)
            .setContentTitle(getString(R.string.service_notif_title))
            .setContentText(getString(R.string.service_notif_text))
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.service_action_stop), stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val TAG = "OWogLiveService"
        const val CHANNEL_ID = "owogglyph_live_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_STOP = "dev.owog.glyph.ACTION_STOP_LIVE"

        fun start(context: Context) {
            GlyphRepository.setLiveMonitorEnabled(true)
            val intent = Intent(context, LiveGlyphMonitorService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            GlyphRepository.setLiveMonitorEnabled(false)
            context.stopService(Intent(context, LiveGlyphMonitorService::class.java))
        }
    }
}
