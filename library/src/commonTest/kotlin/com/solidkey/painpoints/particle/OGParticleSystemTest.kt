package com.solidkey.painpoints.particle

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Covers the pure particle simulation ([OGParticleSystem]), its emission/lifetime/physics and the codec. */
class OGParticleSystemTest {

    @Test
    fun wind_pushesParticlesSideways_whileNoWindLeavesXUntouched() {
        // A single particle launched straight DOWN with no horizontal motion/gravity.
        fun spec(wind: Float, amp: Float) = OGParticleSpec(
            burst = 1, emissionRate = 0f, maxParticles = 1, lifetimeMs = 100_000f, lifetimeJitter = 0f,
            x = 0.5f, y = 0.1f, spawnRadius = 0f, angleDeg = 90f, spreadDeg = 0f, speed = 0.1f, speedJitter = 0f,
            gravityX = 0f, gravityY = 0f, drag = 0f, wind = wind, windAmplitude = amp, seed = 1,
        )
        // No wind → x never moves (byte-identical to the old integrator).
        val calm = spec(0f, 0f).toSystem()
        repeat(60) { calm.update(16f) }
        assertEquals(0.5f, calm.x[0], 1e-4f)

        // Steady rightward wind → x drifts right.
        val windy = spec(0.5f, 0f).toSystem()
        repeat(60) { windy.update(16f) }
        assertTrue(windy.x[0] > 0.5f, "steady wind should push x right, was ${windy.x[0]}")

        // Turbulent gusts alone (no prevailing wind) → x is perturbed off-centre.
        val gusty = spec(0f, 0.6f).toSystem()
        repeat(60) { gusty.update(16f) }
        assertTrue(abs(gusty.x[0] - 0.5f) > 1e-3f, "gusts should perturb x, was ${gusty.x[0]}")
    }

    @Test
    fun burst_spawnsExactlyBurstCount_onFirstUpdate() {
        val sys = OGParticleSpec(burst = 10, emissionRate = 0f, maxParticles = 100, lifetimeMs = 10_000f).toSystem()
        sys.update(16f)
        assertEquals(10, sys.count)
        sys.update(16f) // burst is one-shot — no more spawns
        assertEquals(10, sys.count)
    }

    @Test
    fun codeBurst_spawnsAtTheGivenPoint_andIsDrawableAtOnce() {
        val sys = OGParticleSpec(emissionRate = 0f, speed = 0f, lifetimeMs = 500f, lifetimeJitter = 0f, startSize = 0.05f, seed = 3).toSystem()
        sys.update(16f)
        assertTrue(sys.isSettled, "no emission and no burst: nothing to run")
        sys.burst(10, x = 0.2f, y = 0.8f)
        assertEquals(10, sys.count)
        assertTrue(!sys.isSettled)
        for (i in 0 until sys.count) {
            assertEquals(0.2f, sys.x[i], 1e-6f); assertEquals(0.8f, sys.y[i], 1e-6f)
            assertTrue(sys.size[i] > 0f, "outputs are filled before the next update")
        }
        repeat(40) { sys.update(16f) }
        assertEquals(0, sys.count)
        assertTrue(sys.isSettled, "settles again once the burst has died")
    }

    @Test
    fun steadyEmitter_neverSettles_andOneShotSettlesAfterItDies() {
        val steady = OGParticleSpec(emissionRate = 30f).toSystem()
        repeat(10) { steady.update(16f) }
        assertTrue(!steady.isSettled)
        val oneShot = OGParticleSpec(emissionRate = 0f, burst = 5, lifetimeMs = 100f, lifetimeJitter = 0f).toSystem()
        assertTrue(!oneShot.isSettled, "the opening burst has not fired yet")
        oneShot.update(16f)
        assertTrue(!oneShot.isSettled)
        repeat(10) { oneShot.update(16f) }
        assertTrue(oneShot.isSettled)
    }

    @Test
    fun maxParticles_capsTheBurst() {
        val sys = OGParticleSpec(burst = 1000, emissionRate = 0f, maxParticles = 50, lifetimeMs = 10_000f).toSystem()
        sys.update(16f)
        assertEquals(50, sys.count)
    }

