package dev.owog.glyph.core

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Built-in monochrome (0..255) pixel animations for the 25x25 circular Nothing Phone (3)
 * Glyph Matrix across device states and common apps.
 */
object PresetAnimations {

    // Core states
    const val ID_SLEEPING_EYES = "preset_sleeping_eyes"
    const val ID_AWAKE_EYES = "preset_awake_eyes"
    const val ID_PHONE_CALL = "preset_phone_call"
    const val ID_TYPING = "preset_typing"
    const val ID_DOWNLOADING = "preset_downloading"
    const val ID_PLASMA_BATTERY = "preset_plasma_battery"
    const val ID_EQUALIZER = "preset_equalizer"
    const val ID_STARFIELD = "preset_starfield"
    const val ID_OWOG_PULSE = "preset_owog_pulse"
    const val ID_LIVE_CLOCK = "preset_live_clock"
    const val ID_POMODORO = "preset_pomodoro"
    const val ID_NAVIGATION = "preset_navigation"

    // Dedicated app themes
    const val ID_INSTAGRAM = "preset_instagram"
    const val ID_WHATSAPP = "preset_whatsapp"
    const val ID_TELEGRAM = "preset_telegram"
    const val ID_MONEY = "preset_money"
    const val ID_YOUTUBE = "preset_youtube"
    const val ID_SPOTIFY = "preset_spotify"
    const val ID_MAIL = "preset_mail"

    // Extra fun & utility presets
    const val ID_HEARTBEAT = "preset_heartbeat"
    const val ID_RADAR = "preset_radar"
    const val ID_MATRIX_RAIN = "preset_matrix_rain"
    const val ID_CYBER_CAT = "preset_cyber_cat"
    const val ID_GAME_INVADER = "preset_game_invader"
    const val ID_CAMERA_SHUTTER = "preset_camera_shutter"
    const val ID_MINI_TEXT = "preset_mini_text"

    private val cachedAll: List<GlyphAnimation> by lazy {
        listOf(
            awakeEyes(),
            sleepingEyes(),
            phoneCallPerson(),
            typingAnimation(),
            downloadingPreview(),
            instagramAnim(),
            whatsappAnim(),
            telegramAnim(),
            moneyBanksAnim(),
            youtubeAnim(),
            spotifyAnim(),
            mailNotificationAnim(),
            plasmaBattery(),
            equalizerWave(),
            liveClockPreview(),
            pomodoroPreview(),
            navigationPreview(),
            starfieldNight(),
            owogPulse(),
            heartBeat(),
            radarSweep(),
            matrixRain(),
            cyberCat(),
            gameInvader(),
            cameraShutter(),
            miniGreetingText(),
        )
    }

    fun all(): List<GlyphAnimation> = cachedAll

    fun defaultAnimationIdFor(trigger: GlyphTrigger): String = when (trigger) {
        GlyphTrigger.IN_CALL -> ID_PHONE_CALL
        GlyphTrigger.APP_NOTIFICATION -> ID_HEARTBEAT
        GlyphTrigger.TIMER_ACTIVE -> ID_POMODORO
        GlyphTrigger.ANY_NOTIFICATION -> ID_HEARTBEAT
        GlyphTrigger.NAVIGATION -> ID_NAVIGATION
        GlyphTrigger.DOWNLOADING -> ID_DOWNLOADING
        GlyphTrigger.TYPING -> ID_TYPING
        GlyphTrigger.MUSIC_PLAYING -> ID_EQUALIZER
        GlyphTrigger.APP_FOREGROUND -> ID_AWAKE_EYES
        GlyphTrigger.CHARGING -> ID_PLASMA_BATTERY
        GlyphTrigger.DND_NIGHT -> ID_STARFIELD
        GlyphTrigger.SCREEN_OFF_AOD -> ID_SLEEPING_EYES
        GlyphTrigger.SCREEN_ON -> ID_AWAKE_EYES
    }

