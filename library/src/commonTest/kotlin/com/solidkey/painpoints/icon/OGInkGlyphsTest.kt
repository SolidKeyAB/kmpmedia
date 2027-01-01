package com.solidkey.painpoints.icon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OGInkGlyphsTest {
    @Test
    fun standardGlyphs_roundTripOnTheGrid() {
        for ((name, glyph) in OGInkGlyph.standard) {
            val back = OGInkGlyphs.decodeGlyph(OGInkGlyphs.encode(glyph))
            assertEquals(glyph.strokes.size, back.strokes.size, name)
            for ((a, b) in glyph.strokes.zip(back.strokes)) {
                assertEquals(a.closed, b.closed, name)
                for ((p, q) in a.points.zip(b.points)) {
                    assertTrue(kotlin.math.abs(p.x - q.x) < 1e-3f && kotlin.math.abs(p.y - q.y) < 1e-3f, name)
                }
            }
        }
    }

    @Test
    fun promptExamplesDecode_andInputIsSanitised() {
        val back = OGInkGlyphs.decodeGlyph("""{"strokes":[{"points":[[19,12],[5,12]]},{"points":[[11,6],[5,12],[11,18]]}]}""")
        assertEquals(OGInkGlyph.Back, back)
        // Out-of-grid points clamp; 1-point strokes drop.
        val g = OGInkGlyphs.decodeGlyph("""Sure: {"strokes":[{"points":[[30,-4],[12,12]]},{"points":[[1,1]]}]}""")
        assertEquals(1, g.strokes.size)
        assertEquals(1f, g.strokes[0].points[0].x)
        assertEquals(0f, g.strokes[0].points[0].y)
    }

    @Test
    fun emptyOrMalformed_fails() {
        assertFailsWith<IllegalArgumentException> { OGInkGlyphs.decodeGlyph("""{"strokes":[]}""") }
        assertNull(OGInkGlyphs.decodeGlyphOrNull("not json"))
        assertTrue(OGInkGlyphs.glyphPrompt("a trophy").endsWith("Task: a trophy"))
    }
}
