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
import androidx.core.app.NotificationCompat
import dev.owog.glyph.MainActivity
import dev.owog.glyph.R
import dev.owog.glyph.core.DynamicGlyphRenderer
import dev.owog.glyph.core.PresetAnimations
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
 * Rootless live background service driving Nothing Phone (3)'s Glyph Matrix via
 * [GlyphMatrixManager.setAppMatrixFrame] according to live device states, calls, typing,
 * live download progress bars, 5-second notifications, and foreground app rules.
 */
class LiveGlyphMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var bridge: GlyphHardwareBridge? = null
    private var loopJob: Job? = null

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // Picked up immediately on next fast tick
        }
    }

    override fun onCreate() {
        super.onCreate()
        GlyphRepository.init(this)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        registerReceiver(stateReceiver, filter)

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
        return START_STICKY
    }

    override fun onDestroy() {
        loopJob?.cancel()
        runCatching { unregisterReceiver(stateReceiver) }
        bridge?.disconnect()
        bridge = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startRenderLoop() {
        loopJob?.cancel()
        loopJob = scope.launch {
            var frameIdx = 0
            var downloadTick = 0
            var lastAnimId: String? = null
            var lastCheckMs = 0L
            var cachedState = DeviceStateReader.readCurrentState(this@LiveGlyphMonitorService)

            while (isActive) {
                val now = System.currentTimeMillis()
                val pollInterval = if (cachedState.screenOn) 350L else 1200L
                if (now - lastCheckMs >= pollInterval) {
                    cachedState = DeviceStateReader.readCurrentState(this@LiveGlyphMonitorService)
                    lastCheckMs = now
                } else {
                    // Always refresh time-sensitive 5s notification age & live download % immediately
                    val notif = OwogNotificationListener.lastNotification.value
                    val dl = OwogNotificationListener.activeDownload.value
                    val dlActive = dl != null && (now - dl.updatedAtMs) in 0L..15_000L
                    cachedState = cachedState.copy(
                        typingActive = cachedState.screenOn && OwogTypingAccessibilityService.isTypingNow(now),
                        downloading = dlActive,
                        downloadProgressPercent = if (dlActive) dl?.progressPercent else null,
                        lastNotificationPackage = notif?.packageName,
                        lastNotificationAgeMs = if (notif != null) (now - notif.timestampMs).coerceAtLeast(0L) else Long.MAX_VALUE,
                    )
                }

                val appState = GlyphRepository.state.value
                val anim = RuleEngine.resolveAnimation(
                    state = cachedState,
                    rules = appState.data.rules,
                    animations = appState.allAnimations,
                )

                if (anim == null || anim.frames.isEmpty()) {
                    bridge?.clear()
                    delay(500)
                    continue
                }

                val brightness = if (cachedState.screenOn) {
                    appState.data.masterBrightnessPercent
                } else {
                    (appState.data.masterBrightnessPercent * 0.55f).toInt().coerceIn(15, 70)
                }

                // Dynamic live download bar + real-time percentage
                if (anim.id == PresetAnimations.ID_DOWNLOADING && cachedState.downloading) {
                    val liveFrame = DynamicGlyphRenderer.renderLiveDownloadFrame(
                        cachedState.downloadProgressPercent,
                        downloadTick++,
                    )
                    bridge?.renderFrame(liveFrame, brightness)
                    delay(liveFrame.durationMs.toLong())
                    continue
                }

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
                delay(delayMs)
            }
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "OWogGlyph Canlı Matrix",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Durum, arama, yazma, indirme ve uygulama bazlı Glyph Matrix kontrolü"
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
            .setContentTitle("OWogGlyph Canlı Mod Aktif")
            .setContentText("Durum, bildirim ve uygulama kurallarına göre arka LED yönetiliyor")
            .setContentIntent(openIntent)
            .addAction(0, "Durdur", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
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
