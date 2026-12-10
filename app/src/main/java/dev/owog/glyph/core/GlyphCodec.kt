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

object GlyphCodec {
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

        parsed.map { anim ->
            anim.copy(
                id = anim.id.trim().ifEmpty { "imported_${System.nanoTime()}" },
                builtIn = false,
            ).normalized()
        }
    }
}
