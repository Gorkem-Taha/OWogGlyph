package dev.owog.glyph.core

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

@Serializable
enum class NavigationDirection {
    LEFT,
    RIGHT,
    STRAIGHT,
    UTURN,
    ARRIVED,
}

/**
 * Pure parser converting navigation notification titles/texts (Google Maps, Waze,
 * Yandex, OsmAnd, HERE) in English and Turkish into a clean [NavigationDirection].
 */
object NavigationParser {

    private val SUPPORTED_NAV_PACKAGES = setOf(
        "com.google.android.apps.maps",
        "com.waze",
        "ru.yandex.yandexmaps",
        "ru.yandex.yandexnavi",
        "com.here.app.maps",
        "net.osmand",
        "net.osmand.plus",
    )

    fun isNavigationPackage(packageName: String?): Boolean {
        val pkg = packageName?.lowercase()?.trim() ?: return false
        return pkg in SUPPORTED_NAV_PACKAGES || pkg.startsWith("net.osmand")
    }

    fun parseFromNotification(
        packageName: String?,
        title: String?,
        text: String?,
    ): NavigationDirection? {
        if (!isNavigationPackage(packageName)) return null
        val combined = "${title.orEmpty()} ${text.orEmpty()}".lowercase().trim()
        if (combined.isBlank()) return null

        return when {
            containsAny(combined, "u-turn", "u turn", "u dönüş", "u donus", "geri dön", "geri don") ->
                NavigationDirection.UTURN

            containsAny(combined, "arrived", "destination", "vardınız", "vardiniz", "hedefe", "ulaştınız", "ulastiniz") ->
                NavigationDirection.ARRIVED

            containsAny(
                combined,
                "turn left", "keep left", "slight left", "sharp left", "exit left", "head left",
                "sola dön", "sola don", "soldan", "sol şerit", "sol serit", "sola ", " sola",
            ) -> NavigationDirection.LEFT

            containsAny(
                combined,
                "turn right", "keep right", "slight right", "sharp right", "exit right", "head right",
                "sağa dön", "saga don", "sağdan", "sagdan", "sağ şerit", "sag serit", "sağa ", "saga ", " sağa",
            ) -> NavigationDirection.RIGHT

            containsAny(
                combined,
                "straight", "continue", "head ", "proceed", "roundabout", "merge",
                "düz", "duz", "devam", "ilerle", "kavşak", "kavsak",
            ) -> NavigationDirection.STRAIGHT

            else -> null
        }
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}

/**
 * Dynamic 25x25 LED renderers for Live Digital Clock, Pomodoro / Countdown Timer,
 * and turn-by-turn Navigation Arrows.
 */
object DynamicModesRenderer {

    /**
     * Vertical stacked 3x5 digital clock ("HH" on top, blinking separator, "MM" below)
     * encircled by a clockwise 60-second outer rim progress arc.
     */
    fun renderLiveClockFrame(hour: Int, minute: Int, second: Int): GlyphFrame {
        val hh = String.format(Locale.US, "%02d", hour.coerceIn(0, 23))
        val mm = String.format(Locale.US, "%02d", minute.coerceIn(0, 59))
        val sec = second.coerceIn(0, 59)
        val sweep = ((sec + 1) / 60.0) * 2.0 * PI

        return CanvasBuilder().apply {
            drawOuterArc(this, sweep, tipBright = 255, arcBright = 95, bgBright = 22)

            // Top row: HH (width = 7px -> x = 9..15, y = 5..9)
            val hw = PixelFont.measureWidth(hh, PixelFontSize.MICRO_3X5)
            PixelFont.drawText(this, hh, (MatrixGeometry.SIZE - hw) / 2, 5, PixelFontSize.MICRO_3X5, 255)

            // Middle blinking separator dots (y = 12)
            val sepB = if (sec % 2 == 0) 200 else 55
            set(10, 12, sepB)
            set(14, 12, sepB)

            // Bottom row: MM (y = 14..18)
            val mw = PixelFont.measureWidth(mm, PixelFontSize.MICRO_3X5)
            PixelFont.drawText(this, mm, (MatrixGeometry.SIZE - mw) / 2, 14, PixelFontSize.MICRO_3X5, 225)
        }.buildFrame(500)
    }