    fun defaultRules(
        includeRegionalTurkishBanks: Boolean = Locale.getDefault().language.equals("tr", ignoreCase = true),
    ): List<GlyphRule> = buildList {
        // System state rules
        add(GlyphRule("rule_state_in_call", GlyphTrigger.IN_CALL, animationId = ID_PHONE_CALL))
        add(GlyphRule("rule_state_timer", GlyphTrigger.TIMER_ACTIVE, animationId = ID_POMODORO))
        add(GlyphRule("rule_state_any_notification", GlyphTrigger.ANY_NOTIFICATION, animationId = ID_HEARTBEAT, enabled = false))
        add(GlyphRule("rule_state_navigation", GlyphTrigger.NAVIGATION, animationId = ID_NAVIGATION))
        add(GlyphRule("rule_state_downloading", GlyphTrigger.DOWNLOADING, animationId = ID_DOWNLOADING))
        add(GlyphRule("rule_state_charging", GlyphTrigger.CHARGING, animationId = ID_PLASMA_BATTERY))
        add(GlyphRule("rule_state_music", GlyphTrigger.MUSIC_PLAYING, animationId = ID_EQUALIZER))
        add(GlyphRule("rule_state_dnd", GlyphTrigger.DND_NIGHT, animationId = ID_STARFIELD))
        add(GlyphRule("rule_state_screen_off", GlyphTrigger.SCREEN_OFF_AOD, animationId = ID_SLEEPING_EYES))
        add(GlyphRule("rule_state_screen_on", GlyphTrigger.SCREEN_ON, animationId = ID_AWAKE_EYES))

        // Global foreground app rules
        add(GlyphRule("rule_app_fg_instagram", GlyphTrigger.APP_FOREGROUND, "com.instagram.android", "Instagram", ID_INSTAGRAM))
        add(GlyphRule("rule_app_fg_whatsapp", GlyphTrigger.APP_FOREGROUND, "com.whatsapp", "WhatsApp", ID_WHATSAPP))
        add(GlyphRule("rule_app_fg_telegram", GlyphTrigger.APP_FOREGROUND, "org.telegram.messenger", "Telegram", ID_TELEGRAM))
        add(GlyphRule("rule_app_fg_yt_stock", GlyphTrigger.APP_FOREGROUND, "com.google.android.youtube", "YouTube", ID_YOUTUBE))
        add(GlyphRule("rule_app_fg_spotify", GlyphTrigger.APP_FOREGROUND, "com.spotify.music", "Spotify", ID_SPOTIFY))

        // Regional Turkish banking apps (only pre-seeded on Turkish locale)
        if (includeRegionalTurkishBanks) {
            add(GlyphRule("rule_app_fg_akbank", GlyphTrigger.APP_FOREGROUND, "com.akbank.android.apps.akbank_direkt", "Akbank", ID_MONEY))
            add(GlyphRule("rule_app_fg_iscep", GlyphTrigger.APP_FOREGROUND, "com.pozitron.iscep", "İşCep", ID_MONEY))
            add(GlyphRule("rule_app_fg_ziraat", GlyphTrigger.APP_FOREGROUND, "com.ziraat.ziraatmobil", "Ziraat Mobil", ID_MONEY))
            add(GlyphRule("rule_app_fg_kuveyt", GlyphTrigger.APP_FOREGROUND, "com.kuveytturk.mobil", "Kuveyt Türk", ID_MONEY))
            add(GlyphRule("rule_app_fg_halkbank", GlyphTrigger.APP_FOREGROUND, "com.tmobtech.halkbank", "Halkbank", ID_MONEY))
            add(GlyphRule("rule_app_fg_papara", GlyphTrigger.APP_FOREGROUND, "com.mobillium.papara", "Papara", ID_MONEY))
            add(GlyphRule("rule_app_fg_garanti", GlyphTrigger.APP_FOREGROUND, "com.garanti.cepsubesi", "Garanti BBVA", ID_MONEY))
            add(GlyphRule("rule_app_fg_yapikredi", GlyphTrigger.APP_FOREGROUND, "com.ykb.android", "Yapı Kredi", ID_MONEY))
        }

        // Notification rules
        add(GlyphRule("rule_app_notif_whatsapp", GlyphTrigger.APP_NOTIFICATION, "com.whatsapp", "WhatsApp", ID_WHATSAPP))
        add(GlyphRule("rule_app_notif_instagram", GlyphTrigger.APP_NOTIFICATION, "com.instagram.android", "Instagram", ID_INSTAGRAM))
        add(GlyphRule("rule_app_notif_telegram", GlyphTrigger.APP_NOTIFICATION, "org.telegram.messenger", "Telegram", ID_TELEGRAM))
        add(GlyphRule("rule_app_notif_protonmail", GlyphTrigger.APP_NOTIFICATION, "ch.protonmail.android", "Proton Mail", ID_MAIL))
        add(GlyphRule("rule_app_notif_gmail", GlyphTrigger.APP_NOTIFICATION, "com.google.android.gm", "Gmail", ID_MAIL))
        add(GlyphRule("rule_app_notif_outlook", GlyphTrigger.APP_NOTIFICATION, "com.microsoft.office.outlook", "Outlook", ID_MAIL))
    }

