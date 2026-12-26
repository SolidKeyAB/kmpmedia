package com.solidkey.painpoints.particle

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Covers [OGParticleColumn]: orbit period, capture onto the funnel wall, far-side depth cue, stability, codec. */
class OGParticleColumnTest {

    /** One long-lived particle, no gravity/drag/turbulence, placed by [OGParticleSystem.burst]. */
    private fun single(column: OGParticleColumn, speed: Float = 0f, angleDeg: Float = 0f) = OGParticleSpec(
        burst = 0, emissionRate = 0f, maxParticles = 1, lifetimeMs = 1_000_000f, lifetimeJitter = 0f,
        spawnRadius = 0f, angleDeg = angleDeg, spreadDeg = 0f, speed = speed, speedJitter = 0f,
        startSize = 0.04f, endSize = 0.04f, sizeJitter = 0f, startAlpha = 1f, endAlpha = 1f,
        column = column, seed = 5,
    ).toSystem()

    /** Constant-radius column so the wall is the same at every height. */
    private fun tube(radius: Float, swirl: Float, inflow: Float, depth: Float = 0.5f) = OGParticleColumn(
        axisX = 0.5f, topY = 0f, bottomY = 1f, topRadius = radius, bottomRadius = radius,
        swirl = swirl, inflow = inflow, depth = depth,
    )

    private fun amplitude(sys: OGParticleSystem, swirl: Float): Float {
        val w = (abs(swirl) * 2f * PI).toFloat()
        val dx = sys.x[0] - 0.5f
        val vw = sys.vx[0] / w
        return sqrt(dx * dx + vw * vw)
    }

    @Test
    fun withoutInflow_aParticleOrbitsAtTheSwirlRate() {
        val sys = single(tube(radius = 0.1f, swirl = 1f, inflow = 0f))
        sys.burst(1, x = 0.6f, y = 0.5f)
        var crossings = 0
        var firstAt = -1
        var lastAt = -1
        var prev = sys.x[0] - 0.5f
        for (step in 1..3000) { // 3 s at 1 ms
            sys.update(1f)
            val now = sys.x[0] - 0.5f
            if ((prev > 0f) != (now > 0f)) {
                crossings++
                if (firstAt < 0) firstAt = step
                lastAt = step
            }
            prev = now
        }
        // 1 rev/s → the side view crosses the axis twice per second.
        assertEquals(6, crossings)
        val halfPeriodMs = (lastAt - firstAt) / (crossings - 1).toFloat()
        assertEquals(500f, halfPeriodMs, 5f)
    }

    @Test
    fun inflow_capturesParticlesOntoTheFunnelWall_fromOutsideAndInside() {
        for (startDx in floatArrayOf(0.3f, 0.02f)) { // 3R outside, 0.2R inside
            val sys = single(tube(radius = 0.1f, swirl = 0.8f, inflow = 2f))
            sys.burst(1, x = 0.5f + startDx, y = 0.5f)
            repeat(3000) { sys.update(1f) } // 3 s
            val a = amplitude(sys, 0.8f)
            assertTrue(abs(a - 0.1f) < 0.01f, "start dx=$startDx should settle on R=0.1, amplitude was $a")
        }
    }

    @Test
    fun farSideParticlesShrinkAndDim_andTheSwirlSignFlipsWhichSideIsFar() {
        // On the axis moving right: for +swirl that is the far side of the orbit, for −swirl the near side.
        fun alphaAndSize(swirl: Float): Pair<Int, Float> {
            val sys = single(tube(radius = 0.1f, swirl = swirl, inflow = 0f, depth = 1f), speed = 0.3f, angleDeg = 0f)
            sys.burst(1, x = 0.5f, y = 0.5f)
            return (sys.argb[0] ushr 24) to sys.size[0]
        }
        val (farA, farS) = alphaAndSize(0.8f)
        val (nearA, nearS) = alphaAndSize(-0.8f)
        assertEquals(255, nearA, "near side is fully opaque")
        assertEquals(0.04f, nearS, 1e-6f)
        assertEquals(0, farA, "depth=1 fades the far side out")
        assertEquals(0.02f, farS, 1e-6f, "and shrinks it to half")
    }

    @Test
    fun depthZero_leavesSizeAndColourExactlyAsWithoutAColumn() {
        fun spec(column: OGParticleColumn?) = OGParticleSpec(
            emissionRate = 40f, maxParticles = 50, spawnRadius = 0.05f, startAlpha = 1f, endAlpha = 0f,
            startSize = 0.05f, endSize = 0.01f, column = column, seed = 9,
        ).toSystem()
        val plain = spec(null)
        val flat = spec(tube(radius = 0.1f, swirl = 1f, inflow = 2f, depth = 0f))
        repeat(90) { plain.update(16f); flat.update(16f) }
        assertEquals(plain.count, flat.count)
        assertContentEquals(plain.size.copyOf(plain.count), flat.size.copyOf(flat.count))
        assertContentEquals(plain.argb.copyOf(plain.count), flat.argb.copyOf(flat.count))
    }

    @Test
    fun staysFiniteAndBounded_atTheLargestFrameStepAndFastestSwirl() {
        val spec = OGParticleSpec(
            emissionRate = 60f, maxParticles = 120, lifetimeMs = 1_000_000f, spawnRadius = 0.2f, speed = 0.8f,
            turbulenceStrength = 0.9f, column = OGParticleColumn(swirl = 99f, inflow = 99f), seed = 2,
        )
        val sys = spec.toSystem()
        repeat(1000) { sys.update(64f) }
        for (i in 0 until sys.count) {
            assertFalse(sys.x[i].isNaN() || sys.vx[i].isNaN(), "particle $i went NaN")
            assertTrue(abs(sys.x[i] - 0.5f) < 1f, "particle $i escaped the column: x=${sys.x[i]}")
        }
    }

    @Test
    fun sameSeed_runsFrameIdentically() {
        val spec = OGParticleSpec(emissionRate = 50f, spawnRadius = 0.1f, gravityY = -0.1f, column = OGParticleColumn(), seed = 4)
        val a = spec.toSystem()
        val b = spec.toSystem()
        repeat(600) { a.update(16f); b.update(16f) }
        assertContentEquals(a.x.copyOf(a.count), b.x.copyOf(b.count))
        assertContentEquals(a.argb.copyOf(a.count), b.argb.copyOf(b.count))
    }

    @Test
    fun codec_omitsAnUnsetColumn_andDecodesOne() {
        assertFalse("column" in OGParticles.encode(OGParticleSpec()))
        val spec = OGParticles.decodeSpec("""{"name":"devil","column":{"axisX":0.3,"swirl":-1.2}}""")
        val column = assertNotNull(spec.column)
        assertEquals(0.3f, column.axisX)
        assertEquals(-1.2f, column.swirl)
    }
}