    /**
     * Countdown / Pomodoro timer:
     * - Outer circular rim depletes smoothly with remaining fraction.
     * - Center shows remaining minutes ("25M") or final seconds ("42S").
     * - Displays a blinking checkmark when finished (remainingSeconds == 0).
     */
    fun renderLiveTimerFrame(
        remainingSeconds: Int,
        totalSeconds: Int,
        tick: Int,
    ): GlyphFrame {
        val safeTotal = totalSeconds.coerceAtLeast(1)
        val safeRem = remainingSeconds.coerceIn(0, safeTotal)

        if (safeRem == 0) {
            return CanvasBuilder().apply {
                val ringB = if (tick % 2 == 0) 255 else 110
                circleRing(12.0, 12.0, 11.9, 0.75, ringB)
                // Crisp checkmark in center
                line(7, 12, 11, 16, 255)
                line(7, 13, 11, 17, 255)
                line(11, 16, 18, 9, 255)
                line(11, 17, 18, 10, 255)
            }.buildFrame(220)
        }

        val fraction = safeRem.toDouble() / safeTotal.toDouble()
        val sweep = fraction * 2.0 * PI
        val label = if (safeRem >= 60) {
            val mins = (safeRem + 59) / 60
            "${mins}M"
        } else {
            "${safeRem}S"
        }

        return CanvasBuilder().apply {
            drawOuterArc(this, sweep, tipBright = 255, arcBright = 145, bgBright = 24)
            val w = PixelFont.measureWidth(label, PixelFontSize.MICRO_3X5)
            val sx = (MatrixGeometry.SIZE - w) / 2
            PixelFont.drawText(this, label, sx, 10, PixelFontSize.MICRO_3X5, 255)

            // Subtle ticking progress dots below label (y = 17)
            val activeDot = tick % 3
            for (d in 0..2) {
                set(10 + d * 2, 17, if (d == activeDot) 220 else 65)
            }
        }.buildFrame(300)
    }

    /**
     * High-contrast animated turn-by-turn navigation arrow for the 25x25 circular LED matrix.
     */
    fun renderNavigationFrame(direction: NavigationDirection, tick: Int): GlyphFrame {
        val shift = (tick % 3) - 1 // -1, 0, +1 smooth motion pulse
        return CanvasBuilder().apply {
            circleRing(12.0, 12.0, 12.1, 0.45, 45)
            when (direction) {
                NavigationDirection.LEFT -> {
                    val ox = -shift
                    // Thick horizontal shaft + bold left arrowhead
                    rect(10 + ox, 11, 9, 3, 215)
                    for (step in 0..5) {
                        val x = 6 + ox + step
                        for (dy in -step..step) {
                            set(x, 12 + dy, 255)
                        }
                    }
                }

                NavigationDirection.RIGHT -> {
                    val ox = shift
                    rect(6 + ox, 11, 9, 3, 215)
                    for (step in 0..5) {
                        val x = 18 + ox - step
                        for (dy in -step..step) {
                            set(x, 12 + dy, 255)
                        }
                    }
                }

                NavigationDirection.STRAIGHT -> {
                    val oy = -shift
                    rect(11, 10 + oy, 3, 9, 215)
                    for (step in 0..5) {
                        val y = 6 + oy + step
                        for (dx in -step..step) {
                            set(12 + dx, y, 255)
                        }
                    }
                }

                NavigationDirection.UTURN -> {
                    // Right vertical stem up -> top arch -> left stem down with downward arrow
                    rect(16, 9, 2, 10, 200)
                    rect(8, 7, 10, 2, 220)
                    rect(8, 9, 2, 7, 235)
                    val tipY = 17 + (if (tick % 2 == 0) 1 else 0)
                    for (step in 0..3) {
                        val y = tipY - step
                        for (dx in -step..step) {
                            set(9 + dx, y, 255)
                        }
                    }
                }

                NavigationDirection.ARRIVED -> {
                    val pulse = if (tick % 2 == 0) 255 else 160
                    circleRing(12.0, 12.0, 8.8, 0.85, pulse)
                    line(8, 12, 11, 15, 255)
                    line(8, 13, 11, 16, 255)
                    line(11, 15, 17, 9, 255)
                    line(11, 16, 17, 10, 255)
                }
            }
        }.buildFrame(190)
    }

    private fun drawOuterArc(
        canvas: CanvasBuilder,
        sweepRadians: Double,
        tipBright: Int,
        arcBright: Int,
        bgBright: Int,
    ) {
        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                if (!MatrixGeometry.isInside(x, y)) continue
                val dx = x - 12.0
                val dy = y - 12.0
                val r = hypot(dx, dy)
                if (r !in 11.45..12.55) continue

                var a = atan2(dx, -dy)
                if (a < 0.0) a += 2.0 * PI
                if (a <= sweepRadians + 0.06) {
                    val isTip = abs(a - sweepRadians) < 0.24
                    canvas.blendMax(x, y, if (isTip) tipBright else arcBright)
                } else {
                    canvas.blendMax(x, y, bgBright)
                }
            }
        }
    }
}
