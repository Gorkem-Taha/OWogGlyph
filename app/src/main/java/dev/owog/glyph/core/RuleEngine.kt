package dev.owog.glyph.core

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

@Serializable
enum class AudioWaveMode(val displayTitleTr: String, val subtitleTr: String) {
    AUTO_SYNC(
        "Gerçek Ses Senkronu",
        "Ses şiddetine göre canlı dalga (Mikrofon izni gerekir; yoksa ritmik moda geçer)",
    ),
    SYNTHETIC(
        "İzinsiz Ritmik Dalga",
        "Mikrofon izni ve yeşil nokta olmadan ses düzeyine duyarlı akıcı dalga",
    ),
}

@Serializable
enum class GlyphTrigger(val displayTitleTr: String, val subtitleTr: String, val defaultPriority: Int) {
    IN_CALL("Aramada / Konuşuyor", "Telefon veya WhatsApp/Discord sesli görüşmesindeyken", 120),
    APP_NOTIFICATION("Uygulama Bildirimi (5 sn)", "Seçili uygulamadan bildirim geldiğinde 5 sn yanar", 110),
    TIMER_ACTIVE("Pomodoro / Sayaç", "Uygulama içi geri sayım sayacı çalışırken", 108),
    ANY_NOTIFICATION("Genel Bildirim (Tüm Uygulamalar)", "Özel kuralı olmayan herhangi bir uygulamadan bildirim gelince", 105),
    NAVIGATION("Navigasyon Okları (Beta)", "Google Maps / Waze / Yandex yön bildiriminde dönüş okları", 100),
    DOWNLOADING("İndirme Yapılıyor (% Bar)", "Dosya/uygulama indirirken canlı yüzde ve dolum barı", 95),
    TYPING("Yazı Yazıyor", "Klavyede yazı yazarken (isteğe bağlı erişilebilirlik)", 90),
    MUSIC_PLAYING("Müzik / Ses Çalıyor", "Ortada ses gelen uygulamanın logosu, kenarlarda canlı dalga", 85),
    APP_FOREGROUND("Açık Uygulama", "Seçili uygulama ekranda açıkken", 80),
    CHARGING("Şarj Oluyor", "Telefon şarja takılıyken", 60),
    DND_NIGHT("Gece / Rahatsız Etme", "Rahatsız Etme modu açıkken", 40),
    SCREEN_OFF_AOD("Ekran Kapalı (AOD)", "Telefon kilitliyken / kapalıyken", 20),
    SCREEN_ON("Ekran Açık (Boşta)", "Diğer kurallar eşleşmezse ekran açıkken", 10),
}

@Serializable
data class GlyphRule(
    val id: String,
    val trigger: GlyphTrigger,
    val targetPackage: String? = null,
    val targetAppLabel: String? = null,
    val animationId: String,
    val enabled: Boolean = true,
    val priority: Int = trigger.defaultPriority,
)

data class DeviceState(
    val screenOn: Boolean = true,
    val inCall: Boolean = false,
    val timerActive: Boolean = false,
    val timerRemainingSeconds: Int = 0,
    val timerTotalSeconds: Int = 0,
    val navigationDirection: NavigationDirection? = null,
    val typingActive: Boolean = false,
    val downloading: Boolean = false,
    /** 0..100 for determinate progress, -1 for indeterminate, null if not downloading. */
    val downloadProgressPercent: Int? = null,
    val charging: Boolean = false,
    /** Current battery level 0..100 when available. */
    val batteryPercent: Int? = null,
    val musicPlaying: Boolean = false,
    val activeMediaPackage: String? = null,
    val mediaVolumeFraction: Float = 0.7f,
    val dndEnabled: Boolean = false,
    val foregroundPackage: String? = null,
    val lastNotificationPackage: String? = null,
    val lastNotificationAgeMs: Long = Long.MAX_VALUE,
)

/**
 * Pure deterministic rule resolver mapping live [DeviceState] to the highest-priority
 * matching [GlyphRule] and its [GlyphAnimation].
 */
object RuleEngine {
    /** Notification glyphs show for 5 seconds and then disappear back to the underlying state. */
    const val NOTIFICATION_WINDOW_MS = 5_000L

