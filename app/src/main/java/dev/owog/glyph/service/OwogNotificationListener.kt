package dev.owog.glyph.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RecentNotification(
    val packageName: String,
    val timestampMs: Long,
)

/**
 * Optional rootless notification listener allowing per-app notification pixel art triggers.
 * Only tracks package name and timestamp — never reads or stores notification message text.
 */
class OwogNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg == applicationContext.packageName) return
        _lastNotification.value = RecentNotification(pkg, System.currentTimeMillis())
    }

    companion object {
        private val _lastNotification = MutableStateFlow<RecentNotification?>(null)
        val lastNotification: StateFlow<RecentNotification?> = _lastNotification.asStateFlow()
    }
}
