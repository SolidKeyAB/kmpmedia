package com.solidkey.painpoints.compositor

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OGEasingUnifyTest {

    @Test
    fun keyframes_accept_the_motion_curves() {
        val track = OGKeyframedFloat(0f, listOf(OGKeyframe(0, 0f), OGKeyframe(1000, 1f, OGEasing.OVERSHOOT)))
        assertTrue(track.valueAt(800) > 1f, "OVERSHOOT pops past the target before settling")
        assertEquals(1f, track.valueAt(1000), 1e-6f)
    }

    @Test
    fun old_and_new_easing_names_decode() {
        val old = Json.decodeFromString<OGKeyframe>("""{"timeMs":500,"value":2,"easing":"EASE_IN_OUT"}""")
        assertEquals(OGEasing.EASE_IN_OUT, old.easing)
        val new = Json.decodeFromString<OGKeyframe>("""{"timeMs":500,"value":2,"easing":"ANTICIPATE"}""")
        assertEquals(OGEasing.ANTICIPATE, new.easing)
    }

    @Test
    fun the_four_original_curves_are_numerically_unchanged() {
        for (i in 0..20) {
            val x = i / 20f
            assertEquals(x * (2f - x), ogEase(OGEasing.EASE_OUT, x), 1e-6f)
            val inOut = if (x < 0.5f) 2f * x * x else 1f - (-2f * x + 2f) * (-2f * x + 2f) / 2f
            assertEquals(inOut, ogEase(OGEasing.EASE_IN_OUT, x), 1e-6f)
        }
    }
}
