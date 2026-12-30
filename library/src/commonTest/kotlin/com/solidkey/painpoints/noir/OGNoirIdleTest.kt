package com.solidkey.painpoints.noir

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The redraw gates and batching behind the noir overlays. */
class OGNoirIdleTest {

    @Test
    fun spotlight_isAnimated_onlyWhenAVisibleScrimSwings() {
        assertFalse(OGSpotlightSpec().isAnimated)                                  // default: static
        assertTrue(OGSpotlightSpec(swingAmp = 0.1f).isAnimated)
        assertFalse(OGSpotlightSpec(swingAmp = 0.1f, scrimOpacity = 0f).isAnimated) // nothing drawn
        assertFalse(OGSpotlightSpec(swingAmp = -1f).sanitized().isAnimated)
    }

    @Test
    fun grainSeed_changesOnlySpeedTimesPerSecond() {
        val s = OGGrainSpec(speed = 24f).sanitized()
        val seeds = (0 until 60).map { grainSeed(s, it / 60f) }.toSet() // one second at 60fps
        assertEquals(24, seeds.size)
    }

    @Test
    fun grainLevels_keepEveryDotPosition_andQuantizeOpacityFinely() {
        val spec = OGGrainSpec(intensity = 0.4f).sanitized()
        val w = 300f; val h = 200f; val seed = 7
        val levels = grainLevels(spec, seed, w, h)
        assertEquals(GRAIN_ALPHA_LEVELS, levels.size)

        // Replay the original per-dot draw's random stream and find every dot in its level.
        val dotCount = (spec.intensity * 2500f).toInt().coerceIn(50, 2500)
        assertEquals(dotCount * 2, levels.sumOf { it.size })
        val rng = kotlin.random.Random(seed)
        val fill = IntArray(GRAIN_ALPHA_LEVELS)
        val maxStep = 0.65f * spec.intensity / GRAIN_ALPHA_LEVELS
        repeat(dotCount) {
            val x = rng.nextFloat() * w
            val y = rng.nextFloat() * h
            val alpha = ((rng.nextFloat() * 0.65f + 0.35f) * spec.intensity).coerceIn(0f, 1f)
            val l = (0 until GRAIN_ALPHA_LEVELS).first { i ->
                val arr = levels[i]
                fill[i] < arr.size && arr[fill[i]] == x && arr[fill[i] + 1] == y
            }
            fill[l] += 2
            assertTrue(abs(grainLevelAlpha(spec, l) - alpha) <= maxStep / 2f + 1e-6f, "dot opacity within half a level")
        }
    }
}
