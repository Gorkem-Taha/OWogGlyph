package dev.owog.glyph.core

import kotlin.math.cos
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
    const val BAND_COUNT = 8

    private val SIDE_BAR_COLUMNS = listOf(
        // Left 3 tall vertical equalizer bars (x, bandIdx)
        Pair(1, 0),
        Pair(3, 1),
        Pair(5, 2),
        // Right 3 tall vertical equalizer bars (x, bandIdx)
        Pair(19, 3),
        Pair(21, 4),
        Pair(23, 5),
    )

    private val BOTTOM_BAR_COLUMNS = listOf(
        Pair(8, 2),
        Pair(10, 4),
        Pair(12, 0),
        Pair(14, 5),
        Pair(16, 3),
    )

    private val TOP_BAR_COLUMNS = listOf(
        Pair(8, 6),
        Pair(10, 3),
        Pair(12, 1),
        Pair(14, 4),
        Pair(16, 7),
    )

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
     * Generates lively, dynamic 8-band equalizer levels (full low-to-high range) when live
     * Visualizer capture is disabled by the user or unavailable (DRM / no mic permission).
     */
    fun syntheticBands(tick: Int, volumeFraction: Float = 0.7f): FloatArray {
        val vol = volumeFraction.coerceIn(0.28f, 1.0f)
        val t = tick * 0.42
        return FloatArray(BAND_COUNT) { i ->
            val primary = 0.5 + 0.5 * sin(t * (1.05 + (i % 3) * 0.35) + i * 1.15)
            val bounce = 0.5 + 0.5 * cos(t * 1.85 - i * 0.9)
            val shaped = (primary * 0.65 + bounce * 0.35)
            // Square slightly so bars visibly drop low and punch high
            val punch = shaped * shaped * 0.85 + shaped * 0.15
            (0.08 + punch * 0.92 * vol).toFloat().coerceIn(0.05f, 1.0f)
        }
    }

    /**
     * Renders a 25x25 frame with:
     * - Center (x=7..17, y=7..17): handcrafted logo for known apps, dynamic 11x11 app icon, or music note.
     * - Left & Right (x=1,3,5 & x=19,21,23): 6 crisp tall vertical equalizer bars rising & falling.
     * - Top & Bottom (x=8,10,12,14,16): 5+5 crisp vertical bars pulsing inward from top & bottom edges.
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
            // 1) Crisp vertical rising/falling equalizer bars around the center logo
            renderVerticalEqualizerBars(this, safeBands)

            // 2) Center logo (kept cleanly separated by 1px dark moat at x=6,18 and y=6,18)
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
     * Draws clean, non-rotating vertical equalizer bars that rise and fall smoothly:
     * - Left & right side bars rise upward from the bottom edge of the circular matrix.
     * - Bottom bars rise upward from the bottom rim toward the logo.
     * - Top bars drop downward from the top rim toward the logo.
     */
    private fun renderVerticalEqualizerBars(
        canvas: CanvasBuilder,
        bands: FloatArray,
    ) {
        // Left & right full-height vertical bars rising from bottom to top
        for ((x, bandIdx) in SIDE_BAR_COLUMNS) {
            val topY = firstInsideY(x) ?: continue
            val bottomY = lastInsideY(x) ?: continue
            val maxHeight = (bottomY - topY + 1).coerceAtLeast(1)
            val energy = bands[bandIdx % BAND_COUNT]
            val barHeight = (1 + (energy * (maxHeight - 1)).roundToInt()).coerceIn(1, maxHeight)

            for (step in 0 until barHeight) {
                val y = bottomY - step
                val isTip = step == barHeight - 1
                val progress = if (barHeight > 1) step.toDouble() / (barHeight - 1) else 1.0
                val brightness = when {
                    isTip && energy > 0.18f -> 255
                    isTip -> 170
                    else -> (95 + progress * 120 + energy * 25).roundToInt().coerceIn(80, 235)
                }
                canvas.set(x, y, brightness)
            }
        }

        // Bottom vertical bars rising upward from bottom rim (stopping at y = 19 to leave moat below logo)
        for ((x, bandIdx) in BOTTOM_BAR_COLUMNS) {
            val bottomY = lastInsideY(x) ?: continue
            val minY = 19
            val maxHeight = (bottomY - minY + 1).coerceAtLeast(1)
            val energy = bands[bandIdx % BAND_COUNT]
            val barHeight = (1 + (energy * (maxHeight - 1)).roundToInt()).coerceIn(1, maxHeight)

            for (step in 0 until barHeight) {
                val y = bottomY - step
                val isTip = step == barHeight - 1
                val progress = if (barHeight > 1) step.toDouble() / (barHeight - 1) else 1.0
                val brightness = when {
                    isTip && energy > 0.22f -> 255
                    isTip -> 155
                    else -> (90 + progress * 115 + energy * 25).roundToInt().coerceIn(75, 225)
                }
                canvas.set(x, y, brightness)
            }
        }

        // Top vertical bars dropping downward from top rim (stopping at y = 5 to leave moat above logo)
        for ((x, bandIdx) in TOP_BAR_COLUMNS) {
            val topY = firstInsideY(x) ?: continue
            val maxY = 5
            val maxHeight = (maxY - topY + 1).coerceAtLeast(1)
            val energy = bands[bandIdx % BAND_COUNT]
            val barHeight = (1 + (energy * (maxHeight - 1)).roundToInt()).coerceIn(1, maxHeight)

            for (step in 0 until barHeight) {
                val y = topY + step
                val isTip = step == barHeight - 1
                val progress = if (barHeight > 1) step.toDouble() / (barHeight - 1) else 1.0
                val brightness = when {
                    isTip && energy > 0.22f -> 255
                    isTip -> 155
                    else -> (90 + progress * 115 + energy * 25).roundToInt().coerceIn(75, 225)
                }
                canvas.set(x, y, brightness)
            }
        }
    }

    private fun firstInsideY(x: Int): Int? {
        for (y in 0 until MatrixGeometry.SIZE) {
            if (MatrixGeometry.isInside(x, y)) return y
        }
        return null
    }

    private fun lastInsideY(x: Int): Int? {
        for (y in MatrixGeometry.SIZE - 1 downTo 0) {
            if (MatrixGeometry.isInside(x, y)) return y
        }
        return null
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