    /**
     * Awake, expressive eyes looking around (center -> left -> right -> up -> blink -> happy)
     * — the awake companion to Sleeping Eyes!
     */
    private fun awakeEyes(): GlyphAnimation {
        data class EyePose(val dx: Int, val dy: Int, val blink: Boolean, val happy: Boolean, val ms: Int)
        val poses = listOf(
            EyePose(0, 0, false, false, 650),
            EyePose(-1, 0, false, false, 520),
            EyePose(-1, 0, false, false, 450),
            EyePose(0, 0, true, false, 130),
            EyePose(1, 0, false, false, 560),
            EyePose(1, -1, false, false, 480),
            EyePose(0, 0, false, false, 500),
            EyePose(0, 0, false, true, 520),
            EyePose(0, 0, true, false, 120),
        )
        val frames = poses.map { p ->
            CanvasBuilder().apply {
                circleRing(12.0, 12.0, 12.1, 0.45, 35)
                if (p.blink) {
                    // Quick horizontal closed blink lines
                    rect(5, 12, 5, 1, 210)
                    rect(15, 12, 5, 1, 210)
                } else if (p.happy) {
                    // Arched happy eyes (^ ^)
                    set(5, 13, 210); set(6, 12, 255); set(7, 11, 255); set(8, 12, 255); set(9, 13, 210)
                    set(15, 13, 210); set(16, 12, 255); set(17, 11, 255); set(18, 12, 255); set(19, 13, 210)
                    // Little cheek blushes
                    set(6, 15, 85); set(7, 15, 85)
                    set(17, 15, 85); set(18, 15, 85)
                } else {
                    // Rounded eye whites (5x6 with trimmed corners)
                    for (eyeX in listOf(5, 15)) {
                        for (ry in 0..5) {
                            for (rx in 0..4) {
                                val corner = (rx == 0 || rx == 4) && (ry == 0 || ry == 5)
                                if (!corner) set(eyeX + rx, 9 + ry, 235)
                            }
                        }
                        // Moving dark pupil (2x2) + tiny bright catchlight
                        val px = (eyeX + 1 + p.dx).coerceIn(eyeX + 1, eyeX + 3)
                        val py = (11 + p.dy).coerceIn(10, 13)
                        set(px, py, 30); set(px + 1, py, 30)
                        set(px, py + 1, 30); set(px + 1, py + 1, 30)
                        set(px, py, 255) // catchlight sparkle
                    }
                    // Subtle relaxed eyebrows
                    rect(6, 7, 3, 1, 80)
                    rect(16, 7, 3, 1, 80)
                }
            }.buildFrame(p.ms)
        }
        return GlyphAnimation(
            id = ID_AWAKE_EYES,
            name = "Uyanık Gözler",
            description = "Telefon açık ve boştayken etrafa bakan, göz kırpan canlı gözler",
            category = "Ekran Açık",
            frames = frames,
            builtIn = true,
        )
    }

    /** Person holding a phone handset with animated call waves. */
    private fun phoneCallPerson(): GlyphAnimation {
        val frames = (0..5).map { step ->
            CanvasBuilder().apply {
                // Person head (left-center)
                filledCircle(9.0, 9.0, 3.0, 235)
                // Person shoulders / torso
                for (y in 13..20) {
                    val half = if (y == 13) 2 else if (y == 14) 4 else 5
                    for (x in (9 - half)..(9 + half)) {
                        set(x, y, 170)
                    }
                }
                // Arm raised holding phone handset to right ear
                line(13, 15, 15, 11, 210)
                // Phone handset tilted near ear
                val tilt = if (step % 2 == 0) 0 else 1
                rect(14, 7 + tilt, 2, 5, 255)
                set(13, 7 + tilt, 255)
                set(13, 11 + tilt, 255)

                // Animated talking/signal waves radiating to the right
                val wave1 = if (step % 3 == 0) 255 else 110
                val wave2 = if (step % 3 == 1) 255 else 90
                val wave3 = if (step % 3 == 2) 255 else 70
                // Wave 1 (close)
                set(17, 8, wave1); set(18, 9, wave1); set(17, 10, wave1)
                // Wave 2 (mid)
                set(19, 7, wave2); set(20, 8, wave2); set(20, 9, wave2); set(20, 10, wave2); set(19, 11, wave2)
                // Wave 3 (outer)
                set(21, 6, wave3); set(22, 8, wave3); set(22, 10, wave3); set(21, 12, wave3)
            }.buildFrame(190)
        }
        return GlyphAnimation(
            id = ID_PHONE_CALL,
            name = "Telefon Görüşmesi",
            description = "Aramadayken kulağında telefonla konuşan piksel insan ve ses dalgaları",
            category = "Arama",
            frames = frames,
            builtIn = true,
        )
    }

