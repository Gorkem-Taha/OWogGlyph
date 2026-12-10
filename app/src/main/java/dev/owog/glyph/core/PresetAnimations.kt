package dev.owog.glyph.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 12 handcrafted monochrome (0..255) pixel art animations tailored for the
 * 25x25 circular Nothing Phone (3) Glyph Matrix and different device states.
 */
object PresetAnimations {

    const val ID_SLEEPING_EYES = "preset_sleeping_eyes"
    const val ID_OWOG_PULSE = "preset_owog_pulse"
    const val ID_PLASMA_BATTERY = "preset_plasma_battery"
    const val ID_EQUALIZER = "preset_equalizer"
    const val ID_STARFIELD = "preset_starfield"
    const val ID_HEARTBEAT = "preset_heartbeat"
    const val ID_RADAR = "preset_radar"
    const val ID_MATRIX_RAIN = "preset_matrix_rain"
    const val ID_CYBER_CAT = "preset_cyber_cat"
    const val ID_GAME_INVADER = "preset_game_invader"
    const val ID_CAMERA_SHUTTER = "preset_camera_shutter"
    const val ID_MINI_TEXT = "preset_mini_text"

    fun all(): List<GlyphAnimation> = listOf(
        sleepingEyes(),
        owogPulse(),
        plasmaBattery(),
        equalizerWave(),
        starfieldNight(),
        heartBeat(),
        radarSweep(),
        matrixRain(),
        cyberCat(),
        gameInvader(),
        cameraShutter(),
        miniGreetingText(),
    )

    fun defaultRules(): List<GlyphRule> = listOf(
        GlyphRule(
            id = "rule_state_charging",
            trigger = GlyphTrigger.CHARGING,
            animationId = ID_PLASMA_BATTERY,
            enabled = true,
        ),
        GlyphRule(
            id = "rule_state_music",
            trigger = GlyphTrigger.MUSIC_PLAYING,
            animationId = ID_EQUALIZER,
            enabled = true,
        ),
        GlyphRule(
            id = "rule_state_dnd",
            trigger = GlyphTrigger.DND_NIGHT,
            animationId = ID_STARFIELD,
            enabled = true,
        ),
        GlyphRule(
            id = "rule_state_screen_off",
            trigger = GlyphTrigger.SCREEN_OFF_AOD,
            animationId = ID_SLEEPING_EYES,
            enabled = true,
        ),
        GlyphRule(
            id = "rule_state_screen_on",
            trigger = GlyphTrigger.SCREEN_ON,
            animationId = ID_OWOG_PULSE,
            enabled = true,
        ),
    )

    private fun sleepingEyes(): GlyphAnimation {
        val frames = listOf(0, 1, 2, 3, 2, 1).mapIndexed { idx, step ->
            CanvasBuilder().apply {
                val glow = 90 + step * 25
                // Soft closed-eye arcs (u-shaped)
                for (dx in 0..4) {
                    val dip = if (dx in 1..3) 1 else 0
                    set(6 + dx, 13 + dip, glow)
                    set(14 + dx, 13 + dip, glow)
                }
                // Subtle eyelashes
                set(8, 15, glow / 2)
                set(16, 15, glow / 2)
                // Floating tiny 'Z' drifting upward
                val zY = 8 - step
                val zBright = if (idx == 0) 60 else 150
                PixelFont.drawText(this, "Z", 17, zY, PixelFontSize.MICRO_3X5, zBright)
                if (step >= 2) {
                    set(14, 9, 70)
                    set(15, 9, 70)
                    set(14, 10, 70)
                    set(15, 11, 70)
                }
            }.buildFrame(420)
        }
        return GlyphAnimation(
            id = ID_SLEEPING_EYES,
            name = "Uyuyan Gözler",
            description = "Ekran kapalıyken/AOD için sakin, az pil yiyen uyku animasyonu",
            category = "Ekran Kapalı",
            frames = frames,
            builtIn = true,
        )
    }

