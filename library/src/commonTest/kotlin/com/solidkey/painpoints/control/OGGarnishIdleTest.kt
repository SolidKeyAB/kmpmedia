package com.solidkey.painpoints.control

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The garnish clock is gated on [OGGarnishSpec.isAnimated]. */
class OGGarnishIdleTest {

    @Test
    fun isAnimated_onlyWithAmplitudeAndSpeed() {
        assertTrue(OGGarnishSpec().isAnimated)
        assertFalse(OGGarnishSpec(amplitude = 0f).isAnimated)
        assertFalse(OGGarnishSpec(speed = 0f).isAnimated)
    }

    @Test
    fun stillGarnish_ringDoesNotChangeOverTime() {
        for (spec in listOf(OGGarnishSpec(amplitude = 0f), OGGarnishSpec(speed = 0f, edge = "bottom"))) {
            assertEquals(
                ogGarnishRing(spec, 120f, 46f, seed = 2, timeMs = 0L),
                ogGarnishRing(spec, 120f, 46f, seed = 2, timeMs = 12_345L),
            )
        }
    }
}
