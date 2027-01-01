package com.solidkey.painpoints.control

import kotlin.test.Test
import kotlin.test.assertEquals

class OGSliderTest {
    @Test
    fun fraction_mapsAndClamps() {
        assertEquals(0.25f, ogSliderFraction(1.5f, 1f..3f), 1e-5f)
        assertEquals(0f, ogSliderFraction(-4f, 0f..1f))
        assertEquals(1f, ogSliderFraction(9f, 0f..1f))
        assertEquals(0f, ogSliderFraction(1f, 2f..2f))
    }

    @Test
    fun snap_continuousOnlyClamps() {
        assertEquals(0.37f, ogSliderSnap(0.37f, 0f..1f, 0), 1e-6f)
        assertEquals(1f, ogSliderSnap(1.2f, 0f..1f, 0))
    }

    @Test
    fun snap_stepsAreBetweenTheEnds() {
        // 3 steps = 5 values: 0, 0.25, 0.5, 0.75, 1 (as in Material).
        assertEquals(0.25f, ogSliderSnap(0.3f, 0f..1f, 3), 1e-6f)
        assertEquals(0.75f, ogSliderSnap(0.7f, 0f..1f, 3), 1e-6f)
        assertEquals(3f, ogSliderSnap(2.9f, 1f..3f, 1), 1e-6f)
        assertEquals(2f, ogSliderSnap(2.2f, 1f..3f, 1), 1e-6f)
    }
}
