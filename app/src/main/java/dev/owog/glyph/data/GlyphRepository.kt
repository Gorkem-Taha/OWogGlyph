package dev.owog.glyph.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.get
import androidx.core.graphics.scale
import dev.owog.glyph.core.AudioWaveMode
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphCodec
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.GlyphFullBackup
import dev.owog.glyph.core.GlyphRule
import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.core.MatrixGeometry
import dev.owog.glyph.core.NightScheduleConfig
import dev.owog.glyph.core.PresetAnimations
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

@Serializable
data class GlyphStoreData(
    val schemaVersion: Int = CURRENT_STORE_SCHEMA,
    val masterBrightnessPercent: Int = 80,
    val liveMonitorEnabled: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val legalAcceptedVersion: Int = 0,
    val legalAcceptedAtEpochMs: Long = 0L,
    val glyphPaused: Boolean = false,
    val pocketModeEnabled: Boolean = true,
    val flipToGlyphOnly: Boolean = false,
    val nightSchedule: NightScheduleConfig = NightScheduleConfig(),
    val notificationDurationSec: Int = 5,
    val selectedToyAnimationId: String? = null, // null = automatic rule engine
    val audioWaveMode: AudioWaveMode = AudioWaveMode.AUTO_SYNC,
    val audioWaveOnScreenOff: Boolean = true,
    val customAnimations: List<GlyphAnimation> = emptyList(),
    val rules: List<GlyphRule> = PresetAnimations.defaultRules(),
) {
    companion object {
        const val CURRENT_STORE_SCHEMA = 5
        const val CURRENT_LEGAL_VERSION = 1
    }
}

data class GlyphAppState(
    val data: GlyphStoreData,
    val allAnimations: List<GlyphAnimation>,
)

/**
 * Single source of truth for animations, state/app rules, and user settings.
 * Persisted cleanly to app-private JSON without requiring root.
 */
object GlyphRepository {
    private const val STORE_FILE_NAME = "owogglyph_store.json"

    @Volatile
    private var initialized = false
    private lateinit var storeFile: File

    private val _state = MutableStateFlow(buildAppState(GlyphStoreData()))
    val state: StateFlow<GlyphAppState> = _state.asStateFlow()

