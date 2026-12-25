package com.example.glass

import kotlin.math.abs

/**
 * Lightweight damped harmonic oscillator used to animate the sliding Liquid Glass
 * pill indicator across navigation tabs and compute velocity-driven horizontal stretch.
 *
 * Uses fixed sub-stepping for stability on both 60Hz and 120Hz HyperOS displays.
 */
class SpringSolver(
    initialPosition: Float = 0f,
    private val baseStiffness: Float = 360f,
    private val dampingRatio: Float = 0.72f,
) {
    var position: Float = initialPosition
        private set
    var velocity: Float = 0f
        private set
    var target: Float = initialPosition
        private set

    fun snapTo(value: Float) {
        position = value
        target = value
        velocity = 0f
    }

    fun setTarget(value: Float) {
        target = value
    }

    /**
     * Advances the spring simulation by [dtSeconds] scaled by [speedMultiplier].
     * Returns true while the indicator is still settling.
     */
    fun step(dtSeconds: Float, speedMultiplier: Float = 1.0f): Boolean {
        val clampedDt = dtSeconds.coerceIn(0f, 0.05f)
        val speed = speedMultiplier.coerceIn(0.4f, 2.0f)
        val effectiveStiffness = baseStiffness * speed * speed
        val criticalDamping = 2f * kotlin.math.sqrt(effectiveStiffness)
        val damping = dampingRatio * criticalDamping

        val subSteps = 4
        val h = (clampedDt / subSteps).coerceAtLeast(0.0001f)
        repeat(subSteps) {
            val displacement = position - target
            val acceleration = (-effectiveStiffness * displacement) - (damping * velocity)
            velocity += acceleration * h
            position += velocity * h
        }

        if (isSettled()) {
            position = target
            velocity = 0f
            return false
        }
        return true
    }

    fun isSettled(epsilonPos: Float = 0.0008f, epsilonVel: Float = 0.008f): Boolean {
        return abs(position - target) <= epsilonPos && abs(velocity) <= epsilonVel
    }

    /**
     * Computes subtle liquid capsule width expansion while the indicator is moving rapidly,
     * mimicking fluid surface tension when switching tabs.
     */
    fun stretchFactor(maxStretch: Float = 0.28f): Float {
        val normalizedSpeed = (abs(velocity) / 7.5f).coerceIn(0f, 1f)
        return 1f + (normalizedSpeed * maxStretch)
    }
}
