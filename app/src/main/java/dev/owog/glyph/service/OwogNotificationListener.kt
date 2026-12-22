package dev.owog.glyph.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.owog.glyph.core.NavigationDirection
import dev.owog.glyph.core.NavigationParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class RecentNotification(
    val packageName: String,
    val timestampMs: Long,
)

data class ActiveDownloadState(
    val packageName: String,
    /** 0..100 for determinate progress, -1 for indeterminate download. */
    val progressPercent: Int,
    val updatedAtMs: Long,
)

data class ActiveNavigationState(
    val packageName: String,
    val direction: NavigationDirection,
    val updatedAtMs: Long,
)

/**
 * Optional rootless NotificationListenerService providing:
 * 1) Per-app 5-second notification glyph triggers (package name + timestamp only).
 * 2) Live download progress tracking (0..100%) from standard Android progress notifications
 *    (Chrome, Firefox, Play Store, DownloadManager, Telegram, etc.).
 * Never reads or stores personal message body text.
 */
class OwogNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        recomputeActiveDownload()
        recomputeActiveNavigation()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val pkg = posted.packageName ?: return
        if (pkg == applicationContext.packageName) return

        val navDir = extractNavigationDirection(posted)
        if (navDir != null) {
            _activeNavigation.value = ActiveNavigationState(
                packageName = pkg,
                direction = navDir,
                updatedAtMs = System.currentTimeMillis(),
            )
            return
        }

        val progress = extractDownloadProgress(posted)
        if (progress != null) {
            _activeDownload.value = ActiveDownloadState(
                packageName = pkg,
                progressPercent = progress,
                updatedAtMs = System.currentTimeMillis(),
            )
            return
        }

        // Ignore ongoing and group-summary notifications for the popup alert trigger
        val flags = posted.notification?.flags ?: 0
        val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (!isOngoing && !isGroupSummary) {
            _lastNotification.value = RecentNotification(pkg, System.currentTimeMillis())
        }
        if (_activeDownload.value?.packageName == pkg) {
            recomputeActiveDownload()
        }
        if (NavigationParser.isNavigationPackage(pkg) || _activeNavigation.value?.packageName == pkg) {
            recomputeActiveNavigation()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        val pkg = sbn?.packageName
        if (pkg == null || _activeDownload.value?.packageName == pkg) {
            recomputeActiveDownload()
        }
        if (pkg == null || NavigationParser.isNavigationPackage(pkg) || _activeNavigation.value?.packageName == pkg) {
            recomputeActiveNavigation()
        }
    }

    private fun recomputeActiveNavigation() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val best = active
            .asSequence()
            .filter { it.packageName != applicationContext.packageName }
            .mapNotNull { sbn ->
                val dir = extractNavigationDirection(sbn) ?: return@mapNotNull null
                ActiveNavigationState(sbn.packageName, dir, System.currentTimeMillis())
            }
            .firstOrNull()
        _activeNavigation.value = best
    }

    private fun recomputeActiveDownload() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val best = active
            .asSequence()
            .filter { it.packageName != applicationContext.packageName }
            .mapNotNull { sbn ->
                val pct = extractDownloadProgress(sbn) ?: return@mapNotNull null
                ActiveDownloadState(sbn.packageName, pct, System.currentTimeMillis())
            }
            .sortedByDescending { it.progressPercent }
            .firstOrNull()
        _activeDownload.value = best
    }

    companion object {
        private val _lastNotification = MutableStateFlow<RecentNotification?>(null)
        val lastNotification: StateFlow<RecentNotification?> = _lastNotification.asStateFlow()

        private val _activeDownload = MutableStateFlow<ActiveDownloadState?>(null)
        val activeDownload: StateFlow<ActiveDownloadState?> = _activeDownload.asStateFlow()

        private val _activeNavigation = MutableStateFlow<ActiveNavigationState?>(null)
        val activeNavigation: StateFlow<ActiveNavigationState?> = _activeNavigation.asStateFlow()

        fun extractNavigationDirection(sbn: StatusBarNotification): NavigationDirection? {
            val pkg = sbn.packageName ?: return null
            if (!NavigationParser.isNavigationPackage(pkg)) return null
            val notification = sbn.notification ?: return null
            val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
            if (!isOngoing) return null
            val extras = notification.extras ?: return null
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            return NavigationParser.parseFromNotification(pkg, title, text)
        }

        private val DOWNLOAD_KEYWORDS = listOf(
            "download", "indir", "updating", "güncellen", "installing", "yüklen",
        )

        fun extractDownloadProgress(sbn: StatusBarNotification): Int? {
            val notification = sbn.notification ?: return null
            val extras = notification.extras ?: return null
            val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
            val current = extras.getInt(Notification.EXTRA_PROGRESS, -1)
            val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)

            // Ignore media playback notifications that sometimes use progress extras
            val template = extras.getString(Notification.EXTRA_TEMPLATE) ?: ""
            if (template.contains("MediaStyle", ignoreCase = true)) return null

            if (max > 0 && current in 0..max) {
                if (current == max && (notification.flags and Notification.FLAG_ONGOING_EVENT) == 0) {
                    return null
                }
                return ((current.toDouble() / max.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
            }

            if (indeterminate) {
                val pkg = sbn.packageName.orEmpty().lowercase()
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase().orEmpty()
                val looksLikeDownload = pkg.contains("download") ||
                    pkg.contains("vending") ||
                    DOWNLOAD_KEYWORDS.any { title.contains(it) }
                if (looksLikeDownload) return -1
            }
            return null
        }
    }
}
