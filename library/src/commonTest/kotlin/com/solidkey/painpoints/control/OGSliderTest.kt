package com.solidkey.painpoints.control

import kotlin.test.Test
import kotlin.test.assertEquals

class OGSliderTest {
    @Test
    fun fraction_mapsAndClamps() {
        assertEquals(0.25f, ogSliderFraction(1.5f, 1f..3f), 1e-5f)
        assertEquals(0f, ogSliderFraction(-4f, 0f..1f))
        assertEquals(1f, ogSliderFraction(9f, 0f..1f))
        assertEquals(0f, ogSliderFraction(1f, 2f..2f))
    }

    @Test
    fun snap_continuousOnlyClamps() {
        assertEquals(0.37f, ogSliderSnap(0.37f, 0f..1f, 0), 1e-6f)
        assertEquals(1f, ogSliderSnap(1.2f, 0f..1f, 0))
    }

    @Test
    fun snap_stepsAreBetweenTheEnds() {
        // 3 steps = 5 values: 0, 0.25, 0.5, 0.75, 1 (as in Material).
        assertEquals(0.25f, ogSliderSnap(0.3f, 0f..1f, 3), 1e-6f)
        assertEquals(0.75f, ogSliderSnap(0.7f, 0f..1f, 3), 1e-6f)
        assertEquals(3f, ogSliderSnap(2.9f, 1f..3f, 1), 1e-6f)
        assertEquals(2f, ogSliderSnap(2.2f, 1f..3f, 1), 1e-6f)
    }
}

class OGSliderSpecTest {
    @Test
    fun presets_roundTripThroughTheCodec() {
        for ((name, spec) in OGSliders.presets) {
            kotlin.test.assertEquals(spec, OGSliders.decodeSpec(OGSliders.encode(spec)), name)
        }
    }

    @Test
    fun codec_isLenient_andTheDefaultsAreTheInkLook() {
        val spec = OGSliders.decodeSpec("Here you go:\n```json\n{\"thumb\":{\"shape\":\"diamond\"},\"mystery\":1,\"ink\":null}\n```")
        kotlin.test.assertEquals("diamond", spec.thumb.shape)
        kotlin.test.assertEquals(null, spec.ink)
        kotlin.test.assertEquals(OGSliders.preset("ink"), OGSliderSpec())
        kotlin.test.assertEquals(null, OGSliders.decodeSpecOrNull("not json"))
    }

    @Test
    fun prompt_examplesAndFillFormatDecode() {
        // The formats the prompt teaches a model must decode.
        val spec = OGSliders.decodeSpec(
            """{"track":{"fill":{"from":[0,0.5],"to":[1,0.5],"stops":[[0,"#4FC3F7"],[1,"#FF7043"]]}},
               "thumb":{"shape":"polygon","points":[[0.5,0],[1,1],[0,1]]}}""",
        )
        kotlin.test.assertEquals(2, spec.track.fill?.stops?.size)
        kotlin.test.assertEquals(3, spec.thumb.points?.size)
        kotlin.test.assertTrue(OGSliders.sliderPrompt("a thermometer").contains("Task: a thermometer"))
    }

    @Test
    fun thumbOutlines_perShape() {
        fun of(shape: String) = ogSliderThumbOutline(OGSliderThumbSpec(shape = shape), 20f)
        kotlin.test.assertEquals(1, of("circle").size)
        kotlin.test.assertTrue(of("circle")[0].points.all { kotlin.math.abs(kotlin.math.hypot(it.x, it.y) - 10f) < 1e-3f })
        kotlin.test.assertEquals(14f, of("pill")[0].points.maxOf { it.x }, 1e-3f) // 1.4 x wide
        kotlin.test.assertEquals(4, of("diamond")[0].points.size)
        kotlin.test.assertTrue(of("none").isEmpty())
        kotlin.test.assertTrue(of("mystery").isEmpty())
        kotlin.test.assertTrue(of("polygon").isEmpty()) // no points given
        val star = ogSliderThumbOutline(OGSliderThumbSpec(shape = "polygon", points = OGSliders.starPoints), 20f)
        kotlin.test.assertEquals(10, star[0].points.size)
        kotlin.test.assertTrue(star[0].points.all { kotlin.math.abs(it.x) <= 10f && kotlin.math.abs(it.y) <= 10.7f })
        val glyph = ogSliderThumbOutline(OGSliderThumbSpec(shape = "glyph", glyph = "close"), 20f)
        kotlin.test.assertEquals(2, glyph.size)
        kotlin.test.assertTrue(glyph.none { it.closed })
        kotlin.test.assertTrue(ogSliderThumbOutline(OGSliderThumbSpec(shape = "glyph", glyph = "nope"), 20f).isEmpty())
    }
}
