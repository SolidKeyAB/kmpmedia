package com.solidkey.painpoints.fx

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The idle / settle gates that let the fx views stop their frame loops when nothing changes. */
class OGFxIdleTest {

    private val inf = Float.POSITIVE_INFINITY

    // ── Lightning ──────────────────────────────────────────────────────────────────────────────

    @Test
    fun lightning_animatesThroughStrikeAndDecay_sleepsThroughTheGap() {
        val s = OGLightningSpec(strikeMs = 90f, decayMs = 230f, gapMs = 420f, loop = true) // cycle 740
        assertEquals(0f, lightningIdleMsAt(s, 50f))
        assertEquals(0f, lightningIdleMsAt(s, 300f))
        assertEquals(740f - 400f, lightningIdleMsAt(s, 400f), 1e-3f)       // dark: until the next strike
        assertEquals(740f - 500f, lightningIdleMsAt(s, 740f + 500f), 1e-2f) // same in a later cycle
        // The gap really is dark, so sleeping through it skips only identical (empty) frames.
        assertEquals(0f, lightningStrikeAt(s, 400f).alpha)
        assertEquals(0f, lightningStrikeAt(s, 739f).alpha)
    }

    @Test
    fun lightning_oneShotEndsAfterItsDecay() {
        val s = OGLightningSpec(strikeMs = 90f, decayMs = 230f, gapMs = 420f, loop = false)
        assertEquals(0f, lightningIdleMsAt(s, 200f))
        assertEquals(inf, lightningIdleMsAt(s, 321f))
        assertEquals(0f, lightningStrikeAt(s, 321f).alpha)
        assertEquals(0f, lightningStrikeAt(s, 99_999f).alpha)
        // A zero-length cycle is a constant bolt: nothing to animate.
        assertEquals(inf, lightningIdleMsAt(OGLightningSpec(strikeMs = 0f, decayMs = 0f, gapMs = 0f), 0f))
    }

    // ── Slash ──────────────────────────────────────────────────────────────────────────────────

    @Test
    fun slash_oneShotEndsOnceFadedOut_loopingNeverDoes() {
        val once = OGSlashSpec(revealMs = 100f, holdMs = 100f, fadeMs = 100f, loop = false)
        assertEquals(0f, slashIdleMsAt(once, 250f))
        assertEquals(inf, slashIdleMsAt(once, 300f))
        assertEquals(0f, slashFrameAt(once, 300f).alpha)
        assertEquals(0f, slashIdleMsAt(once.copy(loop = true), 5_000f))
        // No fade: the held ribbon stays alive (it keeps flowing), so the clock must keep running.
        assertEquals(0f, slashIdleMsAt(once.copy(fadeMs = 0f), 5_000f))
    }

    // ── Fluid stream ───────────────────────────────────────────────────────────────────────────

    @Test
    fun fluidStream_oneShotEndsAtItsDuration() {
        val s = OGFluidStreamSpec(durationMs = 800f, loop = false)
        assertEquals(0f, s.idleMsAt(400f))
        assertEquals(inf, s.idleMsAt(800f))
        assertEquals(0f, s.copy(loop = true).idleMsAt(5_000f))
        assertEquals(inf, s.copy(durationMs = 0f, loop = true).idleMsAt(0f))
    }

    // ── Ripples: the settle signal ─────────────────────────────────────────────────────────────

    @Test
    fun tapRipple_spawnBumpsTheWakeCounter_cullEmptiesTheState() {
        val state = OGTapRippleState()
        val spec = OGTapRippleSpec().sanitized()
        assertTrue(state.events.isEmpty())
        state.spawn(0.5f, 0.5f, nowMs = 1_000L)
        assertEquals(1, state.spawns)
        assertEquals(1, state.events.size)
        state.cull(nowMs = 1_000L + 60_000L, spec)
        assertTrue(state.events.isEmpty(), "settled once every tap has faded")
    }

    @Test
    fun ripple_spawnBumpsTheWakeCounter_cullEmptiesTheState() {
        val state = OGRippleState()
        val spec = OGRippleSpec().sanitized()
        state.spawn(0.2f, 0.8f, nowMs = 0L)
        state.spawn(0.3f, 0.1f, nowMs = 10L)
        assertEquals(2, state.spawns)
        state.cull(nowMs = 10L + 600_000L, spec)
        assertTrue(state.events.isEmpty())
    }
}
