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
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.owog.glyph.MainActivity
import dev.owog.glyph.R
import dev.owog.glyph.core.RuleEngine
import dev.owog.glyph.data.GlyphRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Rootless live background service driving Nothing Phone (3)'s Glyph Matrix via
 * [GlyphMatrixManager.setAppMatrixFrame] according to live device states, calls,
 * live download progress bars, live charging percentage, audio-reactive app logos,
 * notifications, timers, navigation, and foreground app rules.
 */
class LiveGlyphMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var bridge: GlyphHardwareBridge? = null
    private var audioMonitor: AudioSpectrumMonitor? = null
    private var sensorGuard: GlyphSensorGuard? = null
    private var renderController: GlyphRenderLoopController? = null
    private var reclaimJob: Job? = null
    private var settingsWatchJob: Job? = null
    private var timerWatchJob: Job? = null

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
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(this, stateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        audioMonitor = AudioSpectrumMonitor(this)
        sensorGuard = GlyphSensorGuard(this) {
            renderController?.wake(forceRefresh = true)
        }

        renderController = GlyphRenderLoopController(
            context = this,
            scope = scope,
            logPrefix = "LIVE",
            shouldYield = { GlyphRuntimeCoordinator.editorLivePreviewActive.value },
            bridgeProvider = { bridge },
            audioMonitorProvider = { audioMonitor },
            sensorGuardProvider = { sensorGuard },
            resolveTarget = { deviceState ->
                val appState = GlyphRepository.state.value
                val notifWindowMs = appState.data.notificationDurationSec * 1_000L
                val byId = appState.allAnimations.associateBy { it.id }
                val matchedRule = RuleEngine.resolveRule(
                    state = deviceState,
                    rules = appState.data.rules,
                    availableAnimationIds = byId.keys,
                    notificationWindowMs = notifWindowMs,
                )
                Pair(matchedRule?.trigger, matchedRule?.let { byId[it.animationId] })
            },
        )

        settingsWatchJob = scope.launch {
            GlyphRepository.state.collect { st ->
                sensorGuard?.updateConfig(
                    pocketModeEnabled = st.data.pocketModeEnabled,
                    flipToGlyphOnly = st.data.flipToGlyphOnly,
                )
                renderController?.wake(forceRefresh = true)
            }
        }
        timerWatchJob = scope.launch {
            GlyphRuntimeCoordinator.activeTimer.collect {
                renderController?.wake(forceRefresh = true)
            }
        }

        val hw = GlyphHardwareBridge(this, GlyphHardwareBridge.Mode.APP_LIVE)
        bridge = hw
        hw.connect { renderController?.start() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            GlyphRepository.setLiveMonitorEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (renderController?.isRunning != true) {
            bridge?.connect { renderController?.start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        GlyphRuntimeCoordinator.setLiveServiceRunning(false)
        settingsWatchJob?.cancel()
        timerWatchJob?.cancel()
        reclaimJob?.cancel()
        renderController?.close()
        renderController = null
        sensorGuard?.release()
        sensorGuard = null
        audioMonitor?.stop()
        audioMonitor = null
        runCatching { unregisterReceiver(stateReceiver) }
        bridge?.disconnect()
        bridge = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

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
            .setSmallIcon(R.drawable.ic_stat_owog)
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

        fun start(context: Context): Boolean {
            return runCatching {
                val intent = Intent(context, LiveGlyphMonitorService::class.java)
                context.startForegroundService(intent)
                GlyphRepository.setLiveMonitorEnabled(true)
                true
            }.onFailure { err ->
                Log.w(TAG, "Unable to start LiveGlyphMonitorService: ${err.message}")
            }.getOrDefault(false)
        }

        fun startFromBoot(context: Context): Boolean {
            return runCatching {
                val intent = Intent(context, LiveGlyphMonitorService::class.java)
                context.startForegroundService(intent)
                true
            }.onFailure { err ->
                Log.w(TAG, "Unable to auto-start LiveGlyphMonitorService: ${err.message}")
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            GlyphRepository.setLiveMonitorEnabled(false)
            val stopIntent = Intent(context, LiveGlyphMonitorService::class.java)
            context.stopService(stopIntent)
        }
    }
}