    /**
     * Rounded speech bubble with 3 waving typing dots sized for 25x25 LED readability.
     */
    private fun typingAnimation(): GlyphAnimation {
        val totalFrames = 15
        val dotCentersX = listOf(7, 12, 17)
        val frames = (0 until totalFrames).map { step ->
            val phase = step.toDouble() * (2.0 * PI / totalFrames)
            CanvasBuilder().apply {
                val frameB = 135
                // Clean rounded speech bubble body (x=3..21, y=6..16)
                for (x in 5..19) {
                    set(x, 6, frameB)
                    if (x !in 6..8) set(x, 16, frameB)
                }
                for (y in 8..14) {
                    set(3, y, frameB)
                    set(21, y, frameB)
                }
                // Rounded corners
                set(4, 7, frameB); set(20, 7, frameB)
                set(4, 15, frameB); set(20, 15, frameB)

                // Speech bubble tail (bottom-left)
                set(6, 17, frameB); set(5, 18, frameB); set(5, 19, 110)
                set(6, 19, 110); set(7, 18, frameB); set(8, 17, frameB)

                // 3 perfectly symmetric circular-ish dots (centers x=7, 12, 17 inside x=3..21)
                dotCentersX.forEachIndexed { idx, cx ->
                    val wave = sin(phase - idx * 1.15)
                    val lift = ((wave + 1.0) * 0.5) // 0.0..1.0
                    val cy = (12.0 - lift * 2.1).roundToInt() // oscillates smoothly y=12..10
                    val coreB = (115 + lift * 140.0).roundToInt().coerceIn(100, 255)
                    val ringB = (coreB * (0.48 + lift * 0.34)).roundToInt().coerceIn(45, 225)
                    val cornerB = if (lift > 0.55) (coreB * 0.32).roundToInt() else 0

                    // Center bright pixel + 4 cardinal neighbors = crisp round LED dot
                    set(cx, cy, coreB)
                    blendMax(cx - 1, cy, ringB)
                    blendMax(cx + 1, cy, ringB)
                    blendMax(cx, cy - 1, ringB)
                    blendMax(cx, cy + 1, ringB)
                    if (cornerB > 0) {
                        blendMax(cx - 1, cy - 1, cornerB)
                        blendMax(cx + 1, cy - 1, cornerB)
                        blendMax(cx - 1, cy + 1, cornerB)
                        blendMax(cx + 1, cy + 1, cornerB)
                    }
                }
            }.buildFrame(85)
        }
        return GlyphAnimation(
            id = ID_TYPING,
            name = "Yazı Yazıyor (...)",
            description = "Klavyede yazarken konuşma balonunda yumuşak dalgalanan 3 nokta",
            category = "Yazma",
            frames = frames,
            builtIn = true,
        )
    }

    /** Preview animation for Downloads (at runtime replaced by real-time live % bar). */
    private fun downloadingPreview(): GlyphAnimation {
        val samplePercents = listOf(15, 35, 58, 76, 92, 100)
        val frames = samplePercents.mapIndexed { idx, pct ->
            DynamicGlyphRenderer.renderLiveDownloadFrame(pct, idx)
        }
        return GlyphAnimation(
            id = ID_DOWNLOADING,
            name = "Canlı İndirme (% Bar)",
            description = "İndirme sırasında gerçek yüzde ve dolan bar gösterir",
            category = "İndirme",
            frames = frames,
            builtIn = true,
        )
    }

