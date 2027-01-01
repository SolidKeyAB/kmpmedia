package com.solidkey.painpoints.control

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OGControlRoundTest {

    @Test
    fun round_isASquareFaceWithHalfCorners_andKeepsTheRest() {
        val base = OGControlSpec(depth = 4f, pressEffect = "tactile", outline = OGControlOutline(width = 3f))
        val r = base.round()
        assertEquals(44f, r.width)
        assertEquals(44f, r.height)
        assertEquals(22f, r.cornerRadius)
        assertEquals(base.copy(width = 44f, height = 44f, cornerRadius = 22f), r)
    }

    @Test
    fun round_customDiameter() {
        val r = OGControlSpec().round(56f)
        assertEquals(56f, r.width)
        assertEquals(28f, r.cornerRadius)
    }

    @Test
    fun width_defaultsToNull_andRoundTripsInTheCodec() {
        assertNull(OGControlSpec().width)
        val r = OGControlSpec().round(48f)
        assertEquals(r, OGControls.decodeSpec(OGControls.encode(r)))
    }

    @Test
    fun roundOutline_staysOnTheCircle() {
        // No roughness: every outline point sits on the inset circle.
        val d = 100f
        val inset = 4f
        val pts = ogControlOutline(d, d, d / 2f, inset, amplitude = 0f, detail = 1, seed = 0)
        val rad = d / 2f - inset
        for (p in pts) {
            val dist = kotlin.math.hypot(p.x - d / 2f, p.y - d / 2f)
            assertEquals(rad, dist, 0.01f)
        }
    }
}
