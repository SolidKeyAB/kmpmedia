package com.solidkey.painpoints.icon

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class OGInkGlyphTest {

    @Test
    fun standardGlyphs_stayInsideTheUnitBox() {
        for ((name, glyph) in OGInkGlyph.standard) {
            assertTrue(glyph.strokes.isNotEmpty(), name)
            for (s in glyph.strokes) for (p in s.points) {
                assertTrue(p.x in 0f..1f && p.y in 0f..1f, "$name point $p outside the unit box")
            }
        }
    }

    @Test
    fun inked_isDeterministicPerSeed_andDiffersAcrossSeeds() {
        val a = OGInkGlyph.Chat.inked(96f, 96f, seed = 4)
        assertEquals(a, OGInkGlyph.Chat.inked(96f, 96f, seed = 4))
        assertNotEquals(a, OGInkGlyph.Chat.inked(96f, 96f, seed = 5))
    }

    @Test
    fun inked_zeroRoughness_isTheScaledGeometry() {
        val clean = OGInkGlyph.Close.inked(48f, 48f, roughness = 0f)
        assertEquals(OGInkGlyph.Close.strokes.size, clean.size)
        val first = clean[0].points
        assertEquals(2, first.size)
        assertEquals(12f, first[0].x, 1e-4f) // 6/24 * 48
        assertEquals(36f, first[1].y, 1e-4f) // 18/24 * 48
    }

    @Test
    fun inked_openStrokeKeepsLooseEnds() {
        val size = 48f
        val amp = OGInkGlyph.DEFAULT_ROUGHNESS * size
        val shaft = OGInkGlyph.Back.inked(size, size, seed = 1)[0]
        assertTrue(!shaft.closed)
        // The shaft runs (19,12) -> (5,12) on the 24 grid: its ends stay within the wobble of those
        // points, so there is no closing edge folding back to the start.
        assertTrue(abs(shaft.points.first().x - 38f) <= amp && abs(shaft.points.last().x - 10f) <= amp)
        // Split by length: a 28px shaft at ~4.8px spacing gets several in-between points.
        assertTrue(shaft.points.size >= 5)
    }

    @Test
    fun inked_splitsByLength_soShortArcEdgesAreNotOverSubdivided() {
        // The info ring has 12 edges of ~4.4 grid units; long bars get more pieces per edge than it.
        val size = 240f
        val ring = OGInkGlyph.Info.inked(size, size, seed = 1)[0]
        assertTrue(ring.closed)
        assertEquals(12 * 2, ring.points.size) // detail 1 per edge
        val bar = OGInkGlyph.Menu.inked(size, size, seed = 1)[0]
        assertTrue(bar.points.size > 4)
    }

    @Test
    fun inked_offsetsNeverExceedTheAmplitude() {
        val clean = OGInkGlyph.Close.inked(100f, 100f, roughness = 0f)
        val rough = OGInkGlyph.Close.inked(100f, 100f, roughness = 0.05f, seed = 2)
        val c = clean[0].points[0]
        val r = rough[0].points[0]
        assertTrue(abs(c.x - r.x) <= 5f && abs(c.y - r.y) <= 5f)
    }

    @Test
    fun inked_tinyMarksStayClean() {
        val dot = OGInkGlyph.Info.inked(96f, 96f, seed = 3)[2]
        val clean = OGInkGlyph.Info.inked(96f, 96f, roughness = 0f)[2]
        assertEquals(clean, dot)
    }

    @Test
    fun speakerStates_areDistinctGlyphs() {
        val set = setOf(OGInkGlyph.Speaker, OGInkGlyph.SpeakerOff, OGInkGlyph.SpeakerMuted)
        assertEquals(3, set.size)
    }
}