    /** Instagram camera outline with rotating lens highlight and shutter flash. */
    private fun instagramAnim(): GlyphAnimation {
        val frames = (0..7).map { step ->
            CanvasBuilder().apply {
                // Rounded camera square (x=5..19, y=5..19)
                for (i in 7..17) {
                    set(i, 5, 220); set(i, 19, 220)
                    set(5, i, 220); set(19, i, 220)
                }
                set(6, 6, 200); set(18, 6, 200); set(6, 18, 200); set(18, 18, 200)

                // Viewfinder flash dot (top-right inside)
                val flashB = if (step == 3) 255 else 135
                rect(15, 7, 2, 2, flashB)

                // Center camera lens ring pulsing
                val lensR = if (step == 3) 4.2 else 3.6
                circleRing(12.0, 12.0, lensR, 0.85, 240)

                // Rotating glint around lens
                val angle = step * (2.0 * PI / 8.0)
                val gx = (12.0 + cos(angle) * 2.0).roundToInt()
                val gy = (12.0 + sin(angle) * 2.0).roundToInt()
                set(gx, gy, 255)
                if (step == 3) {
                    // Corner flash points
                    set(12, 2, 200); set(22, 12, 200); set(12, 22, 200); set(2, 12, 200)
                }
            }.buildFrame(if (step == 3) 140 else 170)
        }
        return GlyphAnimation(
            id = ID_INSTAGRAM,
            name = "Instagram Kamera",
            description = "Instagram için parlayan piksel kamera lensi ve flaş ışıltısı",
            category = "Uygulama",
            frames = frames,
            builtIn = true,
        )
    }

    /** WhatsApp chat bubble with ringing handset and signal arcs. */
    private fun whatsappAnim(): GlyphAnimation {
        val frames = (0..5).map { step ->
            CanvasBuilder().apply {
                // Circular chat bubble + bottom-left tail
                circleRing(12.5, 11.5, 8.2, 0.9, 210)
                line(6, 17, 4, 20, 210)
                line(4, 20, 8, 19, 210)

                // Curved handset inside bubble with subtle ring motion
                val wiggle = if (step % 2 == 0) 0 else 1
                val pts = listOf(
                    Pair(9, 8 + wiggle), Pair(10, 8 + wiggle),
                    Pair(9, 9 + wiggle), Pair(10, 10),
                    Pair(11, 12), Pair(12, 13), Pair(13, 14),
                    Pair(14, 14 - wiggle), Pair(15, 13 - wiggle), Pair(15, 14 - wiggle),
                )
                pts.forEach { (px, py) -> set(px, py, 255) }

                // Little sparkle waves at top-right of handset
                if (step % 3 != 2) {
                    set(14, 8, 180); set(15, 9, 220)
                }
                if (step % 3 == 1) {
                    set(16, 7, 140); set(17, 9, 140)
                }
            }.buildFrame(180)
        }
        return GlyphAnimation(
            id = ID_WHATSAPP,
            name = "WhatsApp Balonu",
            description = "WhatsApp için titreşen piksel ahizeli konuşma balonu",
            category = "Uygulama",
            frames = frames,
            builtIn = true,
        )
    }

    /** Telegram paper airplane gliding diagonally with trailing dots. */
    private fun telegramAnim(): GlyphAnimation {
        val offsets = listOf(-4, -2, 0, 2, 4, 2, 0, -2)
        val frames = offsets.mapIndexed { idx, off ->
            CanvasBuilder().apply {
                circleRing(12.0, 12.0, 12.0, 0.45, 45)
                val cx = 12 + off / 2
                val cy = 12 - off / 2

                // Crisp paper plane pointing top-right
                line(cx - 5, cy, cx + 6, cy - 5, 255)
                line(cx + 6, cy - 5, cx + 2, cy + 5, 240)
                line(cx - 5, cy, cx, cy + 2, 220)
                line(cx, cy + 2, cx + 2, cy + 5, 210)
                // Inner crease
                line(cx + 5, cy - 4, cx, cy + 2, 150)
                set(cx, cy + 4, 160)

                // Sparkling flight trail behind plane
                val t1 = if (idx % 2 == 0) 190 else 100
                val t2 = if (idx % 2 == 1) 150 else 65
                set(cx - 7, cy + 2, t1)
                set(cx - 9, cy + 4, t2)
                set(cx - 6, cy + 5, t2)
            }.buildFrame(155)
        }
        return GlyphAnimation(
            id = ID_TELEGRAM,
            name = "Telegram Uçağı",
            description = "Telegram için yıldız izi bırakarak süzülen piksel kağıt uçak",
            category = "Uygulama",
            frames = frames,
            builtIn = true,
        )
    }

