package dev.owog.glyph.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.owog.glyph.data.GlyphRepository

/**
 * Restores [LiveGlyphMonitorService] automatically after device reboot or app update
 * when the user had Live Mode enabled and boot auto-start is on.
 */
class OwogBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        GlyphRepository.init(context)
        val data = GlyphRepository.state.value.data
        if (data.liveMonitorEnabled && data.autoStartOnBoot) {
            runCatching {
                LiveGlyphMonitorService.start(context)
                Log.i(TAG, "Auto-started LiveGlyphMonitorService on $action")
            }.onFailure { err ->
                Log.w(TAG, "Failed to auto-start LiveGlyphMonitorService on $action: ${err.message}")
            }
        }
    }

    companion object {
        private const val TAG = "OWogBootReceiver"
    }
}
