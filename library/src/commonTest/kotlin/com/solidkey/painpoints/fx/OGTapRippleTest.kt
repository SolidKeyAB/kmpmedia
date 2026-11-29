package com.solidkey.painpoints.fx

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OGTapRippleTest {

    @Test
    fun presets_exist_and_are_case_insensitive() {
        for (n in listOf("finger", "neon", "ghost")) assertNotNull(OGTapRipple.preset(n), "preset $n")
        assertNotNull(OGTapRipple.preset("FINGER"))
        assertNotNull(OGTapRipple.preset("Neon"))
        assertEquals(3, OGTapRipple.presets.size)
    }

    @Test
    fun codec_round_trips() {
        for ((_, spec) in OGTapRipple.presets) {
            val back = OGTapRipple.decodeSpec(OGTapRipple.encode(spec))
            assertEquals(spec, back)
        }
    }

    @Test
    fun decode_bad_input_is_null_not_crash() {
        assertEquals(null, OGTapRipple.decodeSpecOrNull("not json at all"))
    }

    @Test
    fun sanitized_clamps_ring_count() {
        assertEquals(1, OGTapRippleSpec(ringCount = 0).sanitized().ringCount)
        assertEquals(4, OGTapRippleSpec(ringCount = 99).sanitized().ringCount)
    }

    @Test
    fun duration_increases_with_lower_lambda() {
        val slow = OGTapRippleSpec(decayLambda = 1f).durationMs()
        val fast = OGTapRippleSpec(decayLambda = 5f).durationMs()
        assertTrue(slow > fast, "lower lambda should produce longer duration: slow=$slow fast=$fast")
    }

    @Test
    fun state_spawn_and_cull() {
        val state = OGTapRippleState()
        val spec = OGTapRipple.FINGER
        state.spawn(0.5f, 0.5f, nowMs = 0L)
        assertEquals(1, state.events.size)

        // Cull well past the duration — event should be removed
        val farFuture = (spec.durationMs() * 10).toLong()
        state.cull(farFuture, spec)
        assertEquals(0, state.events.size)
    }

    @Test
    fun state_caps_at_32_events() {
        val state = OGTapRippleState()
        repeat(40) { state.spawn(0.5f, 0.5f, nowMs = it.toLong()) }
        assertTrue(state.events.size <= 32)
    }

    @Test
    fun spawn_clamps_position_to_unit_range() {
        val state = OGTapRippleState()
        state.spawn(-0.5f, 1.5f, nowMs = 0L)
        val event = state.events.first()
        assertEquals(0f, event.cx)
        assertEquals(1f, event.cy)
    }
}
