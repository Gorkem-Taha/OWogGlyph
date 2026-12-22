package dev.owog.glyph.service

import android.content.Context
import android.util.Log
import dev.owog.glyph.BuildConfig
import dev.owog.glyph.core.AudioGlyphRenderer
import dev.owog.glyph.core.AudioWaveMode
import dev.owog.glyph.core.DeviceState
import dev.owog.glyph.core.DynamicGlyphRenderer
import dev.owog.glyph.core.DynamicModesRenderer
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.core.PresetAnimations
import dev.owog.glyph.core.SmartPowerPolicy
import dev.owog.glyph.data.GlyphRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shared render loop controller driving both [LiveGlyphMonitorService] and [OwogGlyphToyService]
 * without duplicating polling, smart power checks, dynamic mode renderers, or frame timing.
 */
internal class GlyphRenderLoopController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val logPrefix: String,
    private val shouldYield: () -> Boolean,
    private val bridgeProvider: () -> GlyphHardwareBridge?,
    private val audioMonitorProvider: () -> AudioSpectrumMonitor?,
    private val sensorGuardProvider: () -> GlyphSensorGuard?,
    private val resolveTarget: (DeviceState) -> Pair<GlyphTrigger?, GlyphAnimation?>,
) {
    private val forceStateRefresh = AtomicBoolean(true)
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)
    private var loopJob: Job? = null

    val isRunning: Boolean
        get() = loopJob?.isActive == true

    fun wake(forceRefresh: Boolean = true) {
        if (forceRefresh) forceStateRefresh.set(true)
        wakeSignal.trySend(Unit)
    }

    fun start() {
        if (loopJob?.isActive == true) {
            wake(forceRefresh = true)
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
                context,
                allowAudioWhenScreenOff = GlyphRepository.state.value.data.audioWaveOnScreenOff,
            )

            while (isActive) {
                try {
                    if (shouldYield()) {
                        audioMonitorProvider()?.stop()
                        waitOrWake(350L)
                        continue
                    }

                    val appData = GlyphRepository.state.value.data
                    val now = System.currentTimeMillis()
                    val pollInterval = when {
                        cachedState.screenOn -> 350L
                        cachedState.musicPlaying -> 600L
                        else -> 1200L
                    }
                    val forced = forceStateRefresh.getAndSet(false)
                    if (forced || now - lastCheckMs >= pollInterval) {
                        cachedState = DeviceStateReader.readCurrentState(
                            context,
                            allowAudioWhenScreenOff = appData.audioWaveOnScreenOff,
                        )
                        lastCheckMs = now
                    } else {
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
                    val guard = sensorGuardProvider()
                    val powerDecision = SmartPowerPolicy.evaluate(
                        userPaused = appData.glyphPaused,
                        pocketModeEnabled = appData.pocketModeEnabled,
                        isProximityNear = guard?.isProximityNear == true,
                        flipToGlyphOnly = appData.flipToGlyphOnly,
                        isFaceDown = guard?.isFaceDown == true,
                        schedule = appData.nightSchedule,
                        currentHour = cal.get(Calendar.HOUR_OF_DAY),
                        currentMinute = cal.get(Calendar.MINUTE),
                        baseBrightnessPercent = baseBrightness,
                    )

                    if (!powerDecision.allowOutput) {
                        audioMonitorProvider()?.stop()
                        if (!ledClearedForSuppression) {
                            bridgeProvider()?.clear()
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

                    val (matchedTrigger, anim) = resolveTarget(cachedState)
                    if (BuildConfig.DEBUG && anim?.id != lastAnimId) {
                        Log.i(
                            "OWogState",
                            "$logPrefix anim -> ${anim?.id} (charging=${cachedState.charging}, bat=${cachedState.batteryPercent}%, screen=${cachedState.screenOn}, music=${cachedState.musicPlaying})",
                        )
                    }

                    GlyphRuntimeCoordinator.updateLiveStatus(
                        LiveGlyphStatus(
                            activeTrigger = matchedTrigger,
                            activeAnimationId = anim?.id,
                            activePackage = cachedState.activeMediaPackage ?: cachedState.foregroundPackage,
                            suppressionReason = null,
                            batteryPercent = cachedState.batteryPercent,
                            charging = cachedState.charging,
                            musicPlaying = cachedState.musicPlaying,
                        ),
                    )

                    if (anim == null || anim.frames.isEmpty()) {
                        audioMonitorProvider()?.stop()
                        bridgeProvider()?.clear()
                        waitOrWake(500L)
                        continue
                    }

                    val brightness = powerDecision.effectiveBrightness
                    val bridge = bridgeProvider()

                    // Dynamic live digital clock
                    if (anim.id == PresetAnimations.ID_LIVE_CLOCK) {
                        lastAnimId = anim.id
                        audioMonitorProvider()?.stop()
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
                        audioMonitorProvider()?.stop()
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
                        audioMonitorProvider()?.stop()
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
                        audioMonitorProvider()?.stop()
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
                        audioMonitorProvider()?.stop()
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

                    // Dynamic center app logo + vertical equalizer bars
                    if (anim.id == PresetAnimations.ID_EQUALIZER && cachedState.musicPlaying) {
                        lastAnimId = anim.id
                        val bands = if (appData.audioWaveMode == AudioWaveMode.AUTO_SYNC) {
                            audioMonitorProvider()?.sampleBands()
                                ?: AudioGlyphRenderer.syntheticBands(audioTick, cachedState.mediaVolumeFraction)
                        } else {
                            audioMonitorProvider()?.stop()
                            AudioGlyphRenderer.syntheticBands(audioTick, cachedState.mediaVolumeFraction)
                        }
                        val customIcon = AppIconPixelExtractor.getCenterIcon(
                            context,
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

                    audioMonitorProvider()?.stop()
                    if (anim.id != lastAnimId) {
                        lastAnimId = anim.id
                        frameIdx = 0
                    }

                    val clampedIdx = frameIdx.coerceIn(0, anim.frames.lastIndex)
                    val frame = anim.frames[clampedIdx]
                    bridge?.renderFrame(frame, brightness)
                    frameIdx = if (anim.loop) {
                        (clampedIdx + 1) % anim.frames.size
                    } else {
                        (clampedIdx + 1).coerceAtMost(anim.frames.lastIndex)
                    }

                    val delayMs = if (cachedState.screenOn) {
                        frame.durationMs.toLong()
                    } else {
                        frame.durationMs.toLong().coerceAtLeast(350L)
                    }
                    waitOrWake(delayMs)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "$logPrefix render loop recovered from error: ${t.message}")
                    waitOrWake(400L)
                }
            }
        }
    }

    fun stop() {
        loopJob?.cancel()
        loopJob = null
    }

    fun close() {
        stop()
        wakeSignal.close()
    }

    private suspend fun waitOrWake(delayMs: Long) {
        if (delayMs <= 0L) return
        withTimeoutOrNull(delayMs) {
            wakeSignal.receive()
        }
    }

    companion object {
        private const val TAG = "OWogRenderLoop"
    }
}
