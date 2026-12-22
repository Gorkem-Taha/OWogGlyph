package dev.owog.glyph.service

import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.core.PowerSuppressionReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveGlyphStatus(
    val activeTrigger: GlyphTrigger? = null,
    val activeAnimationId: String? = null,
    val activePackage: String? = null,
    val suppressionReason: PowerSuppressionReason? = null,
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val musicPlaying: Boolean = false,
)

data class ActiveTimerState(
    val totalSeconds: Int,
    val endEpochMs: Long,
)

/**
 * Process-local runtime coordinator preventing conflicts between:
 * - Official Nothing Glyph Toy service ([OwogGlyphToyService])
 * - Live background monitor service ([LiveGlyphMonitorService])
 * - Interactive Pixel Editor live LED test mode
 *
 * Also manages the built-in Pomodoro/countdown timer and exposes live LED status to the UI.
 */
object GlyphRuntimeCoordinator {
    private const val TIMER_DONE_HOLD_MS = 6_000L

    private val _liveServiceRunning = MutableStateFlow(false)
    val liveServiceRunning: StateFlow<Boolean> = _liveServiceRunning.asStateFlow()

    private val _toyServiceBound = MutableStateFlow(false)
    val toyServiceBound: StateFlow<Boolean> = _toyServiceBound.asStateFlow()

    private val _editorLivePreviewActive = MutableStateFlow(false)
    val editorLivePreviewActive: StateFlow<Boolean> = _editorLivePreviewActive.asStateFlow()

    private val _liveStatus = MutableStateFlow(LiveGlyphStatus())
    val liveStatus: StateFlow<LiveGlyphStatus> = _liveStatus.asStateFlow()

    private val _activeTimer = MutableStateFlow<ActiveTimerState?>(null)
    val activeTimer: StateFlow<ActiveTimerState?> = _activeTimer.asStateFlow()

    private val _hardwareSupported = MutableStateFlow(true)
    val hardwareSupported: StateFlow<Boolean> = _hardwareSupported.asStateFlow()

    private val _pendingExternalBackupJson = MutableStateFlow<String?>(null)
    val pendingExternalBackupJson: StateFlow<String?> = _pendingExternalBackupJson.asStateFlow()

    fun setHardwareSupported(supported: Boolean) {
        _hardwareSupported.value = supported
    }

    fun offerExternalBackup(rawJson: String) {
        _pendingExternalBackupJson.value = rawJson
    }

    fun clearPendingExternalBackup() {
        _pendingExternalBackupJson.value = null
    }

    fun setLiveServiceRunning(running: Boolean) {
        _liveServiceRunning.value = running
        if (!running && !_toyServiceBound.value) {
            _liveStatus.value = LiveGlyphStatus()
        }
    }

    fun setToyServiceBound(bound: Boolean) {
        _toyServiceBound.value = bound
        if (!bound && !_liveServiceRunning.value) {
            _liveStatus.value = LiveGlyphStatus()
        }
    }

    fun setEditorLivePreviewActive(active: Boolean) {
        _editorLivePreviewActive.value = active
    }

    fun updateLiveStatus(status: LiveGlyphStatus) {
        if (_liveStatus.value != status) {
            _liveStatus.value = status
        }
    }

    fun startTimerMinutes(minutes: Int) {
        val totalSec = (minutes.coerceIn(1, 180)) * 60
        _activeTimer.value = ActiveTimerState(
            totalSeconds = totalSec,
            endEpochMs = System.currentTimeMillis() + totalSec * 1_000L,
        )
    }

    fun stopTimer() {
        _activeTimer.value = null
    }

    /**
     * Returns Pair(remainingSeconds, totalSeconds) while timer is running or within the
     * 6-second completion checkmark celebration window, or null once finished.
     */
    fun readTimerSnapshot(nowMs: Long = System.currentTimeMillis()): Pair<Int, Int>? {
        val t = _activeTimer.value ?: return null
        val diffMs = t.endEpochMs - nowMs
        if (diffMs < -TIMER_DONE_HOLD_MS) {
            _activeTimer.value = null
            return null
        }
        val remSec = if (diffMs <= 0L) 0 else ((diffMs + 999L) / 1_000L).toInt()
        return Pair(remSec.coerceIn(0, t.totalSeconds), t.totalSeconds)
    }
}