    fun resolveRule(
        state: DeviceState,
        rules: List<GlyphRule>,
        availableAnimationIds: Set<String>,
        notificationWindowMs: Long = NOTIFICATION_WINDOW_MS,
    ): GlyphRule? {
        val safeWindow = notificationWindowMs.coerceIn(1_000L, 60_000L)
        val activeRules = rules
            .filter { it.enabled && it.animationId in availableAnimationIds }
            .sortedByDescending { it.priority }

        return activeRules.firstOrNull { rule -> matches(rule, state, safeWindow) }
    }

    fun resolveAnimation(
        state: DeviceState,
        rules: List<GlyphRule>,
        animations: List<GlyphAnimation>,
        notificationWindowMs: Long = NOTIFICATION_WINDOW_MS,
    ): GlyphAnimation? {
        val byId = animations.associateBy { it.id }
        val rule = resolveRule(state, rules, byId.keys, notificationWindowMs) ?: return null
        return byId[rule.animationId]
    }

    private fun matches(rule: GlyphRule, state: DeviceState, notificationWindowMs: Long): Boolean = when (rule.trigger) {
        GlyphTrigger.IN_CALL -> state.inCall

        GlyphTrigger.APP_NOTIFICATION ->
            !rule.targetPackage.isNullOrBlank() &&
                state.lastNotificationPackage == rule.targetPackage &&
                state.lastNotificationAgeMs in 0..notificationWindowMs

        GlyphTrigger.TIMER_ACTIVE -> state.timerActive

        GlyphTrigger.ANY_NOTIFICATION ->
            !state.lastNotificationPackage.isNullOrBlank() &&
                state.lastNotificationAgeMs in 0..notificationWindowMs

        GlyphTrigger.NAVIGATION -> state.navigationDirection != null

        GlyphTrigger.DOWNLOADING -> state.downloading

        GlyphTrigger.TYPING -> state.screenOn && state.typingActive

        GlyphTrigger.APP_FOREGROUND ->
            state.screenOn &&
                !rule.targetPackage.isNullOrBlank() &&
                state.foregroundPackage == rule.targetPackage

        GlyphTrigger.CHARGING -> state.charging
        GlyphTrigger.MUSIC_PLAYING -> state.musicPlaying
        GlyphTrigger.DND_NIGHT -> state.dndEnabled
        GlyphTrigger.SCREEN_OFF_AOD -> !state.screenOn
        GlyphTrigger.SCREEN_ON -> state.screenOn
    }
}

/**
 * Dynamic frame renderer for live metrics that change continuously (such as real-time
 * download progress percentage + animated arrow + filling progress bar).
 */
object DynamicGlyphRenderer {

    fun renderLiveDownloadFrame(progressPercent: Int?, tick: Int): GlyphFrame {
        val clamped = progressPercent?.takeIf { it >= 0 }?.coerceIn(0, 100)
        return CanvasBuilder().apply {
            // Subtle circular perimeter
            circleRing(12.0, 12.0, 12.1, thickness = 0.45, brightness = 40)

            // Animated downward pixel arrow at top (y oscillates 3..5)
            val bob = tick % 3
            val ay = 3 + bob
            line(12, ay, 12, ay + 3, 255)
            set(10, ay + 2, 220); set(11, ay + 3, 255)
            set(14, ay + 2, 220); set(13, ay + 3, 255)
            set(12, ay + 4, 255)

            // Middle: compact 3x5 percentage text ("42%" or "100") or animated dots if indeterminate
            if (clamped != null) {
                val label = if (clamped >= 100) "100" else "$clamped%"
                val w = PixelFont.measureWidth(label, PixelFontSize.MICRO_3X5)
                val sx = (MatrixGeometry.SIZE - w) / 2
                PixelFont.drawText(this, label, sx, 10, PixelFontSize.MICRO_3X5, 255)
            } else {
                val activeDot = tick % 4
                for (i in 0..3) {
                    val b = if (i == activeDot) 255 else 75
                    rect(6 + i * 4, 11, 2, 2, b)
                }
            }

            // Bottom: framed progress bar (x = 5..19, y = 17..19 -> 13 inner columns)
            for (x in 5..19) {
                set(x, 17, 130)
                set(x, 20, 130)
            }
            set(5, 18, 130); set(5, 19, 130)
            set(19, 18, 130); set(19, 19, 130)

            val innerWidth = 13 // x = 6..18
            if (clamped != null) {
                val filled = ((clamped / 100.0) * innerWidth).toInt().coerceIn(0, innerWidth)
                for (i in 0 until filled) {
                    val isTip = i == filled - 1
                    val b = if (isTip) 255 else 185
                    set(6 + i, 18, b)
                    set(6 + i, 19, b)
                }
            } else {
                // Sliding 4-pixel bar for indeterminate downloads
                val pos = tick % (innerWidth - 3)
                for (i in 0..3) {
                    set(6 + pos + i, 18, 220)
                    set(6 + pos + i, 19, 220)
                }
            }
        }.buildFrame(180)
    }

