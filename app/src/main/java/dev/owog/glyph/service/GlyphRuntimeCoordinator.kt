package dev.owog.glyph.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-local runtime coordinator preventing conflicts between:
 * - Official Nothing Glyph Toy service ([OwogGlyphToyService])
 * - Live background monitor service ([LiveGlyphMonitorService])
 * - Interactive Pixel Editor live LED test mode
 *
 * Also exposes real live service state to the UI so the Live Mode switch never
 * shows stale "On" state after a reboot or OS process kill.
 */
object GlyphRuntimeCoordinator {
    private val _liveServiceRunning = MutableStateFlow(false)
    val liveServiceRunning: StateFlow<Boolean> = _liveServiceRunning.asStateFlow()

    private val _toyServiceBound = MutableStateFlow(false)
    val toyServiceBound: StateFlow<Boolean> = _toyServiceBound.asStateFlow()

    private val _editorLivePreviewActive = MutableStateFlow(false)
    val editorLivePreviewActive: StateFlow<Boolean> = _editorLivePreviewActive.asStateFlow()

    fun setLiveServiceRunning(running: Boolean) {
        _liveServiceRunning.value = running
    }

    fun setToyServiceBound(bound: Boolean) {
        _toyServiceBound.value = bound
    }

    fun setEditorLivePreviewActive(active: Boolean) {
        _editorLivePreviewActive.value = active
    }
}
