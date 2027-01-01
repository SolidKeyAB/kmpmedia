package com.solidkey.painpoints.control

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class OGBalloonTest {

    private fun outline(edge: OGBalloonEdge?, position: Float = 0.5f, wobble: Float = 0f, seed: Int = 0) =
        ogBalloonOutline(200f, 100f, 14f, 2f, edge, position, 12f, 16f, wobble, 18f, seed)

    @Test
    fun bottomTail_tipSticksOutBelowTheBody_atThePosition() {
        val pts = outline(OGBalloonEdge.Bottom, position = 0.5f)
        val tip = pts.maxBy { it.y }
        assertEquals(98f, tip.y, 0.01f) // 100 - inset 2
        assertEquals(100f, tip.x, 0.01f) // half of 200
        // The body stops a tail length above the tip.
        assertTrue(pts.filter { kotlin.math.abs(it.x - 20f) < 1f }.all { it.y <= 86.01f })
    }

    @Test
    fun tailPosition_isClampedClearOfTheCorners() {
        val tip = outline(OGBalloonEdge.Bottom, position = 0f).maxBy { it.y }
        // inset 2 + corner 14 + half tail 8
        assertEquals(24f, tip.x, 0.01f)
    }

    @Test
    fun nullTail_isAPanelFillingTheWholeBox() {
        val pts = outline(null)
        assertEquals(2f, pts.minOf { it.y }, 0.01f)
        assertEquals(98f, pts.maxOf { it.y }, 0.01f)
        assertEquals(2f, pts.minOf { it.x }, 0.01f)
        assertEquals(198f, pts.maxOf { it.x }, 0.01f)
    }

    @Test
    fun eachEdge_putsTheTipOnThatSide() {
        assertEquals(2f, outline(OGBalloonEdge.Top).minOf { it.y }, 0.01f)
        assertEquals(2f, outline(OGBalloonEdge.Left).minOf { it.x }, 0.01f)
        assertEquals(198f, outline(OGBalloonEdge.Right).maxOf { it.x }, 0.01f)
        // With a Right tail, the body's left edge is at the inset and its right edge a tail length in.
        assertTrue(outline(OGBalloonEdge.Right).filter { kotlin.math.abs(it.y - 20f) < 1f }.all { it.x <= 186.01f })
    }

    @Test
    fun wobble_isDeterministicPerSeed() {
        assertEquals(outline(OGBalloonEdge.Bottom, wobble = 1.5f, seed = 3), outline(OGBalloonEdge.Bottom, wobble = 1.5f, seed = 3))
        assertNotEquals(outline(OGBalloonEdge.Bottom, wobble = 1.5f, seed = 3), outline(OGBalloonEdge.Bottom, wobble = 1.5f, seed = 4))
    }

    @Test
    fun tooSmallBox_isEmpty() {
        assertTrue(ogBalloonOutline(10f, 10f, 4f, 2f, OGBalloonEdge.Bottom, 0.5f, 12f, 8f, 0f, 18f, 0).isEmpty())
    }

    // ── popover placement ───────────────────────────────────────────────────────────────────

    private val window = IntSize(400, 800)

    @Test
    fun placement_belowWhenItFits_tailOnTopAimedAtTheAnchor() {
        val (offset, aim) = placeOGPopover(IntRect(100, 100, 140, 140), window, IntSize(200, 100), OGPopoverPlacement.Below, 4)
        assertEquals(144, offset.y)
        assertEquals(20, offset.x) // centred on 120
        assertEquals(OGBalloonEdge.Top, aim.edge)
        assertEquals(0.5f, aim.position, 1e-4f)
    }

    @Test
    fun placement_flipsAboveNearTheBottom() {
        val (offset, aim) = placeOGPopover(IntRect(100, 740, 140, 780), window, IntSize(200, 100), OGPopoverPlacement.Below, 4)
        assertEquals(636, offset.y)
        assertEquals(OGBalloonEdge.Bottom, aim.edge)
    }

    @Test
    fun placement_clampsIntoTheWindow_andTheTailFollowsTheAnchor() {
        val (offset, aim) = placeOGPopover(IntRect(360, 100, 400, 140), window, IntSize(200, 100), OGPopoverPlacement.Below, 4)
        assertEquals(200, offset.x)
        assertEquals(0.9f, aim.position, 1e-4f) // anchor centre 380 on a popup spanning 200..400
    }

    @Test
    fun placement_aboveIsHonouredWhenItFits() {
        val (_, aim) = placeOGPopover(IntRect(100, 400, 140, 440), window, IntSize(200, 100), OGPopoverPlacement.Above, 4)
        assertEquals(OGBalloonEdge.Bottom, aim.edge)
    }
}

class OGBalloonsCodecTest {
    @Test
    fun presets_roundTrip() {
        for ((name, spec) in OGBalloons.presets) assertEquals(spec, OGBalloons.decodeSpec(OGBalloons.encode(spec)), name)
    }

    @Test
    fun prompt_formatsDecode_nullTailIsAPanel_andEdgesAreLowercase() {
        val panel = OGBalloons.decodeSpec("```json\n{\"tail\":null,\"cornerRadius\":18,\"mystery\":1}\n```")
        assertEquals(null, panel.tail)
        assertEquals(18f, panel.cornerRadius)
        val top = OGBalloons.decodeSpec("""{"fill":"#2B2340","tail":{"edge":"top","position":0.8}}""")
        assertEquals(OGBalloonEdge.Top, top.tail?.edge)
        assertTrue(OGBalloons.encode(top).contains("\"top\""))
        assertEquals(null, OGBalloons.decodeSpecOrNull("nope"))
        assertTrue(OGBalloons.balloonPrompt("a spooky panel").endsWith("Task: a spooky panel"))
    }

    @Test
    fun colours_resolveThroughRoles_andAnUnparseableOneIsTransparentLikeTheSvgRenderer() {
        val roles = com.solidkey.painpoints.ai.OGColorRoles("panel" to androidx.compose.ui.graphics.Color.White)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFF8E7), roles.color(OGBalloonSpec().fill))
        assertEquals(androidx.compose.ui.graphics.Color.Transparent, roles.color(OGBalloons.decodeSpec("""{"fill":"not-a-colour"}""").fill))
        assertEquals(androidx.compose.ui.graphics.Color.White, roles.color(OGBalloons.decodeSpec("""{"fill":"@panel"}""").fill))
    }
}
