package dev.owog.glyph.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.atomic.AtomicLong

/**
 * Privacy-first optional rootless AccessibilityService for detecting active keyboard typing.
 * - `canRetrieveWindowContent="false"`: NEVER reads or stores any typed text or passwords.
 * - Only records a monotonic timestamp whenever a typing event occurs.
 */
class OwogTypingAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            lastTypingEventMs.set(System.currentTimeMillis())
        }
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val TYPING_ACTIVE_WINDOW_MS = 2_600L
        private val lastTypingEventMs = AtomicLong(0L)

        fun isTypingNow(nowMs: Long = System.currentTimeMillis()): Boolean {
            val ts = lastTypingEventMs.get()
            return ts > 0L && (nowMs - ts) in 0L..TYPING_ACTIVE_WINDOW_MS
        }
    }
}