    private fun owogPulse(): GlyphAnimation {
        val radii = listOf(4.5, 6.5, 8.5, 10.5, 12.0, 9.5, 7.0)
        val frames = radii.mapIndexed { idx, r ->
            CanvasBuilder().apply {
                val ringB = (200 - idx * 18).coerceAtLeast(65)
                circleRing(12.0, 12.0, r, thickness = 0.85, brightness = ringB)
                // Crisp 3x5 "OWOG" centered inside
                PixelFont.drawText(this, "OWOG", 5, 10, PixelFontSize.MICRO_3X5, 255)
            }.buildFrame(150)
        }
        return GlyphAnimation(
            id = ID_OWOG_PULSE,
            name = "OWog Pulse",
            description = "Ekran açıkken merkezden yayılan halka dalgası ve mini OWOG amblemi",
            category = "Ekran Açık",
            frames = frames,
            builtIn = true,
        )
    }

    private fun plasmaBattery(): GlyphAnimation {
        val frames = (0..6).map { level ->
            CanvasBuilder().apply {
                // Battery cap
                rect(10, 4, 5, 2, 160)
                // Battery outline
                for (x in 7..17) {
                    set(x, 6, 175)
                    set(x, 20, 175)
                }
                for (y in 6..20) {
                    set(7, y, 175)
                    set(17, y, 175)
                }
                // Rising fill bars inside (y = 18 down to 8)
                val fillRows = (level * 11) / 6
                for (r in 0 until fillRows) {
                    val y = 18 - r
                    val b = if (r == fillRows - 1) 255 else 155
                    for (x in 9..15) set(x, y, b)
                }
                // Bright lightning bolt in center
                val bolt = if (level % 2 == 0) 255 else 210
                set(13, 9, bolt); set(12, 10, bolt); set(11, 11, bolt)
                set(11, 12, bolt); set(12, 12, bolt); set(13, 12, bolt)
                set(13, 13, bolt); set(12, 14, bolt); set(11, 15, bolt)
            }.buildFrame(220)
        }
        return GlyphAnimation(
            id = ID_PLASMA_BATTERY,
            name = "Plazma Pil",
            description = "Şarj olurken dolan piksel batarya ve parlayan şimşek",
            category = "Şarj",
            frames = frames,
            builtIn = true,
        )
    }

    private fun equalizerWave(): GlyphAnimation {
        val patterns = listOf(
            listOf(4, 9, 13, 7, 12, 8, 5),
            listOf(7, 12, 8, 14, 9, 5, 8),
            listOf(10, 6, 11, 10, 6, 13, 6),
            listOf(6, 13, 14, 6, 11, 9, 10),
            listOf(9, 8, 6, 12, 14, 7, 4),
            listOf(5, 11, 9, 8, 7, 11, 9),
        )
        val frames = patterns.map { heights ->
            CanvasBuilder().apply {
                circleRing(12.0, 12.0, 12.1, 0.5, 45)
                heights.forEachIndexed { idx, h ->
                    val baseX = 5 + idx * 2 + (idx / 3)
                    val bottomY = 19
                    for (dy in 0 until h) {
                        val y = bottomY - dy
                        val bright = if (dy >= h - 2) 255 else (110 + dy * 10).coerceAtMost(215)
                        set(baseX, y, bright)
                        if (baseX + 1 < 21) set(baseX + 1, y, (bright * 0.75).roundToInt())
                    }
                }
            }.buildFrame(110)
        }
        return GlyphAnimation(
            id = ID_EQUALIZER,
            name = "Ekolayzer Dalgası",
            description = "Müzik çalarken ritmik 7 bantlı piksel ekolayzer",
            category = "Müzik",
            frames = frames,
            builtIn = true,
        )
    }

    private fun starfieldNight(): GlyphAnimation {
        val stars = listOf(
            Pair(16, 6), Pair(19, 11), Pair(15, 17), Pair(7, 18), Pair(12, 5), Pair(18, 15),
        )
        val frames = (0..5).map { phase ->
            CanvasBuilder().apply {
                // Crescent moon on left
                filledCircle(9.0, 10.5, 4.2, 200)
                // Carve inner circle for crescent
                for (y in 5..16) {
                    for (x in 5..15) {
                        if (kotlin.math.hypot(x - 11.2, y - 9.8) <= 3.6) {
                            set(x, y, 0)
                        }
                    }
                }
                // Twinkling stars
                stars.forEachIndexed { idx, (sx, sy) ->
                    val cycle = (phase + idx) % 6
                    val b = when (cycle) {
                        0 -> 240
                        1, 5 -> 130
                        2, 4 -> 55
                        else -> 20
                    }
                    set(sx, sy, b)
                    if (cycle == 0) {
                        blendMax(sx - 1, sy, 85)
                        blendMax(sx + 1, sy, 85)
                        blendMax(sx, sy - 1, 85)
                        blendMax(sx, sy + 1, 85)
                    }
                }
            }.buildFrame(340)
        }
        return GlyphAnimation(
            id = ID_STARFIELD,
            name = "Gece Yıldızları",
            description = "Gece ve Rahatsız Etme modu için hilal ay ve parıldayan yıldızlar",
            category = "Gece",
            frames = frames,
            builtIn = true,
        )
    }