    /** Spinning coin animation for banking and finance apps. */
    private fun moneyBanksAnim(): GlyphAnimation {
        val widths = listOf(7.0, 5.5, 3.2, 1.4, 3.2, 5.5)
        val frames = widths.mapIndexed { step, rx ->
            CanvasBuilder().apply {
                // Spinning ellipse coin
                for (y in 4..20) {
                    for (x in 4..20) {
                        val nx = (x - 12.0) / rx
                        val ny = (y - 12.0) / 7.2
                        val d = hypot(nx, ny)
                        if (d in 0.80..1.08) {
                            set(x, y, 245)
                        } else if (d < 0.80) {
                            set(x, y, 55)
                        }
                    }
                }
                // Crisp '$' / coin emblem when facing forward
                if (rx >= 5.0) {
                    PixelFont.drawText(this, "S", 11, 10, PixelFontSize.MICRO_3X5, 255)
                    set(12, 8, 255); set(12, 9, 255)
                    set(12, 15, 255); set(12, 16, 255)
                } else if (rx <= 2.0) {
                    line(12, 5, 12, 19, 255)
                }

                // Orbiting corner glints
                val sp = listOf(Pair(5, 6), Pair(19, 6), Pair(5, 18), Pair(19, 18))
                val active = sp[step % sp.size]
                set(active.first, active.second, 255)
                blendMax(active.first - 1, active.second, 120)
                blendMax(active.first + 1, active.second, 120)
                blendMax(active.first, active.second - 1, 120)
                blendMax(active.first, active.second + 1, 120)
            }.buildFrame(160)
        }
        return GlyphAnimation(
            id = ID_MONEY,
            name = "Parlayan Sikke",
            description = "Banka ve finans uygulamaları için dönen parıltılı piksel para",
            category = "Banka",
            frames = frames,
            builtIn = true,
        )
    }

    /** YouTube rounded screen bezel with pulsing crisp Play triangle. */
    private fun youtubeAnim(): GlyphAnimation {
        val frames = (0..5).map { step ->
            CanvasBuilder().apply {
                val frameB = 155 + (if (step % 3 == 0) 65 else 0)
                // Rounded 16:9 TV screen bezel (x=3..21, y=6..18)
                for (x in 5..19) {
                    set(x, 6, frameB); set(x, 18, frameB)
                }
                for (y in 8..16) {
                    set(3, y, frameB); set(21, y, frameB)
                }
                set(4, 7, frameB); set(20, 7, frameB); set(4, 17, frameB); set(20, 17, frameB)

                // Play triangle centered inside (pulsing brightness & slight shift)
                val shift = if (step == 2 || step == 3) 1 else 0
                val playB = if (step == 2) 255 else 225
                for (dy in -3..3) {
                    val width = 4 - kotlin.math.abs(dy)
                    for (dx in 0 until width) {
                        set(10 + shift + dx, 12 + dy, playB)
                    }
                }
                // Little progress bar sweeping at bottom
                val barEnd = 6 + (step * 2)
                for (x in 6..barEnd.coerceAtMost(18)) set(x, 20, 150)
            }.buildFrame(180)
        }
        return GlyphAnimation(
            id = ID_YOUTUBE,
            name = "YouTube Play",
            description = "YouTube için parlayan piksel oynat butonu ve ekran çerçevesi",
            category = "Uygulama",
            frames = frames,
            builtIn = true,
        )
    }

    /** Spotify iconic 3 curved sound waves rippling smoothly outward. */
    private fun spotifyAnim(): GlyphAnimation {
        val frames = (0..5).map { step ->
            CanvasBuilder().apply {
                circleRing(12.0, 12.0, 11.6, 0.7, 130)
                // 3 curved arcs (bottom, mid, top) rippling sequentially
                val arcs = listOf(
                    Triple(15.5, 4.5, if (step % 3 == 0) 255 else 115),
                    Triple(12.5, 6.2, if (step % 3 == 1) 255 else 125),
                    Triple(9.2, 7.8, if (step % 3 == 2) 255 else 135),
                )
                arcs.forEach { (baseY, halfW, bright) ->
                    val minX = (12.0 - halfW).roundToInt()
                    val maxX = (12.0 + halfW).roundToInt()
                    for (x in minX..maxX) {
                        val norm = (x - 12.0) / halfW
                        val curveY = (baseY + norm * norm * 1.9).roundToInt()
                        set(x, curveY, bright)
                        blendMax(x, curveY + 1, (bright * 0.6).roundToInt())
                    }
                }
            }.buildFrame(175)
        }
        return GlyphAnimation(
            id = ID_SPOTIFY,
            name = "Spotify Dalgaları",
            description = "Spotify için dışa doğru ritmik yayılan 3 kavisli ses dalgası",
            category = "Müzik",
            frames = frames,
            builtIn = true,
        )
    }

