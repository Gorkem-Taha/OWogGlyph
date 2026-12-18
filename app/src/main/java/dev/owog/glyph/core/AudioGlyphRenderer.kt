package dev.owog.glyph.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Handcrafted crisp 11x11 (center region x=7..17, y=7..17) monochrome logos
 * for popular audio/video apps, plus a circular 360-degree reactive audio wave
 * renderer around the outer perimeter of the 25x25 Glyph Matrix.
 */
object AudioGlyphRenderer {

    const val ICON_SIZE = 11
    private const val ICON_OFFSET = (MatrixGeometry.SIZE - ICON_SIZE) / 2 // 7
    private const val CENTER = 12.0
    private const val WAVE_OUTER_R = 12.55
    private const val WAVE_MIN_INNER_R = 7.7
    private const val WAVE_MAX_LEN = WAVE_OUTER_R - WAVE_MIN_INNER_R // 4.85 inward from edge
    const val BAND_COUNT = 8
    private const val RAY_COUNT = 16

    enum class BuiltInLogo {
        YOUTUBE,
        YOUTUBE_MUSIC,
        SPOTIFY,
        INSTAGRAM,
        TIKTOK,
        WHATSAPP,
        TELEGRAM,
        DISCORD,
        TWITCH,
        NETFLIX,
        SOUNDCLOUD,
        BROWSER,
        VLC,
        GENERIC_MUSIC,
    }

    /** Matches known media/social/browser package names to handcrafted crisp mini logos. */
    fun resolveBuiltInLogo(packageName: String?): BuiltInLogo? {
        val pkg = packageName?.lowercase()?.trim() ?: return null
        return when {
            pkg.contains("youtube.music") || pkg.contains("ytmusic") -> BuiltInLogo.YOUTUBE_MUSIC
            pkg.contains("youtube") || pkg.contains("newpipe") || pkg.contains("libretube") || pkg.contains("grayjay") -> BuiltInLogo.YOUTUBE
            pkg.contains("spotify") -> BuiltInLogo.SPOTIFY
            pkg.contains("instagram") -> BuiltInLogo.INSTAGRAM
            pkg.contains("musically") || pkg.contains("ugc.trill") || pkg.contains("tiktok") -> BuiltInLogo.TIKTOK
            pkg.contains("whatsapp") -> BuiltInLogo.WHATSAPP
            pkg.contains("telegram") || pkg.contains("challegram") || pkg.contains("nekogram") -> BuiltInLogo.TELEGRAM
            pkg.contains("discord") -> BuiltInLogo.DISCORD
            pkg.contains("twitch") || pkg.contains("bttv") -> BuiltInLogo.TWITCH
            pkg.contains("netflix") -> BuiltInLogo.NETFLIX
            pkg.contains("soundcloud") -> BuiltInLogo.SOUNDCLOUD
            pkg.contains("vlc") -> BuiltInLogo.VLC
            pkg.contains("chrome") ||
                pkg.contains("firefox") ||
                pkg.contains("brave") ||
                pkg.contains("opera") ||
                pkg.contains("emmx") ||
                pkg.contains("sbrowser") ||
                pkg.contains("vivaldi") ||
                pkg.contains("kiwibrowser") -> BuiltInLogo.BROWSER
            else -> null
        }
    }

    /**
     * Generates smooth, musical synthetic 8-band levels when live Visualizer capture
     * is disabled by the user or unavailable (e.g., DRM or no microphone permission).
     */
    fun syntheticBands(tick: Int, volumeFraction: Float = 0.7f): FloatArray {
        val vol = volumeFraction.coerceIn(0.22f, 1.0f)
        val t = tick * 0.34
        return FloatArray(BAND_COUNT) { i ->
            val phase = i * 0.85
            val beat = 0.5 + 0.5 * sin(t * 1.15 - i * 0.42)
            val sub = 0.5 + 0.5 * cos(t * 1.9 + phase)
            val accent = 0.5 + 0.5 * sin(t * 0.55 + i * 1.3)
            val raw = (0.18 + 0.48 * beat + 0.22 * sub + 0.12 * accent) * vol
            raw.toFloat().coerceIn(0.06f, 1.0f)
        }
    }