    /**
     * Live charging animation synchronized with the real battery percentage (0..100):
     * - Outer circular arc fills clockwise according to battery %
     * - Crisp 3x5 real percentage text at top ("74%" / "100")
     * - Horizontal pixel battery filling in sync with battery % with flowing charge pulse
     * - Subtle pulsing lightning bolt indicator at bottom
     */
    fun renderLiveChargingFrame(batteryPercent: Int?, tick: Int): GlyphFrame {
        val pct = batteryPercent?.coerceIn(0, 100)
        val fraction = (pct ?: 50) / 100.0
        val sweepAngle = fraction * 2.0 * PI

        return CanvasBuilder().apply {
            // 1) Outer circular progress arc starting at 12 o'clock going clockwise
            for (y in 0 until MatrixGeometry.SIZE) {
                for (x in 0 until MatrixGeometry.SIZE) {
                    if (!MatrixGeometry.isInside(x, y)) continue
                    val dx = x - 12.0
                    val dy = y - 12.0
                    val r = hypot(dx, dy)
                    if (r !in 11.45..12.55) continue

                    // Angle clockwise from 12 o'clock (0..2*PI)
                    var a = atan2(dx, -dy)
                    if (a < 0.0) a += 2.0 * PI
                    if (a <= sweepAngle + 0.06) {
                        val isArcTip = kotlin.math.abs(a - sweepAngle) < 0.28 && (pct ?: 0) < 100
                        val b = when {
                            isArcTip && tick % 2 == 0 -> 255
                            isArcTip -> 185
                            else -> 115
                        }
                        blendMax(x, y, b)
                    } else {
                        blendMax(x, y, 24)
                    }
                }
            }

            // 2) Crisp 3x5 real battery percentage text at top (y = 5..9)
            val label = when {
                pct == null -> "--%"
                pct >= 100 -> "100"
                else -> "$pct%"
            }
            val labelWidth = PixelFont.measureWidth(label, PixelFontSize.MICRO_3X5)
            val labelX = (MatrixGeometry.SIZE - labelWidth) / 2
            PixelFont.drawText(this, label, labelX, 5, PixelFontSize.MICRO_3X5, 255)

            // 3) Horizontal pixel battery body (x = 5..18, y = 12..18) + terminal cap (x = 19, y = 14..16)
            val frameB = 165
            for (x in 5..18) {
                set(x, 12, frameB)
                set(x, 18, frameB)
            }
            for (y in 12..18) {
                set(5, y, frameB)
                set(18, y, frameB)
            }
            for (y in 14..16) set(19, y, 185)

            // Inner fill area: x = 7..16 (10 columns), y = 14..16 (3 rows)
            val innerCols = 10
            val filledCols = if (pct != null) {
                ((pct / 100.0) * innerCols).roundToInt().coerceIn(0, innerCols)
            } else {
                (tick % (innerCols + 1))
            }
            val pulseCol = tick % (innerCols + 3)

            for (c in 0 until filledCols) {
                val x = 7 + c
                val distToPulse = kotlin.math.abs(c - pulseCol)
                val colB = when {
                    pct == 100 -> 225
                    distToPulse == 0 -> 255
                    distToPulse == 1 -> 215
                    else -> 150
                }
                for (y in 14..16) set(x, y, colB)
            }

            // Soft blinking next-charge column when still charging (< 100%)
            if (pct != null && pct < 100 && filledCols < innerCols) {
                val blinkB = if (tick % 2 == 0) 145 else 45
                val nx = 7 + filledCols
                for (y in 14..16) set(nx, y, blinkB)
            }

            // 4) Mini pulsing lightning bolt under the battery (y = 20..22)
            val boltB = if (tick % 2 == 0) 245 else 135
            set(12, 20, boltB)
            set(11, 21, boltB); set(12, 21, boltB); set(13, 21, boltB)
            set(12, 22, boltB)
        }.buildFrame(220)
    }
}
