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

/**
 * Process-local runtime coordinator preventing conflicts between:
 * - Official Nothing Glyph Toy service ([OwogGlyphToyService])
 * - Live background monitor service ([LiveGlyphMonitorService])
 * - Interactive Pixel Editor live LED test mode
 *
 * Also exposes real live service state and currently rendered LED status to the UI.
 */
object GlyphRuntimeCoordinator {
    private val _liveServiceRunning = MutableStateFlow(false)
    val liveServiceRunning: StateFlow<Boolean> = _liveServiceRunning.asStateFlow()

    private val _toyServiceBound = MutableStateFlow(false)
    val toyServiceBound: StateFlow<Boolean> = _toyServiceBound.asStateFlow()

    private val _editorLivePreviewActive = MutableStateFlow(false)
    val editorLivePreviewActive: StateFlow<Boolean> = _editorLivePreviewActive.asStateFlow()

    private val _liveStatus = MutableStateFlow(LiveGlyphStatus())
    val liveStatus: StateFlow<LiveGlyphStatus> = _liveStatus.asStateFlow()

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
}
