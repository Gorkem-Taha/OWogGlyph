package dev.owog.glyph.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
        val rules = PresetAnimations.defaultRules()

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

        // Bank app in foreground -> Money animation
        assertEquals(
            PresetAnimations.ID_MONEY,
            RuleEngine.resolveAnimation(
                DeviceState(screenOn = true, foregroundPackage = "com.akbank.android.apps.akbank_direkt"),
                rules,
                presets,
            )?.id,
        )

        // Typing beats foreground app
        assertEquals(
            PresetAnimations.ID_TYPING,
            RuleEngine.resolveAnimation(
                DeviceState(screenOn = true, typingActive = true, foregroundPackage = "com.whatsapp"),
                rules,
                presets,
            )?.id,
        )

        // Downloading beats typing & foreground app
        assertEquals(
            PresetAnimations.ID_DOWNLOADING,
            RuleEngine.resolveAnimation(
                DeviceState(
                    screenOn = true,
                    typingActive = true,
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
    fun all23BuiltInPresetsAreValidAndNonEmpty() {
        val presets = PresetAnimations.all()
        assertEquals(23, presets.size)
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
    }
}