    /**
     * Renders a 25x25 frame with:
     * - Center (r <= 6.5): handcrafted logo for known apps, or dynamic 11x11 extracted app icon, or music note.
     * - Outer ring (r = 7.9..12.5): 16 symmetric radial audio wave bars reacting to [bands] (8 bands, 0f..1f).
     */
    fun renderAudioWaveFrame(
        packageName: String?,
        bands: FloatArray,
        tick: Int,
        customIcon11x11: IntArray? = null,
        durationMs: Int = 70,
    ): GlyphFrame {
        val safeBands = FloatArray(BAND_COUNT) { i ->
            (if (i < bands.size) bands[i] else 0f).coerceIn(0f, 1f)
        }
        val avgEnergy = safeBands.average().toFloat().coerceIn(0f, 1f)

        return CanvasBuilder().apply {
            // 1) Outer circular radial audio wave (16 rays mirrored cleanly left/right)
            renderRadialWave(this, safeBands, tick, avgEnergy)

            // 2) Center logo (with clean dark moat around r=6.6..7.6 so icon stays crisp)
            val logo = resolveBuiltInLogo(packageName)
            val iconBrightness = (210 + (avgEnergy * 45f).roundToInt()).coerceIn(210, 255)
            when {
                logo != null -> drawBuiltInLogo(this, logo, iconBrightness)
                customIcon11x11 != null && customIcon11x11.size == ICON_SIZE * ICON_SIZE ->
                    drawCustomIcon11x11(this, customIcon11x11, iconBrightness)
                else -> drawBuiltInLogo(this, BuiltInLogo.GENERIC_MUSIC, iconBrightness)
            }
        }.buildFrame(durationMs)
    }

    /**
     * Renders 16 symmetric radial audio wave bars growing INWARD from the outermost
     * circular perimeter (r = 12.55) toward the center app logo (down to r = 7.7).
     */
    private fun renderRadialWave(
        canvas: CanvasBuilder,
        bands: FloatArray,
        tick: Int,
        avgEnergy: Float,
    ) {
        val sectorAngle = (2.0 * PI) / RAY_COUNT
        val slowRotation = (tick * 0.015) % (2.0 * PI)

        for (y in 0 until MatrixGeometry.SIZE) {
            for (x in 0 until MatrixGeometry.SIZE) {
                if (!MatrixGeometry.isInside(x, y)) continue
                val dx = x - CENTER
                val dy = y - CENTER
                val r = hypot(dx, dy)
                if (r < WAVE_MIN_INNER_R - 0.15) continue

                var angle = atan2(dy, dx) + PI - slowRotation
                while (angle < 0.0) angle += 2.0 * PI
                while (angle >= 2.0 * PI) angle -= 2.0 * PI

                val rayFloat = angle / sectorAngle
                val rayIdx = rayFloat.toInt() % RAY_COUNT
                val localPos = rayFloat - rayFloat.toInt() // 0..1 within ray sector
                val distFromRayCenter = abs(localPos - 0.5) * 2.0 // 0 at center, 1 at gap edge

                // Keep crisp separation between adjacent radial wave bars
                if (distFromRayCenter > 0.66) continue

                // Mirror 8 bands symmetrically across left & right halves of the circle
                val half = RAY_COUNT / 2
                val mirroredIdx = if (rayIdx < half) rayIdx else (RAY_COUNT - 1 - rayIdx)
                val bandEnergy = bands[mirroredIdx % BAND_COUNT]

                val barLen = (0.85 + bandEnergy * (WAVE_MAX_LEN - 0.85)).coerceAtMost(WAVE_MAX_LEN)
                val minR = (WAVE_OUTER_R - barLen).coerceAtLeast(WAVE_MIN_INNER_R)
                if (r >= minR) {
                    // 0.0 at outermost perimeter -> 1.0 at the inward-reaching tip
                    val inwardProgress = ((WAVE_OUTER_R - r) / barLen.coerceAtLeast(0.5)).coerceIn(0.0, 1.0)
                    val angularSoft = (1.0 - (distFromRayCenter / 0.74) * 0.35).coerceIn(0.45, 1.0)
                    val baseBright = 100.0 + inwardProgress * 120.0 + bandEnergy * 45.0 + avgEnergy * 15.0
                    val isInnerTip = (r - minR) < 0.95 && bandEnergy > 0.22f
                    val finalB = if (isInnerTip) {
                        (baseBright * 1.18 * angularSoft).roundToInt()
                    } else {
                        (baseBright * angularSoft).roundToInt()
                    }
                    canvas.blendMax(x, y, finalB.coerceIn(35, 255))
                }
            }
        }
    }