    private val persistExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "OWogGlyphStoreIO").apply { isDaemon = true }
    }
    private val pendingWrite = AtomicReference<GlyphStoreData?>(null)

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        storeFile = File(context.applicationContext.filesDir, STORE_FILE_NAME)
        val loaded = loadFromDisk()
        _state.value = buildAppState(loaded)
        initialized = true
    }

    private fun buildAppState(data: GlyphStoreData): GlyphAppState {
        val builtIns = PresetAnimations.all()
        val merged = builtIns + data.customAnimations.map { it.copy(builtIn = false).normalized() }
        return GlyphAppState(data = data, allAnimations = merged)
    }

    private fun loadFromDisk(): GlyphStoreData {
        if (!storeFile.exists()) return GlyphStoreData()
        return runCatching {
            val raw = storeFile.readText()
            val decoded = GlyphCodec.json.decodeFromString<GlyphStoreData>(raw)
            migrateStoreIfNeeded(decoded)
        }.getOrElse {
            GlyphStoreData()
        }
    }

    /**
     * Migrates v1/v2 stores to v3 while preserving custom user animations, adding
     * default rules, and upgrading MUSIC_PLAYING priority above APP_FOREGROUND so
     * live app-logo + audio wave triggers whenever video/music plays in any app.
     */
    internal fun migrateStoreIfNeeded(data: GlyphStoreData): GlyphStoreData {
        if (data.schemaVersion >= GlyphStoreData.CURRENT_STORE_SCHEMA) return data
        var current = data
        if (current.schemaVersion < 2) {
            val existingIds = current.rules.map { it.id }.toSet()
            val updatedExisting = current.rules.map { rule ->
                if (rule.trigger == GlyphTrigger.SCREEN_ON && rule.animationId == PresetAnimations.ID_OWOG_PULSE) {
                    rule.copy(animationId = PresetAnimations.ID_AWAKE_EYES)
                } else {
                    rule
                }
            }
            val missingDefaults = PresetAnimations.defaultRules().filter { it.id !in existingIds }
            current = current.copy(
                schemaVersion = 2,
                rules = updatedExisting + missingDefaults,
            )
        }
        if (current.schemaVersion < 3) {
            val upgradedRules = current.rules.map { rule ->
                if (rule.trigger == GlyphTrigger.MUSIC_PLAYING && rule.targetPackage == null && rule.priority < GlyphTrigger.MUSIC_PLAYING.defaultPriority) {
                    rule.copy(priority = GlyphTrigger.MUSIC_PLAYING.defaultPriority)
                } else {
                    rule
                }
            }
            current = current.copy(
                schemaVersion = 3,
                rules = upgradedRules,
            )
        }
        if (current.schemaVersion < 4) {
            val hasAnyNotif = current.rules.any { it.trigger == GlyphTrigger.ANY_NOTIFICATION && it.targetPackage == null }
            val nextRules = if (hasAnyNotif) {
                current.rules
            } else {
                current.rules + GlyphRule(
                    id = "rule_state_any_notification",
                    trigger = GlyphTrigger.ANY_NOTIFICATION,
                    animationId = PresetAnimations.ID_HEARTBEAT,
                    enabled = false,
                )
            }
            current = current.copy(
                schemaVersion = 4,
                rules = nextRules,
            )
        }
        if (current.schemaVersion < 5) {
            val missingV5 = mutableListOf<GlyphRule>()
            if (current.rules.none { it.trigger == GlyphTrigger.TIMER_ACTIVE && it.targetPackage == null }) {
                missingV5 += GlyphRule(
                    id = "rule_state_timer",
                    trigger = GlyphTrigger.TIMER_ACTIVE,
                    animationId = PresetAnimations.ID_POMODORO,
                )
            }
            if (current.rules.none { it.trigger == GlyphTrigger.NAVIGATION && it.targetPackage == null }) {
                missingV5 += GlyphRule(
                    id = "rule_state_navigation",
                    trigger = GlyphTrigger.NAVIGATION,
                    animationId = PresetAnimations.ID_NAVIGATION,
                )
            }
            current = current.copy(
                schemaVersion = GlyphStoreData.CURRENT_STORE_SCHEMA,
                rules = current.rules + missingV5,
            )
        }
        return current
    }

    @Synchronized
    private fun update(transform: (GlyphStoreData) -> GlyphStoreData) {
        val next = transform(_state.value.data)
        _state.value = buildAppState(next)
        if (initialized) {
            schedulePersist(next)
        }
    }

    private fun schedulePersist(snapshot: GlyphStoreData) {
        val hadPending = pendingWrite.getAndSet(snapshot) != null
        if (!hadPending) {
            persistExecutor.execute {
                val latest = pendingWrite.getAndSet(null) ?: return@execute
                writeSnapshotAtomically(latest)
            }
        }
    }

    private fun writeSnapshotAtomically(snapshot: GlyphStoreData) {
        runCatching {
            val encoded = GlyphCodec.json.encodeToString(snapshot)
            val tmp = File(storeFile.parentFile, "$STORE_FILE_NAME.tmp")
            tmp.writeText(encoded)
            if (!tmp.renameTo(storeFile)) {
                tmp.copyTo(storeFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun setMasterBrightness(percent: Int) = update {
        it.copy(masterBrightnessPercent = percent.coerceIn(10, 100))
    }

    fun setLiveMonitorEnabled(enabled: Boolean) = update {
        it.copy(liveMonitorEnabled = enabled)
    }

    fun setAutoStartOnBoot(enabled: Boolean) = update {
        it.copy(autoStartOnBoot = enabled)
    }

    fun setOnboardingCompleted(completed: Boolean) = update {
        it.copy(onboardingCompleted = completed)
    }

    fun acceptLegalTerms(timestampMs: Long = System.currentTimeMillis()) = update {
        it.copy(
            legalAcceptedVersion = GlyphStoreData.CURRENT_LEGAL_VERSION,
            legalAcceptedAtEpochMs = timestampMs,
        )
    }

    fun setGlyphPaused(paused: Boolean) = update {
        it.copy(glyphPaused = paused)
    }

    fun setPocketModeEnabled(enabled: Boolean) = update {
        it.copy(pocketModeEnabled = enabled)
    }

    fun setFlipToGlyphOnly(enabled: Boolean) = update {
        it.copy(flipToGlyphOnly = enabled)
    }

    fun setNightSchedule(schedule: NightScheduleConfig) = update {
        it.copy(nightSchedule = schedule)
    }

    fun setNotificationDurationSec(seconds: Int) = update {
        it.copy(notificationDurationSec = seconds.coerceIn(3, 15))
    }

    fun setSelectedToyAnimation(animationId: String?) = update {
        it.copy(selectedToyAnimationId = animationId)
    }

    fun setAudioWaveMode(mode: AudioWaveMode) = update {
        it.copy(audioWaveMode = mode)
    }

    fun setAudioWaveOnScreenOff(enabled: Boolean) = update {
        it.copy(audioWaveOnScreenOff = enabled)
    }

    fun saveCustomAnimation(animation: GlyphAnimation) = update { current ->
        val clean = animation.copy(builtIn = false).normalized()
        val others = current.customAnimations.filterNot { it.id == clean.id }
        current.copy(customAnimations = listOf(clean) + others)
    }

    fun deleteCustomAnimation(id: String) = update { current ->
        val updatedRules = current.rules.mapNotNull { rule ->
            when {
                rule.animationId != id -> rule
                rule.targetPackage != null -> null
                else -> rule.copy(animationId = PresetAnimations.defaultAnimationIdFor(rule.trigger))
            }
        }
        current.copy(
            customAnimations = current.customAnimations.filterNot { it.id == id },
            rules = updatedRules,
            selectedToyAnimationId = if (current.selectedToyAnimationId == id) null else current.selectedToyAnimationId,
        )
    }

    fun importAnimations(rawJson: String): Result<Int> {
        return GlyphCodec.decodeImport(rawJson).map { imported ->
            update { current ->
                val builtInIds = PresetAnimations.all().map { it.id }.toSet()
                val byId = current.customAnimations.associateBy { it.id }.toMutableMap()
                val baseTs = System.currentTimeMillis()
                imported.forEachIndexed { idx, anim ->
                    val safeId = if (anim.id in builtInIds) {
                        "${anim.id}_imp_${baseTs}_$idx"
                    } else {
                        anim.id
                    }
                    byId[safeId] = anim.copy(id = safeId, builtIn = false).normalized()
                }
                current.copy(customAnimations = byId.values.toList())
            }
            imported.size
        }
    }

    fun upsertStateRule(trigger: GlyphTrigger, animationId: String, enabled: Boolean) = update { current ->
        val existing = current.rules.firstOrNull { it.trigger == trigger && it.targetPackage == null }
        val ruleId = existing?.id ?: "rule_state_${trigger.name.lowercase()}"
        val preservedPriority = existing?.priority ?: trigger.defaultPriority
        val nextRule = GlyphRule(
            id = ruleId,
            trigger = trigger,
            targetPackage = null,
            animationId = animationId,
            enabled = enabled,
            priority = preservedPriority,
        )
        val filtered = current.rules.filterNot { it.trigger == trigger && it.targetPackage == null }
        current.copy(rules = filtered + nextRule)
    }

    fun upsertAppRule(
        trigger: GlyphTrigger,
        packageName: String,
        appLabel: String,
        animationId: String,
        enabled: Boolean = true,
    ) = update { current ->
        val existing = current.rules.firstOrNull { it.trigger == trigger && it.targetPackage == packageName }
        val ruleId = existing?.id ?: "rule_app_${trigger.name.lowercase()}_$packageName"
        val preservedPriority = existing?.priority ?: trigger.defaultPriority
        val nextRule = GlyphRule(
            id = ruleId,
            trigger = trigger,
            targetPackage = packageName,
            targetAppLabel = appLabel,
            animationId = animationId,
            enabled = enabled,
            priority = preservedPriority,
        )
        val filtered = current.rules.filterNot { it.trigger == trigger && it.targetPackage == packageName }
        current.copy(rules = filtered + nextRule)
    }

    fun removeRule(ruleId: String) = update { current ->
        current.copy(rules = current.rules.filterNot { it.id == ruleId })
    }

    fun toggleRule(ruleId: String, enabled: Boolean) = update { current ->
        current.copy(
            rules = current.rules.map { if (it.id == ruleId) it.copy(enabled = enabled) else it },
        )
    }

    fun adjustRulePriority(ruleId: String, delta: Int) = update { current ->
        current.copy(
            rules = current.rules.map { rule ->
                if (rule.id == ruleId) {
                    rule.copy(priority = (rule.priority + delta).coerceIn(1, 200))
                } else {
                    rule
                }
            },
        )
    }

    fun resetRulePriorities() = update { current ->
        current.copy(
            rules = current.rules.map { it.copy(priority = it.trigger.defaultPriority) },
        )
    }

    fun exportFullBackupJson(): String {
        val d = _state.value.data
        return GlyphCodec.encodeFullBackup(
            GlyphFullBackup(
                exportedAtEpochMs = System.currentTimeMillis(),
                masterBrightnessPercent = d.masterBrightnessPercent,
                autoStartOnBoot = d.autoStartOnBoot,
                pocketModeEnabled = d.pocketModeEnabled,
                flipToGlyphOnly = d.flipToGlyphOnly,
                nightSchedule = d.nightSchedule,
                notificationDurationSec = d.notificationDurationSec,
                audioWaveMode = d.audioWaveMode,
                audioWaveOnScreenOff = d.audioWaveOnScreenOff,
                customAnimations = d.customAnimations,
                rules = d.rules,
            ),
        )
    }

    /** Restores a full OWogGlyph backup JSON; returns Pair(customAnimationsCount, rulesCount). */
    fun importFullBackupJson(rawJson: String): Result<Pair<Int, Int>> {
        return GlyphCodec.decodeFullBackup(rawJson).map { backup ->
            update { current ->
                current.copy(
                    schemaVersion = GlyphStoreData.CURRENT_STORE_SCHEMA,
                    masterBrightnessPercent = backup.masterBrightnessPercent,
                    autoStartOnBoot = backup.autoStartOnBoot,
                    pocketModeEnabled = backup.pocketModeEnabled,
                    flipToGlyphOnly = backup.flipToGlyphOnly,
                    nightSchedule = backup.nightSchedule,
                    notificationDurationSec = backup.notificationDurationSec,
                    audioWaveMode = backup.audioWaveMode,
                    audioWaveOnScreenOff = backup.audioWaveOnScreenOff,
                    customAnimations = backup.customAnimations,
                    rules = backup.rules.ifEmpty { PresetAnimations.defaultRules() },
                )
            }
            Pair(backup.customAnimations.size, backup.rules.size)
        }
    }

    /** Converts any Android [Bitmap] into a 25x25 monochrome circular [GlyphFrame]. */
    fun bitmapToGlyphFrame(bitmap: Bitmap, durationMs: Int = 250): GlyphFrame {
        val scaled = bitmap.scale(MatrixGeometry.SIZE, MatrixGeometry.SIZE)
        val pixels = MutableList(MatrixGeometry.PIXEL_COUNT) { 0 }
        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                if (!MatrixGeometry.isInside(x, y)) continue
                val c = scaled[x, y]
                val alpha = Color.alpha(c) / 255.0
                val lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) * alpha
                val v = lum.roundToInt().coerceIn(0, 255)
                pixels[MatrixGeometry.indexOf(x, y)] = if (v < 28) 0 else v
            }
        }
        return GlyphFrame(pixels, durationMs).normalized()
    }
}
