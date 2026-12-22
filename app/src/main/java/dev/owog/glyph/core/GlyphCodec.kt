package dev.owog.glyph.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Versioned JSON import/export format (.owogglyph.json) so users can share
 * individual pixel animations or full packs cleanly across devices.
 */
@Serializable
data class GlyphShareBundle(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val app: String = "OWogGlyph",
    val exportedAtEpochMs: Long = 0L,
    val animations: List<GlyphAnimation>,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

/**
 * Full configuration backup bundle exporting all custom animations, state/app rules
 * (with custom priorities), and user power/audio preferences in one JSON file.
 */
@Serializable
data class GlyphFullBackup(
    val backupVersion: Int = CURRENT_BACKUP_VERSION,
    val app: String = "OWogGlyphBackup",
    val exportedAtEpochMs: Long = 0L,
    val masterBrightnessPercent: Int = 80,
    val autoStartOnBoot: Boolean = true,
    val pocketModeEnabled: Boolean = true,
    val flipToGlyphOnly: Boolean = false,
    val nightSchedule: NightScheduleConfig = NightScheduleConfig(),
    val notificationDurationSec: Int = 5,
    val audioWaveMode: AudioWaveMode = AudioWaveMode.AUTO_SYNC,
    val audioWaveOnScreenOff: Boolean = true,
    val customAnimations: List<GlyphAnimation> = emptyList(),
    val rules: List<GlyphRule> = emptyList(),
) {
    companion object {
        const val CURRENT_BACKUP_VERSION = 1
    }
}

object GlyphCodec {
    const val MAX_IMPORT_CHARS = 5 * 1024 * 1024
    const val MAX_IMPORT_ANIMATIONS = 100
    const val MAX_ANIMATION_FRAMES = 120
    const val MAX_IMPORT_RULES = 200

    val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeAnimation(animation: GlyphAnimation, timestampMs: Long = System.currentTimeMillis()): String {
        val bundle = GlyphShareBundle(
            schemaVersion = GlyphShareBundle.CURRENT_SCHEMA_VERSION,
            exportedAtEpochMs = timestampMs,
            animations = listOf(animation.copy(builtIn = false).normalized()),
        )
        return json.encodeToString(bundle)
    }

    fun encodeBundle(animations: List<GlyphAnimation>, timestampMs: Long = System.currentTimeMillis()): String {
        val bundle = GlyphShareBundle(
            schemaVersion = GlyphShareBundle.CURRENT_SCHEMA_VERSION,
            exportedAtEpochMs = timestampMs,
            animations = animations.map { it.copy(builtIn = false).normalized() },
        )
        return json.encodeToString(bundle)
    }

    /**
     * Decodes either a [GlyphShareBundle] or a standalone [GlyphAnimation] JSON payload,
     * sanitizing all frames to valid 25x25 bounds and brightness values.
     */
    fun decodeImport(rawJson: String): Result<List<GlyphAnimation>> = runCatching {
        require(rawJson.length <= MAX_IMPORT_CHARS) { "JSON file exceeds 5 MB limit" }
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Empty JSON input" }

        val parsed = runCatching {
            val bundle = json.decodeFromString<GlyphShareBundle>(trimmed)
            require(bundle.schemaVersion in 1..GlyphShareBundle.CURRENT_SCHEMA_VERSION) {
                "Unsupported schemaVersion: ${bundle.schemaVersion}"
            }
            require(bundle.animations.isNotEmpty()) { "No animations in bundle" }
            bundle.animations
        }.getOrElse {
            listOf(json.decodeFromString<GlyphAnimation>(trimmed))
        }

        parsed.take(MAX_IMPORT_ANIMATIONS).map { anim ->
            sanitizeImportedAnimation(anim, fallbackPrefix = "imported")
        }
    }

    fun encodeFullBackup(backup: GlyphFullBackup): String {
        val sanitized = backup.copy(
            backupVersion = GlyphFullBackup.CURRENT_BACKUP_VERSION,
            app = "OWogGlyphBackup",
            masterBrightnessPercent = backup.masterBrightnessPercent.coerceIn(10, 100),
            notificationDurationSec = backup.notificationDurationSec.coerceIn(3, 15),
            customAnimations = backup.customAnimations.map { it.copy(builtIn = false).normalized() },
        )
        return json.encodeToString(sanitized)
    }

    fun decodeFullBackup(rawJson: String): Result<GlyphFullBackup> = runCatching {
        require(rawJson.length <= MAX_IMPORT_CHARS) { "Backup file exceeds 5 MB limit" }
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Empty backup JSON" }
        val backup = json.decodeFromString<GlyphFullBackup>(trimmed)
        require(backup.app == "OWogGlyphBackup") { "Not an OWogGlyph full backup file" }
        require(backup.backupVersion in 1..GlyphFullBackup.CURRENT_BACKUP_VERSION) {
            "Unsupported backupVersion: ${backup.backupVersion}"
        }
        backup.copy(
            masterBrightnessPercent = backup.masterBrightnessPercent.coerceIn(10, 100),
            notificationDurationSec = backup.notificationDurationSec.coerceIn(3, 15),
            customAnimations = backup.customAnimations.take(MAX_IMPORT_ANIMATIONS).map { anim ->
                sanitizeImportedAnimation(anim, fallbackPrefix = "restored")
            },
            rules = backup.rules.take(MAX_IMPORT_RULES).map { rule ->
                rule.copy(
                    id = rule.id.trim().take(80).ifEmpty { "rule_${System.nanoTime()}" },
                    targetPackage = rule.targetPackage?.trim()?.take(150)?.ifEmpty { null },
                    targetAppLabel = rule.targetAppLabel?.trim()?.take(80)?.ifEmpty { null },
                    animationId = rule.animationId.trim().take(80),
                    priority = rule.priority.coerceIn(1, 200),
                )
            },
        )
    }

    private fun sanitizeImportedAnimation(anim: GlyphAnimation, fallbackPrefix: String): GlyphAnimation {
        return anim.copy(
            id = anim.id.trim().take(80).ifEmpty { "${fallbackPrefix}_${System.nanoTime()}" },
            name = anim.name.trim().take(80).ifEmpty { "Untitled" },
            description = anim.description.trim().take(240),
            author = anim.author.trim().take(60),
            category = anim.category.trim().take(40).ifEmpty { "Custom" },
            frames = anim.frames.take(MAX_ANIMATION_FRAMES),
            builtIn = false,
        ).normalized()
    }
}
