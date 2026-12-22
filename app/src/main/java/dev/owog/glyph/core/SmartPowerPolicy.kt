package dev.owog.glyph.core

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class NightScheduleMode {
    OFF,
    DIM,
    SLEEP_LED_OFF,
}

@Serializable
data class NightScheduleConfig(
    val mode: NightScheduleMode = NightScheduleMode.OFF,
    val startHour: Int = 23,
    val startMinute: Int = 0,
    val endHour: Int = 7,
    val endMinute: Int = 0,
    val dimBrightnessPercent: Int = 15,
)

enum class PowerSuppressionReason {
    USER_PAUSED,
    POCKET_COVERED,
    NOT_FACE_DOWN,
    NIGHT_OFF,
}

data class PowerDecision(
    val allowOutput: Boolean,
    val effectiveBrightness: Int,
    val suppressionReason: PowerSuppressionReason? = null,
)

/**
 * Pure deterministic policy evaluating user pause, pocket proximity, Flip-to-Glyph
 * face-down filter, and night/quiet hours (including midnight wrap-around ranges).
 */
object SmartPowerPolicy {

    fun isWithinSchedule(
        currentHour: Int,
        currentMinute: Int,
        config: NightScheduleConfig,
    ): Boolean {
        if (config.mode == NightScheduleMode.OFF) return false
        val nowMin = currentHour.coerceIn(0, 23) * 60 + currentMinute.coerceIn(0, 59)
        val startMin = config.startHour.coerceIn(0, 23) * 60 + config.startMinute.coerceIn(0, 59)
        val endMin = config.endHour.coerceIn(0, 23) * 60 + config.endMinute.coerceIn(0, 59)

        if (startMin == endMin) return true // 24h schedule
        return if (startMin < endMin) {
            nowMin in startMin until endMin
        } else {
            // Wraps past midnight, e.g. 23:00 -> 07:00
            nowMin >= startMin || nowMin < endMin
        }
    }

    fun evaluate(
        userPaused: Boolean,
        pocketModeEnabled: Boolean,
        isProximityNear: Boolean,
        flipToGlyphOnly: Boolean,
        isFaceDown: Boolean,
        schedule: NightScheduleConfig,
        currentHour: Int,
        currentMinute: Int,
        baseBrightnessPercent: Int,
    ): PowerDecision {
        val clampedBase = baseBrightnessPercent.coerceIn(10, 100)

        if (userPaused) {
            return PowerDecision(
                allowOutput = false,
                effectiveBrightness = 0,
                suppressionReason = PowerSuppressionReason.USER_PAUSED,
            )
        }
        if (pocketModeEnabled && isProximityNear && !isFaceDown) {
            return PowerDecision(
                allowOutput = false,
                effectiveBrightness = 0,
                suppressionReason = PowerSuppressionReason.POCKET_COVERED,
            )
        }
        if (flipToGlyphOnly && !isFaceDown) {
            return PowerDecision(
                allowOutput = false,
                effectiveBrightness = 0,
                suppressionReason = PowerSuppressionReason.NOT_FACE_DOWN,
            )
        }

        val inNight = isWithinSchedule(currentHour, currentMinute, schedule)
        if (inNight && schedule.mode == NightScheduleMode.SLEEP_LED_OFF) {
            return PowerDecision(
                allowOutput = false,
                effectiveBrightness = 0,
                suppressionReason = PowerSuppressionReason.NIGHT_OFF,
            )
        }
        if (inNight && schedule.mode == NightScheduleMode.DIM) {
            val dimmed = minOf(clampedBase, schedule.dimBrightnessPercent.coerceIn(10, 50))
            return PowerDecision(
                allowOutput = true,
                effectiveBrightness = dimmed,
                suppressionReason = null,
            )
        }

        return PowerDecision(
            allowOutput = true,
            effectiveBrightness = clampedBase,
            suppressionReason = null,
        )
    }

    fun formatTime(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
}
