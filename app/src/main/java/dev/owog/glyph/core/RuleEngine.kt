package dev.owog.glyph.core

import kotlinx.serialization.Serializable

@Serializable
enum class GlyphTrigger(val displayTitleTr: String, val subtitleTr: String, val defaultPriority: Int) {
    IN_CALL("Aramada / Konuşuyor", "Telefon veya WhatsApp/Discord sesli görüşmesindeyken", 120),
    APP_NOTIFICATION("Uygulama Bildirimi (5 sn)", "Seçili uygulamadan bildirim geldiğinde 5 sn yanar", 110),
    DOWNLOADING("İndirme Yapılıyor (% Bar)", "Dosya/uygulama indirirken canlı yüzde ve dolum barı", 95),
    TYPING("Yazı Yazıyor", "Klavyede yazı yazarken (isteğe bağlı erişilebilirlik)", 90),
    APP_FOREGROUND("Açık Uygulama", "Seçili uygulama ekranda açıkken", 80),
    CHARGING("Şarj Oluyor", "Telefon şarja takılıyken", 60),
    MUSIC_PLAYING("Müzik Çalıyor", "Herhangi bir uygulamadan ses/müzik çalarken", 50),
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
    val typingActive: Boolean = false,
    val downloading: Boolean = false,
    /** 0..100 for determinate progress, -1 for indeterminate, null if not downloading. */
    val downloadProgressPercent: Int? = null,
    val charging: Boolean = false,
    val musicPlaying: Boolean = false,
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
    ): GlyphRule? {
        val activeRules = rules
            .filter { it.enabled && it.animationId in availableAnimationIds }
            .sortedByDescending { it.priority }

        return activeRules.firstOrNull { rule -> matches(rule, state) }
    }

    fun resolveAnimation(
        state: DeviceState,
        rules: List<GlyphRule>,
        animations: List<GlyphAnimation>,
    ): GlyphAnimation? {
        val byId = animations.associateBy { it.id }
        val rule = resolveRule(state, rules, byId.keys) ?: return null
        return byId[rule.animationId]
    }

    private fun matches(rule: GlyphRule, state: DeviceState): Boolean = when (rule.trigger) {
        GlyphTrigger.IN_CALL -> state.inCall

        GlyphTrigger.APP_NOTIFICATION ->
            !rule.targetPackage.isNullOrBlank() &&
                state.lastNotificationPackage == rule.targetPackage &&
                state.lastNotificationAgeMs in 0..NOTIFICATION_WINDOW_MS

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
}