    private fun heartBeat(): GlyphAnimation {
        val heartPattern = listOf(
            "..###...###..",
            ".#####.#####.",
            "#############",
            "#############",
            "#############",
            ".###########.",
            "..#########..",
            "...#######...",
            "....#####....",
            ".....###.....",
            "......#......",
        )
        val scales = listOf(
            Pair(1.0, 255),
            Pair(0.82, 130),
            Pair(1.08, 255),
            Pair(0.85, 110),
            Pair(0.85, 95),
        )
        val frames = scales.mapIndexed { idx, (scale, bright) ->
            CanvasBuilder().apply {
                if (idx == 0 || idx == 2) {
                    circleRing(12.0, 12.0, 11.4, 0.65, 70)
                }
                val h = heartPattern.size
                val w = heartPattern[0].length
                for (y in 0 until MatrixGeometry.SIZE) {
                    for (x in 0 until MatrixGeometry.SIZE) {
                        val sx = ((x - 12.0) / scale + w / 2.0).toInt()
                        val sy = ((y - 12.5) / scale + h / 2.0).toInt()
                        if (sy in 0 until h && sx in 0 until w && heartPattern[sy][sx] == '#') {
                            set(x, y, bright)
                        }
                    }
                }
            }.buildFrame(if (idx == 4) 360 else 130)
        }
        return GlyphAnimation(
            id = ID_HEARTBEAT,
            name = "Kalp Atışı",
            description = "Sosyal medya ve özel bildirimler için yumuşak atan piksel kalp",
            category = "Bildirim",
            frames = frames,
            builtIn = true,
        )
    }

    private fun radarSweep(): GlyphAnimation {
        val steps = 12
        val blips = listOf(Pair(16, 8), Pair(8, 15), Pair(15, 16))
        val frames = (0 until steps).map { step ->
            CanvasBuilder().apply {
                circleRing(12.0, 12.0, 11.8, 0.55, 55)
                circleRing(12.0, 12.0, 6.2, 0.45, 35)
                set(12, 12, 220)

                // Trailing sweep beams
                for (trail in 0..2) {
                    val angle = ((step - trail + steps) % steps) * (2.0 * PI / steps)
                    val endX = (12.0 + cos(angle) * 11.2).roundToInt()
                    val endY = (12.0 + sin(angle) * 11.2).roundToInt()
                    val b = when (trail) {
                        0 -> 255
                        1 -> 125
                        else -> 55
                    }
                    line(12, 12, endX, endY, b)
                }
                // Highlight blips periodically
                blips.forEachIndexed { idx, (bx, by) ->
                    val b = if ((step + idx * 4) % steps < 3) 255 else 75
                    blendMax(bx, by, b)
                }
            }.buildFrame(100)
        }
        return GlyphAnimation(
            id = ID_RADAR,
            name = "Radar Taraması",
            description = "Bildirim ve uyarılar için dönen radar ekranı",
            category = "Bildirim",
            frames = frames,
            builtIn = true,
        )
    }

    private fun matrixRain(): GlyphAnimation {
        val columns = listOf(4, 7, 10, 12, 15, 18, 20)
        val offsets = listOf(0, 5, 11, 3, 8, 14, 2)
        val frames = (0 until 10).map { step ->
            CanvasBuilder().apply {
                columns.forEachIndexed { idx, x ->
                    val headY = (offsets[idx] + step * 2) % 24
                    set(x, headY, 255)
                    set(x, (headY - 1 + 25) % 25, 180)
                    set(x, (headY - 2 + 25) % 25, 110)
                    set(x, (headY - 3 + 25) % 25, 55)
                    set(x, (headY - 4 + 25) % 25, 25)
                }
            }.buildFrame(105)
        }
        return GlyphAnimation(
            id = ID_MATRIX_RAIN,
            name = "Dijital Yağmur",
            description = "Terminal/kod uygulamaları için akan Matrix yağmuru",
            category = "Uygulama",
            frames = frames,
            builtIn = true,
        )
    }

