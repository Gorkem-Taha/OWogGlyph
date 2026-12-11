package dev.owog.glyph.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import dev.owog.glyph.core.GlyphAnimation
import dev.owog.glyph.core.GlyphCodec
import dev.owog.glyph.core.GlyphFrame
import dev.owog.glyph.core.GlyphRule
import dev.owog.glyph.core.GlyphTrigger
import dev.owog.glyph.core.MatrixGeometry
import dev.owog.glyph.core.PresetAnimations
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import kotlin.math.roundToInt

@Serializable
data class GlyphStoreData(
    val schemaVersion: Int = CURRENT_STORE_SCHEMA,
    val masterBrightnessPercent: Int = 80,
    val liveMonitorEnabled: Boolean = false,
    val selectedToyAnimationId: String? = null, // null = automatic rule engine
    val customAnimations: List<GlyphAnimation> = emptyList(),
    val rules: List<GlyphRule> = PresetAnimations.defaultRules(),
) {
    companion object {
        const val CURRENT_STORE_SCHEMA = 2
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
     * Migrates v1 stores to v2 while preserving custom user animations and adding
     * new default state/app rules (Awake Eyes, Call, Typing, Download, Social/Bank/Mail).
     */
    private fun migrateStoreIfNeeded(data: GlyphStoreData): GlyphStoreData {
        if (data.schemaVersion >= GlyphStoreData.CURRENT_STORE_SCHEMA) return data
        val existingIds = data.rules.map { it.id }.toSet()
        val updatedExisting = data.rules.map { rule ->
            if (rule.trigger == GlyphTrigger.SCREEN_ON && rule.animationId == PresetAnimations.ID_OWOG_PULSE) {
                rule.copy(animationId = PresetAnimations.ID_AWAKE_EYES)
            } else {
                rule
            }
        }
        val missingDefaults = PresetAnimations.defaultRules().filter { it.id !in existingIds }
        return data.copy(
            schemaVersion = GlyphStoreData.CURRENT_STORE_SCHEMA,
            rules = updatedExisting + missingDefaults,
        )
    }

    @Synchronized
    private fun update(transform: (GlyphStoreData) -> GlyphStoreData) {
        val next = transform(_state.value.data)
        _state.value = buildAppState(next)
        if (initialized) {
            runCatching {
                val tmp = File(storeFile.parentFile, "$STORE_FILE_NAME.tmp")
                tmp.writeText(GlyphCodec.json.encodeToString(next))
                tmp.renameTo(storeFile)
            }
        }
    }

    fun setMasterBrightness(percent: Int) = update {
        it.copy(masterBrightnessPercent = percent.coerceIn(10, 100))
    }

    fun setLiveMonitorEnabled(enabled: Boolean) = update {
        it.copy(liveMonitorEnabled = enabled)
    }

    fun setSelectedToyAnimation(animationId: String?) = update {
        it.copy(selectedToyAnimationId = animationId)
    }

    fun saveCustomAnimation(animation: GlyphAnimation) = update { current ->
        val clean = animation.copy(builtIn = false).normalized()
        val others = current.customAnimations.filterNot { it.id == clean.id }
        current.copy(customAnimations = listOf(clean) + others)
    }

    fun deleteCustomAnimation(id: String) = update { current ->
        current.copy(
            customAnimations = current.customAnimations.filterNot { it.id == id },
            rules = current.rules.filterNot { it.animationId == id && it.targetPackage != null },
            selectedToyAnimationId = if (current.selectedToyAnimationId == id) null else current.selectedToyAnimationId,
        )
    }

    fun importAnimations(rawJson: String): Result<Int> {
        return GlyphCodec.decodeImport(rawJson).map { imported ->
            update { current ->
                val byId = current.customAnimations.associateBy { it.id }.toMutableMap()
                for (anim in imported) {
                    val safeId = if (PresetAnimations.all().any { it.id == anim.id }) {
                        "${anim.id}_imp_${System.currentTimeMillis()}"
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
        val ruleId = "rule_state_${trigger.name.lowercase()}"
        val nextRule = GlyphRule(
            id = ruleId,
            trigger = trigger,
            targetPackage = null,
            animationId = animationId,
            enabled = enabled,
            priority = trigger.defaultPriority,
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
        val ruleId = "rule_app_${trigger.name.lowercase()}_$packageName"
        val nextRule = GlyphRule(
            id = ruleId,
            trigger = trigger,
            targetPackage = packageName,
            targetAppLabel = appLabel,
            animationId = animationId,
            enabled = enabled,
            priority = trigger.defaultPriority,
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

    /** Converts any Android [Bitmap] into a 25x25 monochrome circular [GlyphFrame]. */
    fun bitmapToGlyphFrame(bitmap: Bitmap, durationMs: Int = 250): GlyphFrame {
        val scaled = Bitmap.createScaledBitmap(bitmap, MatrixGeometry.SIZE, MatrixGeometry.SIZE, true)
        val pixels = MutableList(MatrixGeometry.PIXEL_COUNT) { 0 }
        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                if (!MatrixGeometry.isInside(x, y)) continue
                val c = scaled.getPixel(x, y)
                val alpha = Color.alpha(c) / 255.0
                val lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) * alpha
                val v = lum.roundToInt().coerceIn(0, 255)
                pixels[MatrixGeometry.indexOf(x, y)] = if (v < 28) 0 else v
            }
        }
        return GlyphFrame(pixels, durationMs).normalized()
    }
}
