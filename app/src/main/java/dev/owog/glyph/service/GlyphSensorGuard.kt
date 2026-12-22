package dev.owog.glyph.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.min

/**
 * Low-power sensor listener for Pocket Mode (proximity) and Flip-to-Glyph (face-down).
 * Registers only the sensors actually enabled by the user and unregisters immediately
 * when disabled or when the parent service stops.
 */
class GlyphSensorGuard(
    context: Context,
    private val onStateChanged: () -> Unit,
) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val orientationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var proximityRegistered = false
    private var orientationRegistered = false

    @Volatile
    var isProximityNear: Boolean = false
        private set

    @Volatile
    var isFaceDown: Boolean = false
        private set

    @Synchronized
    fun updateConfig(pocketModeEnabled: Boolean, flipToGlyphOnly: Boolean) {
        val sm = sensorManager ?: return

        if (pocketModeEnabled && !proximityRegistered && proximitySensor != null) {
            runCatching {
                sm.registerListener(this, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
                proximityRegistered = true
            }
        } else if (!pocketModeEnabled && proximityRegistered) {
            runCatching { proximitySensor?.let { sm.unregisterListener(this, it) } }
            proximityRegistered = false
            isProximityNear = false
        }

        val needsOrientation = pocketModeEnabled || flipToGlyphOnly
        if (needsOrientation && !orientationRegistered && orientationSensor != null) {
            runCatching {
                sm.registerListener(this, orientationSensor, SensorManager.SENSOR_DELAY_NORMAL)
                orientationRegistered = true
            }
        } else if (!needsOrientation && orientationRegistered) {
            runCatching { orientationSensor?.let { sm.unregisterListener(this, it) } }
            orientationRegistered = false
            isFaceDown = false
        }
    }

    @Synchronized
    fun release() {
        if (proximityRegistered || orientationRegistered) {
            runCatching { sensorManager?.unregisterListener(this) }
        }
        proximityRegistered = false
        orientationRegistered = false
        isProximityNear = false
        isFaceDown = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val e = event ?: return
        when (e.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val threshold = min(e.sensor.maximumRange, 3.0f).coerceAtLeast(0.5f)
                val near = e.values.isNotEmpty() && e.values[0] < threshold
                if (near != isProximityNear) {
                    isProximityNear = near
                    onStateChanged()
                }
            }
            Sensor.TYPE_GRAVITY,
            Sensor.TYPE_ACCELEROMETER,
            -> {
                // Screen facing down on a flat surface has negative Z gravity (~ -9.8 m/s^2)
                val z = if (e.values.size >= 3) e.values[2] else 0f
                val faceDown = z < -7.5f
                if (faceDown != isFaceDown) {
                    isFaceDown = faceDown
                    onStateChanged()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
