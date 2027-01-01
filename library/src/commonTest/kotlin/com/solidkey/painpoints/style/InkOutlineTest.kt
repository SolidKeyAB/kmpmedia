package com.solidkey.painpoints.style

import com.solidkey.painpoints.shape.OGPoint
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class InkOutlineTest {
    private val square = listOf(OGPoint(0f, 0f), OGPoint(100f, 0f), OGPoint(100f, 100f), OGPoint(0f, 100f))

    @Test
    fun zeroAmplitude_returnsTheInput() {
        assertSame(square, inkOutline(square, closed = true, amplitude = 0f, wavelength = 10f, seed = 1))
    }

    @Test
    fun resamplesByLength_andStaysWithinTheAmplitude() {
        val out = inkOutline(square, closed = true, amplitude = 2f, wavelength = 20f, seed = 1)
        assertEquals(400 / 5, out.size) // a point every wavelength/4 = 5 units of the 400 perimeter
        // Each point is within 2 units of the square's edge.
        for (p in out) {
            val dEdge = minOf(abs(p.x), abs(p.x - 100f), abs(p.y), abs(p.y - 100f))
            assertTrue(dEdge <= 2f + 1e-3f, "$p")
        }
    }

    @Test
    fun neighbouringOffsetsAreSmooth_notZigzag() {
        val out = inkOutline(square, closed = true, amplitude = 4f, wavelength = 40f, seed = 2)
        // Points sit a quarter wavelength apart on a smoothstep-interpolated noise, so neighbours differ
        // by at most 2 * 1.5 * 0.25 = 0.75 of the amplitude (independent per-vertex jitter: up to 2x).
        val top = out.take(10) // 100 units of top edge at a 10-unit step
        for (i in 1 until top.size) assertTrue(abs(top[i].y - top[i - 1].y) <= 0.75f * 4f + 1e-3f)
    }

    @Test
    fun openStroke_keepsItsEndPoint_andSeedsDiffer() {
        val line = listOf(OGPoint(0f, 0f), OGPoint(50f, 0f))
        val a = inkOutline(line, closed = false, amplitude = 1f, wavelength = 10f, seed = 3)
        assertTrue(abs(a.last().x - 50f) <= 1f)
        assertNotEquals(a, inkOutline(line, closed = false, amplitude = 1f, wavelength = 10f, seed = 4))
    }
}
