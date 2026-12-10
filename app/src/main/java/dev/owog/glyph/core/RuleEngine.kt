package dev.owog.glyph.core

import kotlinx.serialization.Serializable

@Serializable
enum class GlyphTrigger(val displayTitleTr: String, val subtitleTr: String, val defaultPriority: Int) {
    APP_NOTIFICATION("Uygulama Bildirimi", "Seçili uygulamadan yeni bildirim geldiğinde", 100),
    APP_FOREGROUND("Açık Uygulama", "Seçili uygulama ekranda açıkken", 80),
    CHARGING("Şarj Oluyor", "Telefon şarja takılıyken", 60),
    MUSIC_PLAYING("Müzik Çalıyor", "Herhangi bir uygulamadan ses/müzik çalarken", 50),
    DND_NIGHT("Gece / Rahatsız Etme", "Rahatsız Etme modu açıkken", 40),
    SCREEN_OFF_AOD("Ekran Kapalı (AOD)", "Telefon kilitliyken / kapalıyken", 20),
    SCREEN_ON("Ekran Açık (Varsayılan)", "Diğer kurallar eşleşmezse ekran açıkken", 10),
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
    const val NOTIFICATION_WINDOW_MS = 12_000L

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
        GlyphTrigger.APP_NOTIFICATION ->
            !rule.targetPackage.isNullOrBlank() &&
                state.lastNotificationPackage == rule.targetPackage &&
                state.lastNotificationAgeMs in 0..NOTIFICATION_WINDOW_MS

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
