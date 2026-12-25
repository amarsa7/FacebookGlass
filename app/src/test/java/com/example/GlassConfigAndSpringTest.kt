package com.example

import com.example.config.GlassCatalog
import com.example.config.GlassConfig
import com.example.glass.SpringSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassConfigAndSpringTest {

    @Test
    fun `sanitized clamps out of bounds glass parameters`() {
        val dirty = GlassConfig(
            blurRadius = 250f,
            opacity = -2f,
            refractionStrength = 9f,
            chromaticDispersion = -1f,
            rimHighlightStrength = 4f,
            tintColorHex = 0x001877F2L,
            animationSpeed = 10f,
            capsuleScale = 0.2f,
        ).sanitized()

        assertEquals(GlassConfig.MAX_BLUR, dirty.blurRadius, 0.001f)
        assertEquals(GlassConfig.MIN_OPACITY, dirty.opacity, 0.001f)
        assertEquals(1f, dirty.refractionStrength, 0.001f)
        assertEquals(0f, dirty.chromaticDispersion, 0.001f)
        assertEquals(1f, dirty.rimHighlightStrength, 0.001f)
        assertEquals(0xFF1877F2L, dirty.tintColorHex)
        assertEquals(GlassConfig.MAX_SPEED, dirty.animationSpeed, 0.001f)
        assertEquals(GlassConfig.MIN_SCALE, dirty.capsuleScale, 0.001f)
    }

    @Test
    fun `all presets are already sanitized and valid`() {
        assertTrue(GlassCatalog.presets.size >= 4)
        GlassCatalog.presets.forEach { preset ->
            assertEquals(preset.config, preset.config.sanitized())
        }
    }

    @Test
    fun `spring solver moves toward target stretches while moving and settles`() {
        val solver = SpringSolver(initialPosition = 0f)
        solver.setTarget(3f)

        var sawStretch = false
        var active = true
        var frames = 0
        while (active && frames < 180) {
            active = solver.step(dtSeconds = 1f / 60f, speedMultiplier = 1.0f)
            if (solver.stretchFactor() > 1.05f) sawStretch = true
            frames++
        }

        assertTrue("Expected velocity-driven stretch during rapid tab transition", sawStretch)
        assertFalse("Expected spring to settle within 3 seconds", active)
        assertEquals(3f, solver.position, 0.01f)
        assertEquals(1f, solver.stretchFactor(), 0.001f)
    }

    @Test
    fun `higher animation speed settles faster than slow speed`() {
        fun framesToSettle(speed: Float): Int {
            val s = SpringSolver(0f)
            s.setTarget(2f)
            var count = 0
            while (s.step(1f / 60f, speed) && count < 300) {
                count++
            }
            return count
        }

        assertTrue(framesToSettle(1.8f) < framesToSettle(0.6f))
    }
}
