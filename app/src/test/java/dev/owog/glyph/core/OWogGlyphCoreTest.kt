package dev.owog.glyph.core

import dev.owog.glyph.data.GlyphRepository
import dev.owog.glyph.data.GlyphStoreData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.hypot

class OWogGlyphCoreTest {

    @Test
    fun circularMaskExcludesCornersAndIncludesCenter() {
        assertTrue(MatrixGeometry.isInside(12, 12))
        assertFalse(MatrixGeometry.isInside(0, 0))
        assertFalse(MatrixGeometry.isInside(24, 24))
        assertFalse(MatrixGeometry.isInside(-1, 5))
        assertTrue(MatrixGeometry.activeLedCount in 480..505)
    }

    @Test
    fun touchMappingMatchesCanvasPaddingExactly() {
        val size = 500f
        val pad = size * MatrixGeometry.CANVAS_PADDING_FRACTION
        val cell = (size - pad * 2f) / MatrixGeometry.SIZE

        // Exact center maps to (12, 12)
        assertEquals(Pair(12, 12), MatrixGeometry.mapTouchToCell(size / 2f, size / 2f, size, size))
        // Exact center of rightmost LED (24, 12) maps to (24, 12) with zero drift
        val rightEdgeX = pad + 24.5f * cell
        val midY = pad + 12.5f * cell
        assertEquals(Pair(24, 12), MatrixGeometry.mapTouchToCell(rightEdgeX, midY, size, size))
        // Exact center of leftmost LED (0, 12) maps to (0, 12)
        val leftEdgeX = pad + 0.5f * cell
        assertEquals(Pair(0, 12), MatrixGeometry.mapTouchToCell(leftEdgeX, midY, size, size))
        // Top-left corner is outside circular mask -> null
        assertNull(MatrixGeometry.mapTouchToCell(pad + 0.5f * cell, pad + 0.5f * cell, size, size))
    }

    @Test
    fun hardwareBrightnessScalesInternalTo4095() {
        assertEquals(0, MatrixGeometry.toHardwareBrightness(0, 100))
        assertEquals(4095, MatrixGeometry.toHardwareBrightness(255, 100))
        assertEquals(0, MatrixGeometry.toHardwareBrightness(255, 0))
        val half = MatrixGeometry.toHardwareBrightness(255, 50)
        assertTrue(half in 2040..2055)
    }

    @Test
    fun toHardwareFrameAppliesCircularMaskAndDownsample() {
        val fullWhite = List(MatrixGeometry.PIXEL_COUNT) { 255 }
        val hw25 = MatrixGeometry.toHardwareFrame(fullWhite, masterPercent = 100, targetLength = 25)
        assertEquals(625, hw25.size)
        assertEquals(0, hw25[0])
        assertEquals(4095, hw25[MatrixGeometry.indexOf(12, 12)])

        val hw13 = MatrixGeometry.toHardwareFrame(fullWhite, masterPercent = 100, targetLength = 13)
        assertEquals(169, hw13.size)
        assertEquals(4095, hw13[6 * 13 + 6])
    }

    @Test
    fun pixelFontSupportsTurkishAndCompactText() {
        val animStatic = PixelFont.buildTextAnimation(
            id = "t1",
            name = "Static",
            text = "GÜÇ",
            size = PixelFontSize.MICRO_3X5,
        )
        assertEquals(2, animStatic.frames.size)
        assertTrue(animStatic.frames.first().pixels.any { it > 0 })

        val animMarquee = PixelFont.buildTextAnimation(
            id = "t2",
            name = "Scroll",
            text = "MERHABA OWOG",
            size = PixelFontSize.MICRO_3X5,
        )
        assertTrue(animMarquee.frames.size > 20)
    }

    @Test
    fun codecRoundTripAndCorruptInputSafety() {
        val original = PresetAnimations.all().first()
        val exported = GlyphCodec.encodeAnimation(original, timestampMs = 123456L)
        val decoded = GlyphCodec.decodeImport(exported).getOrThrow()
        assertEquals(1, decoded.size)
        assertEquals(original.name, decoded[0].name)
        assertEquals(original.frames.size, decoded[0].frames.size)
        assertFalse(decoded[0].builtIn)

        val bundleJson = GlyphCodec.encodeBundle(PresetAnimations.all().take(3))
        val bundleDecoded = GlyphCodec.decodeImport(bundleJson).getOrThrow()
        assertEquals(3, bundleDecoded.size)

        assertTrue(GlyphCodec.decodeImport("{not valid json").isFailure)
        assertTrue(GlyphCodec.decodeImport("").isFailure)
    }

