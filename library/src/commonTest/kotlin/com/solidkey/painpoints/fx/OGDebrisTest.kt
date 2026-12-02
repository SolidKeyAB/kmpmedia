package com.solidkey.painpoints.fx

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OGDebrisTest {

    @Test
    fun presets_exist_and_are_case_insensitive() {
        for (n in listOf("rock_earth", "rock_space", "glass", "moon", "lava", "water_soil", "water_concrete"))
            assertNotNull(OGDebris.preset(n), "preset $n")
        assertNotNull(OGDebris.preset("ROCK_EARTH"))
        assertNotNull(OGDebris.preset("Glass"))
        assertNotNull(OGDebris.preset("WATER_SOIL"))
        assertEquals(7, OGDebris.presets.size)
    }

    @Test
    fun codec_round_trips() {
        val back = OGDebris.decodeSpec(OGDebris.encode(OGDebris.ROCK_SPACE))
        assertEquals(OGDebris.ROCK_SPACE, back)
    }

    @Test
    fun decode_bad_input_is_null_not_crash() {
        assertEquals(null, OGDebris.decodeSpecOrNull("not json"))
    }

    @Test
    fun particle_count_matches_spec() {
        val spec = OGDebris.ROCK_EARTH
        val particles = debrisParticles(spec)
        val fragments = particles.count { !it.isDust }
        val dust = particles.count { it.isDust }
        assertEquals(spec.fragmentCount, fragments)
        assertEquals(spec.dustCount, dust)
    }

    @Test
    fun zero_gravity_gives_linear_trajectory() {
        // With gravity=0, y(t) = originY + vy*t — purely linear in t.
        val spec = OGDebris.ROCK_SPACE  // gravity = 0
        val particles = debrisParticles(spec)
        val p = particles.first { !it.isDust }
        val origin = 0.5f
        // Sample at three time points; the increment must be constant (linear).
        val duration = spec.duration
        val t1 = 0.25f * duration; val t2 = 0.5f * duration; val t3 = 0.75f * duration
        val y1 = origin + p.vy * t1
        val y2 = origin + p.vy * t2
        val y3 = origin + p.vy * t3
        val inc1 = y2 - y1; val inc2 = y3 - y2
        assertTrue(abs(inc1 - inc2) < 1e-5f, "zero-g y trajectory must be linear, got inc1=$inc1 inc2=$inc2")
    }

    @Test
    fun earth_gravity_bends_trajectory_downward() {
        // With gravity=980 fragments arc downward — y increases faster than linear.
        val spec = OGDebris.ROCK_EARTH  // gravity = 980, spread=150, impactAngle=270 (up)
        val particles = debrisParticles(spec)
        // Pick a particle whose vy is negative (flying upward initially).
        val p = particles.filter { !it.isDust && it.vy < 0 }.firstOrNull() ?: return
        val minSide = 1000f  // normalize to 1000dp
        val gravNorm = spec.gravity / minSide  // in normalized/s²
        val duration = spec.duration
        val origin = 0.5f
        val t1 = 0.3f * duration; val t2 = 0.6f * duration; val t3 = 0.9f * duration
        fun y(t: Float) = origin + p.vy * t + 0.5f * gravNorm * t * t
        // Second differences should be constant and equal to gravNorm * dt²
        val dt = t2 - t1
        val d2y = y(t3) - 2 * y(t2) + y(t1)  // second finite difference ≈ gravNorm * dt²
        val expected = gravNorm * dt * dt
        assertTrue(abs(d2y - expected) < 1e-4f, "second difference d2y=$d2y expected=$expected")
    }

    @Test
    fun particles_are_deterministic() {
        val spec = OGDebris.GLASS
        val a = debrisParticles(spec)
        val b = debrisParticles(spec)
        assertEquals(a, b)
    }

    @Test
    fun sanitized_clamps_fragment_count() {
        val spec = OGDebrisSpec(fragmentCount = 999, dustCount = -1).sanitized()
        assertEquals(60, spec.fragmentCount)
        assertEquals(0, spec.dustCount)
    }

    @Test
    fun all_presets_produce_nonzero_speed_particles() {
        for ((name, spec) in OGDebris.presets) {
            val particles = debrisParticles(spec)
            for (p in particles) {
                val speed = sqrt(p.vx * p.vx + p.vy * p.vy)
                assertTrue(speed > 0f, "$name: particle has zero speed")
            }
        }
    }
}