    private fun cyberCat(): GlyphAnimation {
        val frames = (0..5).map { step ->
            CanvasBuilder().apply {
                val blink = step == 4
                val earShift = if (step == 2) -1 else 0
                // Cat ears
                line(6, 9, 7 + earShift, 5, 220)
                line(7 + earShift, 5, 10, 8, 220)
                line(18, 9, 17 - earShift, 5, 220)
                line(17 - earShift, 5, 14, 8, 220)
                // Head contour
                line(10, 8, 14, 8, 180)
                line(6, 9, 6, 16, 170)
                line(18, 9, 18, 16, 170)
                line(6, 16, 10, 19, 170)
                line(10, 19, 14, 19, 170)
                line(14, 19, 18, 16, 170)
                // Eyes
                if (blink) {
                    rect(8, 12, 3, 1, 255)
                    rect(14, 12, 3, 1, 255)
                } else {
                    rect(8, 11, 3, 3, 255)
                    rect(14, 11, 3, 3, 255)
                    set(9, 12, 90)
                    set(15, 12, 90)
                }
                // Cute nose & whiskers
                set(12, 15, 220)
                set(11, 16, 160); set(13, 16, 160)
                line(3, 14, 5, 14, 110); line(3, 16, 5, 15, 90)
                line(19, 14, 21, 14, 110); line(19, 15, 21, 16, 90)
            }.buildFrame(if (step == 4) 140 else 300)
        }
        return GlyphAnimation(
            id = ID_CYBER_CAT,
            name = "Siber Kedi",
            description = "Kulakları oynayan ve göz kırpan sevimli piksel kedi",
            category = "Eğlenceli",
            frames = frames,
            builtIn = true,
        )
    }

    private fun gameInvader(): GlyphAnimation {
        val poseA = listOf(
            "..#.....#..",
            "...#...#...",
            "..#######..",
            ".##.###.##.",
            "###########",
            "#.#######.#",
            "#.#.....#.#",
            "...##.##...",
        )
        val poseB = listOf(
            "..#.....#..",
            "#..#...#..#",
            "#.#######.#",
            "###.###.###",
            "###########",
            ".#########.",
            "..#.....#..",
            ".#.......#.",
        )
        val frames = listOf(poseA, poseB).mapIndexed { idx, pose ->
            CanvasBuilder().apply {
                val startX = 7
                val startY = 8
                for (y in pose.indices) {
                    for (x in pose[y].indices) {
                        if (pose[y][x] == '#') set(startX + x, startY + y, 255)
                    }
                }
                // Laser shot pixel
                set(12, if (idx == 0) 18 else 21, 190)
                set(12, if (idx == 0) 19 else 22, 100)
            }.buildFrame(280)
        }
        return GlyphAnimation(
            id = ID_GAME_INVADER,
            name = "Piksel Uzaylı",
            description = "Oyun uygulamaları açıkken canlanan retro piksel uzaylı",
            category = "Oyun",
            frames = frames,
            builtIn = true,
        )
    }

    private fun cameraShutter(): GlyphAnimation {
        val apertures = listOf(9.5, 7.0, 4.5, 2.0, 5.5, 9.5)
        val frames = apertures.mapIndexed { idx, innerR ->
            CanvasBuilder().apply {
                circleRing(12.0, 12.0, 11.5, 0.75, 190)
                circleRing(12.0, 12.0, innerR, 0.9, 255)
                if (idx == 3) {
                    filledCircle(12.0, 12.0, 2.0, 255)
                }
            }.buildFrame(if (idx == 3) 140 else 160)
        }
        return GlyphAnimation(
            id = ID_CAMERA_SHUTTER,
            name = "Kamera Diyaframı",
            description = "Kamera açıkken açılıp kapanan dairesel diyafram animasyonu",
            category = "Uygulama",
            frames = frames,
            builtIn = true,
        )
    }

    private fun miniGreetingText(): GlyphAnimation {
        return PixelFont.buildTextAnimation(
            id = ID_MINI_TEXT,
            name = "Mini Yazı (3x5)",
            text = "OWOG GLYPH",
            size = PixelFontSize.MICRO_3X5,
            brightness = 235,
            frameDurationMs = 95,
            withSubtleBorder = true,
        ).copy(builtIn = true, category = "Yazı")
    }
}