    @Test
    fun continuousEmission_spawnsAtTheGivenRate() {
        val sys = OGParticleSpec(burst = 0, emissionRate = 100f, maxParticles = 1000, lifetimeMs = 100_000f).toSystem()
        sys.update(100f) // 0.1s * 100/s = 10 particles
        assertEquals(10, sys.count)
    }

    @Test
    fun particlesDieAfterTheirLifetime() {
        val sys = OGParticleSpec(
            burst = 5, emissionRate = 0f, maxParticles = 100, lifetimeMs = 100f, lifetimeJitter = 0f,
        ).toSystem()
        sys.update(10f)
        assertEquals(5, sys.count)
        sys.update(200f) // every particle is now older than 100ms
        assertEquals(0, sys.count)
    }

    @Test
    fun simulation_isDeterministicFromSeed() {
        val spec = OGParticleSpec(burst = 20, emissionRate = 30f, maxParticles = 500, seed = 42)
        val a = spec.toSystem()
        val b = spec.toSystem()
        repeat(5) { a.update(16f); b.update(16f) }
        assertEquals(a.count, b.count)
        for (i in 0 until a.count) {
            assertEquals(a.x[i], b.x[i], "x[$i]")
            assertEquals(a.y[i], b.y[i], "y[$i]")
        }
    }

    @Test
    fun gravityPullsParticlesDownOverTime() {
        val sys = OGParticleSpec(
            burst = 1, emissionRate = 0f, maxParticles = 10, speed = 0f, spreadDeg = 0f,
            gravityY = 1f, lifetimeMs = 100_000f, lifetimeJitter = 0f,
        ).toSystem()
        sys.update(16f)              // spawn at y = 0.5 with zero initial velocity
        val y0 = sys.y[0]
        repeat(10) { sys.update(100f) }
        assertTrue(sys.y[0] > y0, "gravity should increase y (downward): ${sys.y[0]} !> $y0")
    }

    @Test
    fun reset_clearsAndRearmsTheBurst() {
        val sys = OGParticleSpec(burst = 8, emissionRate = 0f, maxParticles = 100, lifetimeMs = 10_000f).toSystem()
        sys.update(16f)
        assertEquals(8, sys.count)
        sys.reset()
        assertEquals(0, sys.count)
        sys.update(16f)
        assertEquals(8, sys.count) // burst fires again after reset
    }

    @Test
    fun birthColour_reflectsStartColourAndAlpha() {
        val sys = OGParticleSpec(
            burst = 1, emissionRate = 0f, maxParticles = 10,
            startColor = "#FF0000", startAlpha = 1f, endAlpha = 0f,
            lifetimeMs = 100_000f, lifetimeJitter = 0f,
        ).toSystem()
        sys.update(16f) // age ≈ 0 → colour ≈ start
        val argb = sys.argb[0]
        assertEquals(0xFF, (argb ushr 24) and 0xFF, "alpha") // opaque at birth
        assertTrue(((argb ushr 16) and 0xFF) > 250, "red channel high")
        assertTrue(((argb ushr 8) and 0xFF) < 5, "green channel ~0")
    }

    @Test
    fun codec_roundTrips_presetsDecode_andToleratesGarbage() {
        val spec = OGParticleSpec(name = "x", burst = 30, shape = "star", startColor = "#00FF00")
        assertEquals(spec, OGParticles.decodeSpec(OGParticles.encode(spec)))
        assertEquals(OGParticles.CONFETTI, OGParticles.preset("Confetti")) // case-insensitive lookup
        assertNull(OGParticles.decodeSpecOrNull("not a spec"))
        // tolerant of markdown fences
        val fenced = "```json\n{\"burst\":5,\"emissionRate\":0}\n```"
        val sys = OGParticles.decodeOrNull(fenced)!!
        sys.update(16f)
        assertEquals(5, sys.count)
    }