    /** Mail envelope opening to reveal a letter icon (notification alert). */
    private fun mailNotificationAnim(): GlyphAnimation {
        val frames = (0..5).map { step ->
            CanvasBuilder().apply {
                val open = step in 2..4
                // Envelope body (x=4..20, y=9..19)
                for (x in 4..20) {
                    set(x, 19, 220)
                    if (!open) set(x, 9, 220)
                }
                for (y in 9..19) {
                    set(4, y, 220); set(20, y, 220)
                }

                if (!open) {
                    // Closed flap V-shape
                    line(4, 9, 12, 15, 255)
                    line(20, 9, 12, 15, 255)
                } else {
                    // Open top flap pointing up
                    line(4, 9, 12, 4, 200)
                    line(20, 9, 12, 4, 200)
                    // Rising glowing letter card inside
                    val rise = if (step == 3) -1 else 0
                    rect(7, 7 + rise, 11, 7, 160)
                    line(9, 9 + rise, 15, 9 + rise, 255)
                    line(9, 11 + rise, 14, 11 + rise, 255)
                    // Inner envelope diagonal creases
                    line(4, 9, 9, 14, 210)
                    line(20, 9, 15, 14, 210)
                    // Sparkle above letter
                    if (step == 3) {
                        set(12, 2, 255); set(11, 3, 140); set(13, 3, 140)
                    }
                }
            }.buildFrame(220)
        }
        return GlyphAnimation(
            id = ID_MAIL,
            name = "Mail Zarfı",
            description = "E-posta bildirimi geldiğinde açılıp parıldayan piksel zarf",
            category = "Bildirim",
            frames = frames,
            builtIn = true,
        )
    }