    @Test
    fun ruleEngineResolvesNewPrioritiesAndFiveSecondNotificationTimeout() {
        val presets = PresetAnimations.all()
        val rules = PresetAnimations.defaultRules(includeRegionalTurkishBanks = true)

        // Idle screen on -> Awake Eyes
        assertEquals(
            PresetAnimations.ID_AWAKE_EYES,
            RuleEngine.resolveAnimation(DeviceState(screenOn = true), rules, presets)?.id,
        )

        // Screen off -> Sleeping Eyes
        assertEquals(
            PresetAnimations.ID_SLEEPING_EYES,
            RuleEngine.resolveAnimation(DeviceState(screenOn = false), rules, presets)?.id,
        )

        // Bank app in foreground -> Money animation (regional TR defaults)
        assertEquals(
            PresetAnimations.ID_MONEY,
            RuleEngine.resolveAnimation(
                DeviceState(screenOn = true, foregroundPackage = "com.akbank.android.apps.akbank_direkt"),
                rules,
                presets,
            )?.id,
        )

        // Downloading beats foreground app
        assertEquals(
            PresetAnimations.ID_DOWNLOADING,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    downloading = true,
                    downloadProgressPercent = 65,
                    foregroundPackage = "com.instagram.android",
                ),
                rules,
                presets,
            )?.id,
        )

        // Mail notification lasts 5 seconds and then disappears back to foreground app
        assertEquals(
            PresetAnimations.ID_MAIL,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    foregroundPackage = "com.spotify.music",
                    lastNotificationPackage = "ch.protonmail.android",
                    lastNotificationAgeMs = 4_900L,
                ),
                rules,
                presets,
            )?.id,
        )
        assertEquals(
            PresetAnimations.ID_SPOTIFY,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    foregroundPackage = "com.spotify.music",
                    lastNotificationPackage = "ch.protonmail.android",
                    lastNotificationAgeMs = 5_100L,
                ),
                rules,
                presets,
            )?.id,
        )

        // Active phone call has highest priority
        assertEquals(
            PresetAnimations.ID_PHONE_CALL,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    inCall = true,
                    downloading = true,
                    lastNotificationPackage = "ch.protonmail.android",
                    lastNotificationAgeMs = 1_000L,
                ),
                rules,
                presets,
            )?.id,
        )

        // Disabled rules return null
        assertNull(
            RuleEngine.resolveAnimation(
                DeviceState(screenOn = true),
                rules.map { it.copy(enabled = false) },
                presets,
            ),
        )
    }

    @Test
    fun liveDownloadRendererFillsProgressBarMonotonically() {
        val f0 = DynamicGlyphRenderer.renderLiveDownloadFrame(0, 0)
        val f50 = DynamicGlyphRenderer.renderLiveDownloadFrame(50, 0)
        val f100 = DynamicGlyphRenderer.renderLiveDownloadFrame(100, 0)
        val fIndet = DynamicGlyphRenderer.renderLiveDownloadFrame(-1, 2)

        assertEquals(MatrixGeometry.PIXEL_COUNT, f0.pixels.size)
        assertEquals(MatrixGeometry.PIXEL_COUNT, fIndet.pixels.size)

        // Bar interior row y=18, x=6..18 should have more lit pixels at 50% and 100% than 0%
        fun litBarCols(frame: GlyphFrame): Int =
            (6..18).count { x -> frame.pixels[MatrixGeometry.indexOf(x, 18)] > 0 }

        assertEquals(0, litBarCols(f0))
        assertTrue(litBarCols(f50) in 5..8)
        assertEquals(13, litBarCols(f100))
        assertTrue(litBarCols(fIndet) > 0)
    }

    @Test
    fun liveChargingRendererSyncsBatteryPercentAndBar() {
        val f10 = DynamicGlyphRenderer.renderLiveChargingFrame(10, 0)
        val f50 = DynamicGlyphRenderer.renderLiveChargingFrame(50, 0)
        val f100 = DynamicGlyphRenderer.renderLiveChargingFrame(100, 0)

        assertEquals(MatrixGeometry.PIXEL_COUNT, f10.pixels.size)
        assertEquals(MatrixGeometry.PIXEL_COUNT, f100.pixels.size)

        // Inner battery fill row y=15, x=7..16 (10 columns)
        fun filledBatteryCols(frame: GlyphFrame): Int =
            (7..16).count { x -> frame.pixels[MatrixGeometry.indexOf(x, 15)] >= 150 }

        // Percentage text region y=5..9, x=5..19
        fun textRegionLit(frame: GlyphFrame): Int =
            (5..19).sumOf { x -> (5..9).count { y -> frame.pixels[MatrixGeometry.indexOf(x, y)] > 200 } }

        assertEquals(1, filledBatteryCols(f10))
        assertEquals(5, filledBatteryCols(f50))
        assertEquals(10, filledBatteryCols(f100))
        assertTrue("Percentage digits must be visible at top", textRegionLit(f50) >= 12)
        assertTrue("100 text must be visible at top", textRegionLit(f100) >= 12)
    }

    @Test
    fun all26BuiltInPresetsAreValidAndNonEmpty() {
        val presets = PresetAnimations.all()
        assertEquals(26, presets.size)
        for (anim in presets) {
            assertTrue("Preset ${anim.id} has frames", anim.frames.isNotEmpty())
            for (frame in anim.frames) {
                assertEquals(MatrixGeometry.PIXEL_COUNT, frame.pixels.size)
                assertTrue(frame.durationMs in MatrixGeometry.MIN_FRAME_DURATION_MS..MatrixGeometry.MAX_FRAME_DURATION_MS)
                assertTrue("Preset ${anim.id} frame has lit LEDs", frame.pixels.any { it > 0 })
            }
        }
        assertNotNull(presets.find { it.id == PresetAnimations.ID_AWAKE_EYES })
        assertNotNull(presets.find { it.id == PresetAnimations.ID_PHONE_CALL })
        assertNotNull(presets.find { it.id == PresetAnimations.ID_MONEY })
        assertNotNull(presets.find { it.id == PresetAnimations.ID_MAIL })
        assertNotNull(presets.find { it.id == PresetAnimations.ID_LIVE_CLOCK })
        assertNotNull(presets.find { it.id == PresetAnimations.ID_POMODORO })
        assertNotNull(presets.find { it.id == PresetAnimations.ID_NAVIGATION })
    }

    @Test
    fun typingAnimationHasSmoothMultiFrameThreeDotBubble() {
        val typing = PresetAnimations.all().first { it.id == PresetAnimations.ID_TYPING }
        assertTrue("Typing animation should be smooth (>= 12 frames)", typing.frames.size >= 12)
        // Bubble top edge at y=6 and three symmetric dots inside
        for (frame in typing.frames) {
            assertTrue(frame.pixels[MatrixGeometry.indexOf(12, 6)] > 0)
            val interiorLit = (6..18).sumOf { x ->
                (9..13).count { y -> frame.pixels[MatrixGeometry.indexOf(x, y)] > 0 }
            }
            assertTrue("Three dots should illuminate bubble interior", interiorLit >= 9)
        }
    }

    @Test
    fun musicPlayingBeatsForegroundAppAndWorksWhenScreenOff() {
        val presets = PresetAnimations.all()
        val rules = PresetAnimations.defaultRules()

        // YouTube open + audio playing -> Live Audio Wave wins over static YouTube foreground rule
        assertEquals(
            PresetAnimations.ID_EQUALIZER,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    musicPlaying = true,
                    activeMediaPackage = "com.google.android.youtube",
                    foregroundPackage = "com.google.android.youtube",
                ),
                rules,
                presets,
            )?.id,
        )

        // YouTube open + paused -> falls back to foreground YouTube animation
        assertEquals(
            PresetAnimations.ID_YOUTUBE,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    musicPlaying = false,
                    foregroundPackage = "com.google.android.youtube",
                ),
                rules,
                presets,
            )?.id,
        )

        // Screen off + music playing -> still shows Live Audio Wave
        assertEquals(
            PresetAnimations.ID_EQUALIZER,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = false,
                    musicPlaying = true,
                    activeMediaPackage = "com.spotify.music",
                ),
                rules,
                presets,
            )?.id,
        )

        // Downloading still takes priority over music playing
        assertEquals(
            PresetAnimations.ID_DOWNLOADING,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    downloading = true,
                    downloadProgressPercent = 40,
                    musicPlaying = true,
                    activeMediaPackage = "com.spotify.music",
                ),
                rules,
                presets,
            )?.id,
        )
    }

    @Test
    fun audioWaveRendererDrawsAppLogoAndScalesOuterRingWithEnergy() {
        assertEquals(
            AudioGlyphRenderer.BuiltInLogo.YOUTUBE,
            AudioGlyphRenderer.resolveBuiltInLogo("com.google.android.youtube"),
        )
        assertEquals(
            AudioGlyphRenderer.BuiltInLogo.SPOTIFY,
            AudioGlyphRenderer.resolveBuiltInLogo("com.spotify.music"),
        )
        assertNull(AudioGlyphRenderer.resolveBuiltInLogo("com.example.unknownplayer"))

        val quietFrame = AudioGlyphRenderer.renderAudioWaveFrame(
            packageName = "com.google.android.youtube",
            bands = FloatArray(AudioGlyphRenderer.BAND_COUNT) { 0.05f },
            tick = 1,
        )
        val loudFrame = AudioGlyphRenderer.renderAudioWaveFrame(
            packageName = "com.google.android.youtube",
            bands = FloatArray(AudioGlyphRenderer.BAND_COUNT) { 0.95f },
            tick = 1,
        )

        fun outerWaveEnergy(frame: GlyphFrame): Int {
            var sum = 0
            for (y in 0 until MatrixGeometry.SIZE) {
                for (x in 0 until MatrixGeometry.SIZE) {
                    if (hypot(x - 12.0, y - 12.0) >= 8.0) {
                        sum += frame.pixels[MatrixGeometry.indexOf(x, y)]
                    }
                }
            }
            return sum
        }

        fun centerLogoLit(frame: GlyphFrame): Int {
            var count = 0
            for (y in 7..17) {
                for (x in 7..17) {
                    if (frame.pixels[MatrixGeometry.indexOf(x, y)] > 0) count++
                }
            }
            return count
        }

        fun sideBarLitPixels(frame: GlyphFrame): Int {
            val cols = listOf(1, 3, 5, 19, 21, 23)
            return cols.sumOf { x ->
                (0 until MatrixGeometry.SIZE).count { y -> frame.pixels[MatrixGeometry.indexOf(x, y)] > 0 }
            }
        }

        fun gapColsLitPixels(frame: GlyphFrame): Int {
            val gaps = listOf(2, 4, 6, 18, 20, 22)
            return gaps.sumOf { x ->
                (0 until MatrixGeometry.SIZE).count { y -> frame.pixels[MatrixGeometry.indexOf(x, y)] > 0 }
            }
        }

        assertTrue("Center YouTube logo should be visible", centerLogoLit(quietFrame) >= 18)
        assertEquals("Gap columns between vertical bars should stay dark for crisp separation", 0, gapColsLitPixels(loudFrame))
        assertTrue("Quiet side bars should stay short at bottom", sideBarLitPixels(quietFrame) in 6..18)
        assertTrue(
            "Loud audio should raise vertical equalizer bars significantly higher",
            sideBarLitPixels(loudFrame) > sideBarLitPixels(quietFrame) * 4,
        )

        // Custom extracted 11x11 icon renders cleanly in center for unknown apps
        val customCross = IntArray(AudioGlyphRenderer.ICON_SIZE * AudioGlyphRenderer.ICON_SIZE) { idx ->
            val x = idx % AudioGlyphRenderer.ICON_SIZE
            val y = idx / AudioGlyphRenderer.ICON_SIZE
            if (x == 5 || y == 5) 240 else 0
        }
        val customFrame = AudioGlyphRenderer.renderAudioWaveFrame(
            packageName = "com.example.customradio",
            bands = AudioGlyphRenderer.syntheticBands(4, 0.8f),
            tick = 4,
            customIcon11x11 = customCross,
        )
        assertTrue(customFrame.pixels[MatrixGeometry.indexOf(12, 12)] > 150)
    }

    @Test
    fun storeMigrationV2ToV3UpgradesMusicRulePriority() {
        val v2Rules = PresetAnimations.defaultRules().map { rule ->
            if (rule.trigger == GlyphTrigger.MUSIC_PLAYING) rule.copy(priority = 50) else rule
        }
        val migrated = GlyphRepository.migrateStoreIfNeeded(
            GlyphStoreData(schemaVersion = 2, rules = v2Rules),
        )
        assertEquals(GlyphStoreData.CURRENT_STORE_SCHEMA, migrated.schemaVersion)
        val musicRule = migrated.rules.first { it.trigger == GlyphTrigger.MUSIC_PLAYING }
        assertEquals(GlyphTrigger.MUSIC_PLAYING.defaultPriority, musicRule.priority)
        assertTrue(musicRule.priority > GlyphTrigger.APP_FOREGROUND.defaultPriority)
    }

    @Test
    fun onboardingAndBootAutoStartDefaultsAndLegacyJsonCompatibility() {
        val fresh = GlyphStoreData()
        assertFalse(fresh.onboardingCompleted)
        assertTrue(fresh.autoStartOnBoot)

        // Legacy store JSON without onboardingCompleted/autoStartOnBoot decodes cleanly with safe defaults
        val legacyJson = """{"schemaVersion":3,"masterBrightnessPercent":75,"liveMonitorEnabled":true}"""
        val decoded = GlyphCodec.json.decodeFromString<GlyphStoreData>(legacyJson)
        assertEquals(75, decoded.masterBrightnessPercent)
        assertTrue(decoded.liveMonitorEnabled)
        assertFalse(decoded.onboardingCompleted)
        assertTrue(decoded.autoStartOnBoot)

        // Built-in preset IDs are unique for localization mapping
        val ids = PresetAnimations.all().map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun smartPowerPolicyHandlesPausePocketFlipAndOvernightSchedule() {
        val overnightDim = NightScheduleConfig(
            mode = NightScheduleMode.DIM,
            startHour = 23,
            startMinute = 0,
            endHour = 7,
            endMinute = 0,
            dimBrightnessPercent = 15,
        )
        val overnightOff = overnightDim.copy(mode = NightScheduleMode.SLEEP_LED_OFF)
        val daytimeOff = NightScheduleConfig(
            mode = NightScheduleMode.SLEEP_LED_OFF,
            startHour = 9,
            startMinute = 0,
            endHour = 17,
            endMinute = 0,
        )

        // Overnight schedule wrap-around checks
        assertTrue(SmartPowerPolicy.isWithinSchedule(23, 30, overnightDim))
        assertTrue(SmartPowerPolicy.isWithinSchedule(2, 15, overnightDim))
        assertFalse(SmartPowerPolicy.isWithinSchedule(7, 0, overnightDim))
        assertFalse(SmartPowerPolicy.isWithinSchedule(14, 0, overnightDim))

        // Daytime schedule checks
        assertTrue(SmartPowerPolicy.isWithinSchedule(12, 0, daytimeOff))
        assertFalse(SmartPowerPolicy.isWithinSchedule(20, 0, daytimeOff))

        // User pause overrides everything
        val paused = SmartPowerPolicy.evaluate(
            userPaused = true,
            pocketModeEnabled = false,
            isProximityNear = false,
            flipToGlyphOnly = false,
            isFaceDown = false,
            schedule = overnightDim,
            currentHour = 14,
            currentMinute = 0,
            baseBrightnessPercent = 80,
        )
        assertFalse(paused.allowOutput)
        assertEquals(PowerSuppressionReason.USER_PAUSED, paused.suppressionReason)

        // Pocket mode suppresses LED when proximity is covered
        val pocket = SmartPowerPolicy.evaluate(
            userPaused = false,
            pocketModeEnabled = true,
            isProximityNear = true,
            flipToGlyphOnly = false,
            isFaceDown = false,
            schedule = overnightDim,
            currentHour = 14,
            currentMinute = 0,
            baseBrightnessPercent = 80,
        )
        assertFalse(pocket.allowOutput)
        assertEquals(PowerSuppressionReason.POCKET_COVERED, pocket.suppressionReason)

        // Flip to Glyph suppresses when face-up and allows when face-down
        val faceUp = SmartPowerPolicy.evaluate(
            userPaused = false,
            pocketModeEnabled = false,
            isProximityNear = false,
            flipToGlyphOnly = true,
            isFaceDown = false,
            schedule = overnightDim,
            currentHour = 14,
            currentMinute = 0,
            baseBrightnessPercent = 80,
        )
        assertFalse(faceUp.allowOutput)
        assertEquals(PowerSuppressionReason.NOT_FACE_DOWN, faceUp.suppressionReason)

        val faceDown = SmartPowerPolicy.evaluate(
            userPaused = false,
            pocketModeEnabled = false,
            isProximityNear = false,
            flipToGlyphOnly = true,
            isFaceDown = true,
            schedule = overnightDim,
            currentHour = 14,
            currentMinute = 0,
            baseBrightnessPercent = 80,
        )
        assertTrue(faceDown.allowOutput)
        assertEquals(80, faceDown.effectiveBrightness)

        // Night DIM caps brightness; Night LED OFF suppresses output
        val dimmed = SmartPowerPolicy.evaluate(
            userPaused = false,
            pocketModeEnabled = false,
            isProximityNear = false,
            flipToGlyphOnly = false,
            isFaceDown = false,
            schedule = overnightDim,
            currentHour = 1,
            currentMinute = 30,
            baseBrightnessPercent = 80,
        )
        assertTrue(dimmed.allowOutput)
        assertEquals(15, dimmed.effectiveBrightness)

        val nightOff = SmartPowerPolicy.evaluate(
            userPaused = false,
            pocketModeEnabled = false,
            isProximityNear = false,
            flipToGlyphOnly = false,
            isFaceDown = false,
            schedule = overnightOff,
            currentHour = 23,
            currentMinute = 45,
            baseBrightnessPercent = 80,
        )
        assertFalse(nightOff.allowOutput)
        assertEquals(PowerSuppressionReason.NIGHT_OFF, nightOff.suppressionReason)
    }

    @Test
    fun customNotificationWindowAndAnyNotificationFallbackAndV4Migration() {
        val presets = PresetAnimations.all()
        val rulesWithAnyEnabled = PresetAnimations.defaultRules().map { r ->
            if (r.trigger == GlyphTrigger.ANY_NOTIFICATION) r.copy(enabled = true) else r
        }

        // Unknown app notification triggers ANY_NOTIFICATION within custom 10s window
        assertEquals(
            PresetAnimations.ID_HEARTBEAT,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    lastNotificationPackage = "com.example.delivery",
                    lastNotificationAgeMs = 8_500L,
                ),
                rulesWithAnyEnabled,
                presets,
                notificationWindowMs = 10_000L,
            )?.id,
        )

        // Expires after custom 10s window
        assertEquals(
            PresetAnimations.ID_AWAKE_EYES,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    lastNotificationPackage = "com.example.delivery",
                    lastNotificationAgeMs = 10_500L,
                ),
                rulesWithAnyEnabled,
                presets,
                notificationWindowMs = 10_000L,
            )?.id,
        )

        // Dedicated WhatsApp notification rule (110) still beats ANY_NOTIFICATION (105)
        assertEquals(
            PresetAnimations.ID_WHATSAPP,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    lastNotificationPackage = "com.whatsapp",
                    lastNotificationAgeMs = 2_000L,
                ),
                rulesWithAnyEnabled,
                presets,
                notificationWindowMs = 10_000L,
            )?.id,
        )

        // Store migration v3 -> v4 adds disabled ANY_NOTIFICATION rule cleanly
        val v3Rules = PresetAnimations.defaultRules().filterNot { it.trigger == GlyphTrigger.ANY_NOTIFICATION }
        val migrated = GlyphRepository.migrateStoreIfNeeded(GlyphStoreData(schemaVersion = 3, rules = v3Rules))
        assertEquals(GlyphStoreData.CURRENT_STORE_SCHEMA, migrated.schemaVersion)
        val anyRule = migrated.rules.firstOrNull { it.trigger == GlyphTrigger.ANY_NOTIFICATION }
        assertNotNull(anyRule)
        assertFalse(anyRule!!.enabled)
    }

    @Test
    fun pixelEditorOpsBrushSymmetryFloodFillShiftShapesAndLuma() {
        val empty = GlyphFrame(MatrixGeometry.emptyPixels(), 180)

        // Symmetry brush paints both (5, 12) and mirrored (19, 12)
        val sym = PixelEditorOps.paintBrush(empty, 5, 12, 255, mirrorHorizontal = true)
        assertEquals(255, sym.pixels[MatrixGeometry.indexOf(5, 12)])
        assertEquals(255, sym.pixels[MatrixGeometry.indexOf(19, 12)])

        // Shift moves pixel cleanly (+2 right, -1 up)
        val shifted = PixelEditorOps.shift(sym, dx = 2, dy = -1)
        assertEquals(255, shifted.pixels[MatrixGeometry.indexOf(7, 11)])
        assertEquals(0, shifted.pixels[MatrixGeometry.indexOf(5, 12)])

        // Draw enclosed 5x5 box around center (10..14, 10..14) and flood-fill interior only
        var boxed = empty
        boxed = PixelEditorOps.drawLine(boxed, 10, 10, 14, 10, 255)
        boxed = PixelEditorOps.drawLine(boxed, 10, 14, 14, 14, 255)
        boxed = PixelEditorOps.drawLine(boxed, 10, 10, 10, 14, 255)
        boxed = PixelEditorOps.drawLine(boxed, 14, 10, 14, 14, 255)
        val filled = PixelEditorOps.floodFill(boxed, 12, 12, 160)
        assertEquals(160, filled.pixels[MatrixGeometry.indexOf(12, 12)])
        assertEquals(160, filled.pixels[MatrixGeometry.indexOf(11, 11)])
        assertEquals(0, filled.pixels[MatrixGeometry.indexOf(8, 12)]) // outside box untouched
        assertEquals(0, filled.pixels[MatrixGeometry.indexOf(0, 0)]) // outside circular mask

        // Circle outline draws pixels around given radius without filling center
        val circle = PixelEditorOps.drawCircleOutline(empty, 12, 12, 17, 12, 255)
        assertEquals(0, circle.pixels[MatrixGeometry.indexOf(12, 12)])
        assertEquals(255, circle.pixels[MatrixGeometry.indexOf(17, 12)])
        assertEquals(255, circle.pixels[MatrixGeometry.indexOf(7, 12)])
        assertEquals(255, circle.pixels[MatrixGeometry.indexOf(12, 7)])
        assertEquals(255, circle.pixels[MatrixGeometry.indexOf(12, 17)])

        // Luma conversion applies threshold, invert, and circular mask
        val luma = IntArray(MatrixGeometry.PIXEL_COUNT) { 200 }
        val normalPixels = PixelEditorOps.convertLumaToPixels(luma, threshold = 50, contrast = 1.0f, invert = false)
        assertEquals(200, normalPixels[MatrixGeometry.indexOf(12, 12)])
        assertEquals(0, normalPixels[MatrixGeometry.indexOf(0, 0)])
        val invertedPixels = PixelEditorOps.convertLumaToPixels(luma, threshold = 100, contrast = 1.0f, invert = true)
        assertEquals(0, invertedPixels[MatrixGeometry.indexOf(12, 12)]) // 255-200=55 < 100 -> 0
    }

    @Test
    fun editorHistorySupportsUndoRedoBranchingAndMaxCap() {
        val h = EditorHistory("s0", maxEntries = 3)
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)

        h.push("s1")
        h.push("s2")
        h.push("s3")
        h.push("s4") // s0 evicted because maxEntries = 3
        assertEquals("s4", h.current)
        assertTrue(h.canUndo)

        assertEquals("s3", h.undo())
        assertEquals("s2", h.undo())
        assertTrue(h.canRedo)
        assertEquals("s3", h.redo())

        // Pushing after undo clears redo branch
        h.push("s3_alt")
        assertFalse(h.canRedo)
        assertEquals("s3_alt", h.current)
        assertEquals("s3", h.undo())
        assertEquals("s2", h.undo())
        assertEquals("s1", h.undo())
        assertNull(h.undo()) // s0 was capped out
    }

    @Test
    fun dynamicClockPomodoroAndNavigationRenderersAndParser() {
        // Clock renders top hour & bottom minute digits plus outer seconds arc
        val clock = DynamicModesRenderer.renderLiveClockFrame(16, 45, 30)
        assertEquals(MatrixGeometry.PIXEL_COUNT, clock.pixels.size)
        val topDigits = (8..16).sumOf { x -> (5..9).count { y -> clock.pixels[MatrixGeometry.indexOf(x, y)] > 200 } }
        val botDigits = (8..16).sumOf { x -> (14..18).count { y -> clock.pixels[MatrixGeometry.indexOf(x, y)] > 200 } }
        assertTrue(topDigits >= 10)
        assertTrue(botDigits >= 10)

        // Pomodoro renders countdown and completion checkmark
        val timerMid = DynamicModesRenderer.renderLiveTimerFrame(900, 1500, 1)
        val timerDone = DynamicModesRenderer.renderLiveTimerFrame(0, 1500, 0)
        assertTrue(timerMid.pixels.any { it == 255 })
        assertTrue(timerDone.pixels[MatrixGeometry.indexOf(11, 16)] == 255)

        // Navigation parser handles EN & TR across Maps/Waze/Yandex and ignores non-nav apps
        assertEquals(
            NavigationDirection.LEFT,
            NavigationParser.parseFromNotification("com.google.android.apps.maps", "200 m", "Turn left onto Istiklal"),
        )
        assertEquals(
            NavigationDirection.RIGHT,
            NavigationParser.parseFromNotification("com.google.android.apps.maps", "150 m sonra", "sağa dönün"),
        )
        assertEquals(
            NavigationDirection.UTURN,
            NavigationParser.parseFromNotification("com.waze", "Make a U-turn", "in 50m"),
        )
        assertEquals(
            NavigationDirection.ARRIVED,
            NavigationParser.parseFromNotification("ru.yandex.yandexnavi", "Hedefe vardınız", ""),
        )
        assertNull(NavigationParser.parseFromNotification("com.whatsapp", "Turn left", "see you soon"))

        // All navigation directions render distinct valid frames
        val leftFrame = DynamicModesRenderer.renderNavigationFrame(NavigationDirection.LEFT, 1)
        val rightFrame = DynamicModesRenderer.renderNavigationFrame(NavigationDirection.RIGHT, 1)
        assertFalse(leftFrame.pixels == rightFrame.pixels)
    }

    @Test
    fun fullBackupRoundTripAndV5MigrationWorkCleanly() {
        val customAnim = GlyphAnimation(
            id = "custom_test_1",
            name = "My Wave",
            frames = listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 180).withPixel(12, 12, 255)),
            builtIn = false,
        )
        val backup = GlyphFullBackup(
            exportedAtEpochMs = 999_999L,
            masterBrightnessPercent = 65,
            pocketModeEnabled = false,
            flipToGlyphOnly = true,
            nightSchedule = NightScheduleConfig(mode = NightScheduleMode.DIM, startHour = 22, endHour = 6),
            notificationDurationSec = 9,
            audioWaveMode = AudioWaveMode.SYNTHETIC,
            customAnimations = listOf(customAnim),
            rules = PresetAnimations.defaultRules(),
        )
        val encoded = GlyphCodec.encodeFullBackup(backup)
        val decoded = GlyphCodec.decodeFullBackup(encoded).getOrThrow()
        assertEquals(65, decoded.masterBrightnessPercent)
        assertFalse(decoded.pocketModeEnabled)
        assertTrue(decoded.flipToGlyphOnly)
        assertEquals(NightScheduleMode.DIM, decoded.nightSchedule.mode)
        assertEquals(9, decoded.notificationDurationSec)
        assertEquals(AudioWaveMode.SYNTHETIC, decoded.audioWaveMode)
        assertEquals(1, decoded.customAnimations.size)
        assertEquals("My Wave", decoded.customAnimations.first().name)

        // Regular animation bundle is rejected as a full backup
        val animBundle = GlyphCodec.encodeAnimation(customAnim)
        assertTrue(GlyphCodec.decodeFullBackup(animBundle).isFailure)

        // Store migration v4 -> v5 adds TIMER_ACTIVE and NAVIGATION rules
        val v4Rules = PresetAnimations.defaultRules().filterNot {
            it.trigger == GlyphTrigger.TIMER_ACTIVE || it.trigger == GlyphTrigger.NAVIGATION
        }
        val migrated = GlyphRepository.migrateStoreIfNeeded(GlyphStoreData(schemaVersion = 4, rules = v4Rules))
        assertEquals(GlyphStoreData.CURRENT_STORE_SCHEMA, migrated.schemaVersion)
        assertNotNull(migrated.rules.firstOrNull { it.trigger == GlyphTrigger.TIMER_ACTIVE })
        assertNotNull(migrated.rules.firstOrNull { it.trigger == GlyphTrigger.NAVIGATION })
    }

    @Test
    fun pocketModeDoesNotSuppressFaceDownDeskAndFlipToGlyphWorksTogether() {
        val scheduleOff = NightScheduleConfig(mode = NightScheduleMode.OFF)

        // Face-down on a desk covers front proximity sensor (isProximityNear=true, isFaceDown=true):
        // Pocket Mode MUST NOT suppress LEDs so Nothing Phone (3) back matrix stays visible!
        val faceDownWithPocketAndFlip = SmartPowerPolicy.evaluate(
            userPaused = false,
            pocketModeEnabled = true,
            isProximityNear = true,
            flipToGlyphOnly = true,
            isFaceDown = true,
            schedule = scheduleOff,
            currentHour = 14,
            currentMinute = 0,
            baseBrightnessPercent = 80,
        )
        assertTrue(faceDownWithPocketAndFlip.allowOutput)
        assertEquals(80, faceDownWithPocketAndFlip.effectiveBrightness)
        assertNull(faceDownWithPocketAndFlip.suppressionReason)

        // In a pocket (upright/tilted, not face-down) with proximity covered -> suppressed!
        val inPocket = SmartPowerPolicy.evaluate(
            userPaused = false,
            pocketModeEnabled = true,
            isProximityNear = true,
            flipToGlyphOnly = false,
            isFaceDown = false,
            schedule = scheduleOff,
            currentHour = 14,
            currentMinute = 0,
            baseBrightnessPercent = 80,
        )
        assertFalse(inPocket.allowOutput)
        assertEquals(PowerSuppressionReason.POCKET_COVERED, inPocket.suppressionReason)
    }

    @Test
    fun navigationParserIgnoresNonTurnMapNotifications() {
        assertNull(
            NavigationParser.parseFromNotification(
                "com.google.android.apps.maps",
                "Location sharing",
                "Sharing your real-time location",
            ),
        )
        assertNull(
            NavigationParser.parseFromNotification(
                "com.google.android.apps.maps",
                "Offline maps",
                "Downloading Istanbul region",
            ),
        )
        assertEquals(
            NavigationDirection.STRAIGHT,
            NavigationParser.parseFromNotification(
                "com.google.android.apps.maps",
                "500 m",
                "Continue straight on E5",
            ),
        )
    }

    @Test
    fun clockAndTimeFormattingStayAsciiUnderArabicLocale() {
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-SA"))
            assertEquals("09:05", SmartPowerPolicy.formatTime(9, 5))
            val clock = DynamicModesRenderer.renderLiveClockFrame(9, 5, 30)
            val topDigits = (8..16).sumOf { x -> (5..9).count { y -> clock.pixels[MatrixGeometry.indexOf(x, y)] > 200 } }
            val botDigits = (8..16).sumOf { x -> (14..18).count { y -> clock.pixels[MatrixGeometry.indexOf(x, y)] > 200 } }
            assertTrue("Clock hours must render ASCII digits even on Arabic locale", topDigits >= 10)
            assertTrue("Clock minutes must render ASCII digits even on Arabic locale", botDigits >= 10)
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun globalDefaultRulesExcludeModdedAppsAndRegionalBanks() {
        val globalRules = PresetAnimations.defaultRules(includeRegionalTurkishBanks = false)
        assertTrue(globalRules.none { it.targetPackage?.contains("revanced", ignoreCase = true) == true })
        assertTrue(globalRules.none { it.targetPackage == "com.akbank.android.apps.akbank_direkt" })
        assertTrue(globalRules.none { it.trigger == GlyphTrigger.TYPING })
        assertTrue(globalRules.any { it.targetPackage == "com.google.android.youtube" })
    }

    @Test
    fun repositoryPreservesPriorityAndResetsStateRuleOnDeletedCustomAnimation() {
        val customId = "custom_unit_test_anim"
        val customAnim = GlyphAnimation(
            id = customId,
            name = "Unit Custom",
            frames = listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 180).withPixel(12, 12, 255)),
            builtIn = false,
        )
        GlyphRepository.saveCustomAnimation(customAnim)
        GlyphRepository.upsertStateRule(GlyphTrigger.SCREEN_ON, customId, enabled = true)
        val ruleId = GlyphRepository.state.value.data.rules
            .first { it.trigger == GlyphTrigger.SCREEN_ON && it.targetPackage == null }.id
        val beforePrio = GlyphRepository.state.value.data.rules.first { it.id == ruleId }.priority

        GlyphRepository.adjustRulePriority(ruleId, +15)
        val raisedPrio = GlyphRepository.state.value.data.rules.first { it.id == ruleId }.priority
        assertEquals(beforePrio + 15, raisedPrio)

        // Toggling or changing animation via upsertStateRule must preserve custom priority
        GlyphRepository.upsertStateRule(GlyphTrigger.SCREEN_ON, customId, enabled = false)
        val afterToggle = GlyphRepository.state.value.data.rules
            .first { it.trigger == GlyphTrigger.SCREEN_ON && it.targetPackage == null }
        assertEquals(raisedPrio, afterToggle.priority)
        assertFalse(afterToggle.enabled)

        // Deleting the custom animation resets the state rule to the trigger's built-in fallback
        GlyphRepository.deleteCustomAnimation(customId)
        val afterDelete = GlyphRepository.state.value.data.rules
            .first { it.trigger == GlyphTrigger.SCREEN_ON && it.targetPackage == null }
        assertEquals(PresetAnimations.ID_AWAKE_EYES, afterDelete.animationId)

        // Restore default priority cleanly
        GlyphRepository.resetRulePriorities()
        GlyphRepository.upsertStateRule(GlyphTrigger.SCREEN_ON, PresetAnimations.ID_AWAKE_EYES, enabled = true)
    }

    @Test
    fun pixelFontCapsVeryLongTextAndCodecRejectsOversizedImport() {
        val hugeText = "A".repeat(500)
        val anim = PixelFont.buildTextAnimation(id = "cap_test", name = "Cap", text = hugeText)
        assertTrue("Marquee frames must stay bounded for long inputs", anim.frames.size <= 200)

        val hugeJson = " ".repeat(GlyphCodec.MAX_IMPORT_CHARS + 10)
        assertTrue(GlyphCodec.decodeImport(hugeJson).isFailure)
        assertTrue(GlyphCodec.decodeFullBackup(hugeJson).isFailure)
    }

    @Test
    fun backupCodecSanitizesRuleBoundsStringsAndLegalConsentDefaults() {
        val fresh = GlyphStoreData()
        assertEquals(0, fresh.legalAcceptedVersion)

        val manyRules = (1..250).map { i ->
            GlyphRule(
                id = "r_${i}_${"x".repeat(120)}",
                trigger = GlyphTrigger.APP_FOREGROUND,
                targetPackage = "com.example.${"p".repeat(200)}",
                targetAppLabel = "Label_${"L".repeat(150)}",
                animationId = PresetAnimations.ID_AWAKE_EYES,
                priority = 9999,
            )
        }
        val oversizedAnim = GlyphAnimation(
            id = "a_${"z".repeat(120)}",
            name = "N".repeat(200),
            description = "D".repeat(500),
            frames = listOf(GlyphFrame(MatrixGeometry.emptyPixels(), 180)),
            builtIn = false,
        )
        val raw = GlyphCodec.encodeFullBackup(
            GlyphFullBackup(
                customAnimations = listOf(oversizedAnim),
                rules = manyRules,
            ),
        )
        val decoded = GlyphCodec.decodeFullBackup(raw).getOrThrow()
        assertEquals(GlyphCodec.MAX_IMPORT_RULES, decoded.rules.size)
        assertEquals(200, decoded.rules.first().priority)
        assertTrue(decoded.rules.first().id.length <= 80)
        assertTrue((decoded.rules.first().targetPackage?.length ?: 0) <= 150)
        assertTrue((decoded.rules.first().targetAppLabel?.length ?: 0) <= 80)
        assertTrue(decoded.customAnimations.first().name.length <= 80)
        assertTrue(decoded.customAnimations.first().description.length <= 240)
    }
}