    @Test
    fun bubblesPreset_existsAndRisesBuoyantly() {
        val spec = OGParticles.preset("bubbles")
        assertNotNull(spec)
        assertEquals(OGParticles.BUBBLES, OGParticles.preset("BUBBLES")) // case-insensitive
        assertTrue(spec.gravityY < 0f, "bubbles are buoyant (negative gravity)")
        assertEquals(16, OGParticles.presets.size)
    }

    @Test
    fun confettiPreset_runsAndFillsToItsBurst() {
        val sys = OGParticles.CONFETTI.toSystem()
        sys.update(16f)
        assertEquals(150, sys.count)
        assertTrue(sys.shape == OGParticleShape.SQUARE)
    }

    // ── render knobs: colour ramp / blend / glow / stretch ───────────────────────────────────────

    private fun one(f: OGParticleSpec.() -> OGParticleSpec = { this }) = OGParticleSpec(
        burst = 1, emissionRate = 0f, maxParticles = 1, lifetimeMs = 1000f, lifetimeJitter = 0f,
        startAlpha = 1f, endAlpha = 1f, seed = 1,
    ).f()

    @Test
    fun twoColourFade_isUnchanged_byTheRampRewrite() {
        // start #FF0000 → end #0000FF at half life = (128, 0, 128) — the old two-colour lerp.
        val sys = one { copy(startColor = "#FF0000", endColor = "#0000FF") }.toSystem()
        sys.update(0f)
        sys.update(500f)
        assertEquals(0xFF800080.toInt(), sys.argb[0])
        assertEquals(0.5f, sys.life01[0], 1e-4f)
    }

    @Test
    fun colorRamp_hitsEachStop_andOverridesStartEnd() {
        val sys = one { copy(startColor = "#000000", colorRamp = listOf("#FF0000", "#00FF00", "#0000FF")) }.toSystem()
        assertEquals(0xFFFF0000.toInt(), sys.rgbAt(0f))
        assertEquals(0xFF00FF00.toInt(), sys.rgbAt(0.5f))
        assertEquals(0xFF0000FF.toInt(), sys.rgbAt(1f))
        sys.update(0f)
        assertEquals(0xFFFF0000.toInt(), sys.argb[0]) // ramp wins over startColor
    }

    @Test
    fun colorRamp_withASingleColour_fallsBackToStartEnd() {
        val sys = one { copy(startColor = "#FF0000", endColor = "#0000FF", colorRamp = listOf("#00FF00")) }.toSystem()
        assertEquals(0xFFFF0000.toInt(), sys.rgbAt(0f))
        assertEquals(0xFF0000FF.toInt(), sys.rgbAt(1f))
    }

    @Test
    fun renderKnobs_defaultOff_clampAndRoundTripThroughCodec() {
        val plain = OGParticleSpec().toSystem()
        assertEquals(com.solidkey.painpoints.look.OGBlendMode.NORMAL, plain.blend)
        assertEquals(0f, plain.glow)
        assertEquals(0f, plain.stretch)
        val wild = OGParticleSpec(glow = 3f, stretch = -1f).toSystem()
        assertEquals(1f, wild.glow)
        assertEquals(0f, wild.stretch)
        val decoded = OGParticles.decodeSpec("""{"blend":"plus","glow":0.7,"stretch":0.05,"colorRamp":["#FFF","#F00"]}""")
        assertEquals(com.solidkey.painpoints.look.OGBlendMode.PLUS, decoded.blend)
        assertEquals(decoded, OGParticles.decodeSpec(OGParticles.encode(decoded)))
    }

    @Test
    fun velocity_isExposedForStreaks() {
        val sys = OGParticleSpec(
            burst = 1, emissionRate = 0f, maxParticles = 1, angleDeg = 0f, spreadDeg = 0f,
            speed = 0.3f, speedJitter = 0f, lifetimeMs = 10_000f, seed = 2,
        ).toSystem()
        sys.update(16f)
        assertEquals(0.3f, sys.vx[0], 1e-4f)
        assertEquals(0f, sys.vy[0], 1e-4f)
    }
}