    private fun sleepingEyes(): GlyphAnimation {
        val frames = listOf(0, 1, 2, 3, 2, 1).mapIndexed { idx, step ->
            CanvasBuilder().apply {
                val glow = 90 + step * 25
                for (dx in 0..4) {
                    val dip = if (dx in 1..3) 1 else 0
                    set(6 + dx, 13 + dip, glow)
                    set(14 + dx, 13 + dip, glow)
                }
                set(8, 15, glow / 2)
                set(16, 15, glow / 2)
                val zY = 8 - step
                val zBright = if (idx == 0) 60 else 150
                PixelFont.drawText(this, "Z", 17, zY, PixelFontSize.MICRO_3X5, zBright)
                if (step >= 2) {
                    set(14, 9, 70); set(15, 9, 70); set(14, 10, 70); set(15, 11, 70)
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
                PixelFont.drawText(this, "OWOG", 5, 10, PixelFontSize.MICRO_3X5, 255)
            }.buildFrame(150)
        }
        return GlyphAnimation(
            id = ID_OWOG_PULSE,
            name = "OWog Pulse",
            description = "Merkezden yayılan halka dalgası ve mini OWOG amblemi",
            category = "Ekran Açık",
            frames = frames,
            builtIn = true,
        )
    }

    private fun plasmaBattery(): GlyphAnimation {
        val samplePercents = listOf(24, 42, 65, 82, 95, 100)
        val frames = samplePercents.mapIndexed { idx, pct ->
            DynamicGlyphRenderer.renderLiveChargingFrame(pct, idx)
        }
        return GlyphAnimation(
            id = ID_PLASMA_BATTERY,
            name = "Canlı Pil (% Şarj)",
            description = "Şarj olurken gerçek pil yüzdesi ve senkron dolan piksel batarya",
            category = "Şarj",
            frames = frames,
            builtIn = true,
        )
    }

    private fun equalizerWave(): GlyphAnimation {
        val frames = (0 until 12).map { tick ->
            val bands = AudioGlyphRenderer.syntheticBands(tick * 2, volumeFraction = 0.85f)
            AudioGlyphRenderer.renderAudioWaveFrame(
                packageName = null,
                bands = bands,
                tick = tick * 2,
                durationMs = 95,
            )
        }
        return GlyphAnimation(
            id = ID_EQUALIZER,
            name = "Canlı Ses Dalgası",
            description = "Ortada aktif uygulama logosu, kenarlarda ses şiddetine göre dalga",
            category = "Müzik",
            frames = frames,
            builtIn = true,
        )
    }

    private fun liveClockPreview(): GlyphAnimation {
        val frames = listOf(0, 15, 30, 45).map { sec ->
            DynamicModesRenderer.renderLiveClockFrame(12, 30, sec)
        }
        return GlyphAnimation(
            id = ID_LIVE_CLOCK,
            name = "Canlı Dijital Saat",
            description = "Gerçek saat, dakika ve dış çember saniye yayı",
            category = "Ekran Açık",
            frames = frames,
            builtIn = true,
        )
    }

    private fun pomodoroPreview(): GlyphAnimation {
        val frames = listOf(1500, 1100, 600, 45, 0).mapIndexed { idx, rem ->
            DynamicModesRenderer.renderLiveTimerFrame(rem, 1500, idx)
        }
        return GlyphAnimation(
            id = ID_POMODORO,
            name = "Pomodoro / Sayaç",
            description = "Geri sayım dakikası ve azalan dış çember yayı",
            category = "Zamanlayıcı",
            frames = frames,
            builtIn = true,
        )
    }

    private fun navigationPreview(): GlyphAnimation {
        val dirs = listOf(
            NavigationDirection.STRAIGHT,
            NavigationDirection.RIGHT,
            NavigationDirection.LEFT,
            NavigationDirection.ARRIVED,
        )
        val frames = dirs.mapIndexed { idx, dir ->
            DynamicModesRenderer.renderNavigationFrame(dir, idx)
        }
        return GlyphAnimation(
            id = ID_NAVIGATION,
            name = "Navigasyon Okları",
            description = "Google Maps / Waze dönüş yönlerini canlı piksel okla gösterir",
            category = "Navigasyon",
            frames = frames,
            builtIn = true,
        )
    }

    private fun starfieldNight(): GlyphAnimation {
        val stars = listOf(Pair(16, 6), Pair(19, 11), Pair(15, 17), Pair(7, 18), Pair(12, 5), Pair(18, 15))
        val frames = (0..5).map { phase ->
            CanvasBuilder().apply {
                filledCircle(9.0, 10.5, 4.2, 200)
                for (y in 5..16) {
                    for (x in 5..15) {
                        if (hypot(x - 11.2, y - 9.8) <= 3.6) set(x, y, 0)
                    }
                }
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
                        blendMax(sx - 1, sy, 85); blendMax(sx + 1, sy, 85)
                        blendMax(sx, sy - 1, 85); blendMax(sx, sy + 1, 85)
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
        val scales = listOf(1.0 to 255, 0.82 to 130, 1.08 to 255, 0.85 to 110, 0.85 to 95)
        val frames = scales.mapIndexed { idx, (scale, bright) ->
            CanvasBuilder().apply {
                if (idx == 0 || idx == 2) circleRing(12.0, 12.0, 11.4, 0.65, 70)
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
            description = "Özel bildirimler için yumuşak atan piksel kalp",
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
                blips.forEachIndexed { idx, (bx, by) ->
                    val b = if ((step + idx * 4) % steps < 3) 255 else 75
                    blendMax(bx, by, b)
                }
            }.buildFrame(100)
        }
        return GlyphAnimation(
            id = ID_RADAR,
            name = "Radar Taraması",
            description = "Uyarılar için dönen radar ekranı",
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
                line(6, 9, 7 + earShift, 5, 220); line(7 + earShift, 5, 10, 8, 220)
                line(18, 9, 17 - earShift, 5, 220); line(17 - earShift, 5, 14, 8, 220)
                line(10, 8, 14, 8, 180); line(6, 9, 6, 16, 170); line(18, 9, 18, 16, 170)
                line(6, 16, 10, 19, 170); line(10, 19, 14, 19, 170); line(14, 19, 18, 16, 170)
                if (blink) {
                    rect(8, 12, 3, 1, 255); rect(14, 12, 3, 1, 255)
                } else {
                    rect(8, 11, 3, 3, 255); rect(14, 11, 3, 3, 255)
                    set(9, 12, 90); set(15, 12, 90)
                }
                set(12, 15, 220); set(11, 16, 160); set(13, 16, 160)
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
            "..#.....#..", "...#...#...", "..#######..", ".##.###.##.",
            "###########", "#.#######.#", "#.#.....#.#", "...##.##...",
        )
        val poseB = listOf(
            "..#.....#..", "#..#...#..#", "#.#######.#", "###.###.###",
            "###########", ".#########.", "..#.....#..", ".#.......#.",
        )
        val frames = listOf(poseA, poseB).mapIndexed { idx, pose ->
            CanvasBuilder().apply {
                for (y in pose.indices) {
                    for (x in pose[y].indices) {
                        if (pose[y][x] == '#') set(7 + x, 8 + y, 255)
                    }
                }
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
                if (idx == 3) filledCircle(12.0, 12.0, 2.0, 255)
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
