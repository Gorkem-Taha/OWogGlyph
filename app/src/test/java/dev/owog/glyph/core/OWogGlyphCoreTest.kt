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
        assertEquals(0, hw25[0]) // corner masked out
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
    fun ruleEngineResolvesPrioritiesDeterministically() {
        val presets = PresetAnimations.all()
        val rules = PresetAnimations.defaultRules() + listOf(
            GlyphRule(
                id = "ig_fg",
                trigger = GlyphTrigger.APP_FOREGROUND,
                targetPackage = "com.instagram.android",
                animationId = PresetAnimations.ID_CYBER_CAT,
            ),
            GlyphRule(
                id = "wa_notif",
                trigger = GlyphTrigger.APP_NOTIFICATION,
                targetPackage = "com.whatsapp",
                animationId = PresetAnimations.ID_HEARTBEAT,
            ),
        )

        // Screen off -> Sleeping Eyes
        val offAnim = RuleEngine.resolveAnimation(
            DeviceState(screenOn = false),
            rules,
            presets,
        )
        assertEquals(PresetAnimations.ID_SLEEPING_EYES, offAnim?.id)

        // Charging beats screen off
        val chargingAnim = RuleEngine.resolveAnimation(
            DeviceState(screenOn = false, charging = true),
            rules,
            presets,
        )
        assertEquals(PresetAnimations.ID_PLASMA_BATTERY, chargingAnim?.id)

        // Foreground app beats charging & music
        val fgAnim = RuleEngine.resolveAnimation(
            DeviceState(
                screenOn = true,
                charging = true,
                musicPlaying = true,
                foregroundPackage = "com.instagram.android",
            ),
            rules,
            presets,
        )
        assertEquals(PresetAnimations.ID_CYBER_CAT, fgAnim?.id)

        // Recent notification beats foreground app
        val notifAnim = RuleEngine.resolveAnimation(
            DeviceState(
                screenOn = true,
                foregroundPackage = "com.instagram.android",
                lastNotificationPackage = "com.whatsapp",
                lastNotificationAgeMs = 2_000L,
            ),
            rules,
            presets,
        )
        assertEquals(PresetAnimations.ID_HEARTBEAT, notifAnim?.id)

        // Expired notification falls back to foreground app
        val expiredNotifAnim = RuleEngine.resolveAnimation(
            DeviceState(
                screenOn = true,
                foregroundPackage = "com.instagram.android",
                lastNotificationPackage = "com.whatsapp",
                lastNotificationAgeMs = 30_000L,
            ),
            rules,
            presets,
        )
        assertEquals(PresetAnimations.ID_CYBER_CAT, expiredNotifAnim?.id)

        // Disabled rules return null
        val none = RuleEngine.resolveAnimation(
            DeviceState(screenOn = true),
            rules.map { it.copy(enabled = false) },
            presets,
        )
        assertNull(none)
    }

    @Test
    fun allBuiltInPresetsAreValidAndNonEmpty() {
        val presets = PresetAnimations.all()
        assertEquals(12, presets.size)
        for (anim in presets) {
            assertTrue("Preset ${anim.id} has frames", anim.frames.isNotEmpty())
            for (frame in anim.frames) {
                assertEquals(MatrixGeometry.PIXEL_COUNT, frame.pixels.size)
                assertTrue(frame.durationMs in MatrixGeometry.MIN_FRAME_DURATION_MS..MatrixGeometry.MAX_FRAME_DURATION_MS)
                assertTrue("Preset ${anim.id} frame has lit LEDs", frame.pixels.any { it > 0 })
            }
        }
        assertNotNull(presets.find { it.id == PresetAnimations.ID_SLEEPING_EYES })
    }
}