    private fun drawCustomIcon11x11(canvas: CanvasBuilder, pixels: IntArray, maxBright: Int) {
        val scale = maxBright / 255.0
        for (iy in 0 until ICON_SIZE) {
            for (ix in 0 until ICON_SIZE) {
                val raw = pixels[iy * ICON_SIZE + ix]
                if (raw > 0) {
                    canvas.set(ICON_OFFSET + ix, ICON_OFFSET + iy, (raw * scale).roundToInt().coerceIn(35, 255))
                }
            }
        }
    }

    private fun drawPattern11x11(canvas: CanvasBuilder, rows: List<String>, bright: Int, dim: Int = (bright * 0.55).roundToInt()) {
        for (iy in rows.indices) {
            val row = rows[iy]
            for (ix in row.indices) {
                val v = when (row[ix]) {
                    '#' -> bright
                    '+' -> dim
                    else -> 0
                }
                if (v > 0) canvas.set(ICON_OFFSET + ix, ICON_OFFSET + iy, v)
            }
        }
    }

    private fun drawBuiltInLogo(canvas: CanvasBuilder, logo: BuiltInLogo, bright: Int) {
        val dim = (bright * 0.52).roundToInt()
        when (logo) {
            BuiltInLogo.YOUTUBE -> drawPattern11x11(
                canvas,
                listOf(
                    "...........",
                    "...........",
                    ".+++++++++.",
                    "+...##....+",
                    "+...###...+",
                    "+...####..+",
                    "+...###...+",
                    "+...##....+",
                    ".+++++++++.",
                    "...........",
                    "...........",
                ),
                bright,
                dim,
            )

            BuiltInLogo.YOUTUBE_MUSIC -> drawPattern11x11(
                canvas,
                listOf(
                    "...+++++...",
                    ".++.....++.",
                    "+.........+",
                    "+...##....+",
                    "+...###...+",
                    "+...####..+",
                    "+...###...+",
                    "+...##....+",
                    "+.........+",
                    ".++.....++.",
                    "...+++++...",
                ),
                bright,
                dim,
            )

            BuiltInLogo.SPOTIFY -> drawPattern11x11(
                canvas,
                listOf(
                    "...+++++...",
                    ".++.....++.",
                    "+..#####..+",
                    "+.#.....#.+",
                    "+.........+",
                    "+..#####..+",
                    "+.........+",
                    "+...###...+",
                    "+.........+",
                    ".++.....++.",
                    "...+++++...",
                ),
                bright,
                dim,
            )

            BuiltInLogo.INSTAGRAM -> drawPattern11x11(
                canvas,
                listOf(
                    "...........",
                    ".+++++++++.",
                    "+.......#+.",
                    "+...###...+",
                    "+..#...#..+",
                    "+..#...#..+",
                    "+..#...#..+",
                    "+...###...+",
                    "+.........+",
                    ".+++++++++.",
                    "...........",
                ),
                bright,
                dim,
            )

            BuiltInLogo.TIKTOK -> drawPattern11x11(
                canvas,
                listOf(
                    ".....##....",
                    ".....###...",
                    ".....#.##..",
                    ".....#..##.",
                    ".....#.....",
                    "..###.#....",
                    ".##..##....",
                    ".#....#....",
                    ".##..##....",
                    "..####.....",
                    "...........",
                ),
                bright,
                dim,
            )

            BuiltInLogo.WHATSAPP -> drawPattern11x11(
                canvas,
                listOf(
                    "...+++++...",
                    ".++.....++.",
                    "+..##.....+",
                    "+..#......+",
                    "+...#.....+",
                    "+....#....+",
                    "+.....##..+",
                    "+......#..+",
                    "+.........+",
                    ".++.....++.",
                    ".+..++++...",
                ),
                bright,
                dim,
            )

            BuiltInLogo.TELEGRAM -> drawPattern11x11(
                canvas,
                listOf(
                    "...........",
                    "........##.",
                    "......####.",
                    "....###.##.",
                    "..###..##..",
                    ".##...###..",
                    "...##.##...",
                    "....###....",
                    ".....##....",
                    "...........",
                    "...........",
                ),
                bright,
                dim,
            )

            BuiltInLogo.DISCORD -> drawPattern11x11(
                canvas,
                listOf(
                    "...........",
                    "..++...++..",
                    ".+++++++++.",
                    "+#########.",
                    "+##.###.##+",
                    "+##.###.##+",
                    "+#########+",
                    ".++#####++.",
                    "..+.....+..",
                    "...........",
                    "...........",
                ).mapIndexed { idx, s -> if (idx == 3) "+#########+" else s },
                bright,
                dim,
            )

            BuiltInLogo.TWITCH -> drawPattern11x11(
                canvas,
                listOf(
                    ".+++++++++.",
                    "+.........+",
                    "+..#...#..+",
                    "+..#...#..+",
                    "+..#...#..+",
                    "+.........+",
                    "+.........+",
                    ".++++.++++.",
                    "...++......",
                    "...+.......",
                    "...........",
                ),
                bright,
                dim,
            )

            BuiltInLogo.NETFLIX -> drawPattern11x11(
                canvas,
                listOf(
                    "...........",
                    "..##...##..",
                    "..###..##..",
                    "..###..##..",
                    "..####.##..",
                    "..##.####..",
                    "..##..###..",
                    "..##..###..",
                    "..##...##..",
                    "...........",
                    "...........",
                ),
                bright,
                dim,
            )

            BuiltInLogo.SOUNDCLOUD -> drawPattern11x11(
                canvas,
                listOf(
                    "...........",
                    "...........",
                    ".....###...",
                    "....#####..",
                    "..#######..",
                    ".#########.",
                    ".#########.",
                    ".+++++++++.",
                    "...........",
                    "...........",
                    "...........",
                ),
                bright,
                dim,
            )

            BuiltInLogo.VLC -> drawPattern11x11(
                canvas,
                listOf(
                    ".....#.....",
                    "....###....",
                    "....+++....",
                    "...#####...",
                    "...+++++...",
                    "..#######..",
                    "..+++++++..",
                    ".#########.",
                    ".+++++++++.",
                    "...........",
                    "...........",
                ),
                bright,
                dim,
            )

            BuiltInLogo.BROWSER -> drawPattern11x11(
                canvas,
                listOf(
                    "...+++++...",
                    ".++..#..++.",
                    "+...###...+",
                    "+..#####..+",
                    "+.#..#..#.+",
                    "+.#######.+",
                    "+.#..#..#.+",
                    "+..#####..+",
                    "+...###...+",
                    ".++..#..++.",
                    "...+++++...",
                ),
                bright,
                dim,
            )

            BuiltInLogo.GENERIC_MUSIC -> drawPattern11x11(
                canvas,
                listOf(
                    "...........",
                    "....######.",
                    "....######.",
                    "....#....#.",
                    "....#....#.",
                    "....#....#.",
                    "..###..###.",
                    ".####.####.",
                    ".####.####.",
                    "..##...##..",
                    "...........",
                ),
                bright,
                dim,
            )
        }
    }
}
