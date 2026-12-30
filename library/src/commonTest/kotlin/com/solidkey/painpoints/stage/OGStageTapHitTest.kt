package com.solidkey.painpoints.stage

import androidx.compose.ui.geometry.isSpecified
import com.solidkey.painpoints.compositor.OGKeyframedFloat
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The stage player draws layer transforms in the draw phase and hit-tests taps itself by mapping the
 * touch through the inverse of each layer's drawn transform. These pin that mapping and the topmost-first
 * selection to what Compose's own hit test did on a `graphicsLayer`-transformed layer box.
 */
class OGStageTapHitTest {

    private val w = 200f
    private val h = 100f
    private val none: (String) -> OGReactionTransform = { OGReactionTransform.IDENTITY }

    private fun layer(
        id: String,
        tappable: Boolean = true,
        x: Float = 0f,
        y: Float = 0f,
        scale: Float = 1f,
        rotationDeg: Float = 0f,
        startMs: Long = 0L,
        endMs: Long? = null,
    ) = OGStageLayer(
        id = id,
        content = OGStageContent.Solid("#ff0000"),
        startMs = startMs,
        endMs = endMs,
        x = OGKeyframedFloat.const(x),
        y = OGKeyframedFloat.const(y),
        scale = OGKeyframedFloat.const(scale),
        rotationDeg = OGKeyframedFloat.const(rotationDeg),
        onTap = if (tappable) OGStageTrigger() else null,
    )

    private fun hit(layers: List<OGStageLayer>, x: Float, y: Float, t: Long = 0L, reactions: (String) -> OGReactionTransform = none) =
        stageTopmostTappable(layers, OGStageVisibility(layers, 4000L).visibleAt(t), t, w, h, x, y, reactions)

    private fun assertNear(expected: Float, actual: Float) =
        assertTrue(abs(expected - actual) < 1e-3f, "expected $expected but was $actual")

    @Test
    fun identity_transform_maps_points_to_themselves() {
        val p = stageLayerLocalPoint(37f, 81f, 0f, 0f, 1f, 0f, w, h)
        assertNear(37f, p.x)
        assertNear(81f, p.y)
    }

    @Test
    fun translation_is_undone() {
        val p = stageLayerLocalPoint(150f, 60f, 100f, 50f, 1f, 0f, w, h)
        assertNear(50f, p.x)
        assertNear(10f, p.y)
    }

    @Test
    fun scale_is_about_the_box_centre() {
        // At scale 0.5 the box covers 50..150 x 25..75; its drawn top-left corner is local (0, 0).
        val corner = stageLayerLocalPoint(50f, 25f, 0f, 0f, 0.5f, 0f, w, h)
        assertNear(0f, corner.x)
        assertNear(0f, corner.y)
        val centre = stageLayerLocalPoint(100f, 50f, 0f, 0f, 0.5f, 0f, w, h)
        assertNear(100f, centre.x)
        assertNear(50f, centre.y)
    }

    @Test
    fun positive_rotation_is_clockwise_like_graphics_layer_rotationZ() {
        // Square box: a 90 degree clockwise turn about the centre carries local top-left to screen top-right.
        val p = stageLayerLocalPoint(100f, 0f, 0f, 0f, 1f, 90f, 100f, 100f)
        assertNear(0f, p.x)
        assertNear(0f, p.y)
    }

    @Test
    fun combined_transform_inverts_the_draw_order_translate_rotate_scale() {
        // Forward, as drawn: p' = c + R(rot) * (s * (p - c)) + t.
        val tx = 13f; val ty = -7f; val s = 1.7f; val rot = 33f
        val px = 41f; val py = 66f
        val rad = rot * (kotlin.math.PI.toFloat() / 180f)
        val dx = (px - w / 2f) * s; val dy = (py - h / 2f) * s
        val fx = w / 2f + dx * kotlin.math.cos(rad) - dy * kotlin.math.sin(rad) + tx
        val fy = h / 2f + dx * kotlin.math.sin(rad) + dy * kotlin.math.cos(rad) + ty
        val back = stageLayerLocalPoint(fx, fy, tx, ty, s, rot, w, h)
        assertNear(px, back.x)
        assertNear(py, back.y)
    }

    @Test
    fun zero_scale_covers_nothing() {
        assertFalse(stageLayerLocalPoint(100f, 50f, 0f, 0f, 0f, 0f, w, h).isSpecified)
        assertEquals(-1, hit(listOf(layer("a", scale = 0f)), 100f, 50f))
    }

    @Test
    fun hit_follows_the_drawn_position_not_the_layout_box() {
        // Shifted right by half the stage: the left half no longer hits, the right half does.
        val layers = listOf(layer("a", x = 0.5f))
        assertEquals(-1, hit(layers, 50f, 50f))
        assertEquals(0, hit(layers, 150f, 50f))
    }

    @Test
    fun containment_is_half_open_like_compose() {
        val layers = listOf(layer("a"))
        assertEquals(0, hit(layers, 0f, 0f))
        assertEquals(-1, hit(layers, w, 50f))
        assertEquals(-1, hit(layers, 50f, h))
    }

    @Test
    fun topmost_tappable_layer_wins() {
        val layers = listOf(layer("back"), layer("front", scale = 0.5f))
        assertEquals(1, hit(layers, 100f, 50f)) // inside both: the later (front) layer
        assertEquals(0, hit(layers, 10f, 10f)) // outside the shrunken front layer: falls to the back one
    }

    @Test
    fun inert_layers_let_taps_through() {
        val layers = listOf(layer("back"), layer("cover", tappable = false))
        assertEquals(0, hit(layers, 100f, 50f))
        assertEquals(-1, hit(listOf(layer("only", tappable = false)), 100f, 50f))
    }

    @Test
    fun hidden_layers_are_not_hit() {
        val layers = listOf(layer("late", startMs = 1000L), layer("early", scale = 0.5f, endMs = 500L))
        assertEquals(1, hit(layers, 100f, 50f, t = 200L))
        assertEquals(0, hit(layers, 100f, 50f, t = 1500L))
        assertEquals(-1, hit(layers, 100f, 50f, t = 700L))
    }

    @Test
    fun reaction_moves_the_hit_area_with_the_drawn_layer() {
        val layers = listOf(layer("a", scale = 0.5f)) // covers 50..150
        val shaken: (String) -> OGReactionTransform = { OGReactionTransform(txAdd = 0.25f) } // +50px
        assertEquals(-1, hit(layers, 175f, 50f))
        assertEquals(0, hit(layers, 175f, 50f, reactions = shaken))
        assertEquals(-1, hit(layers, 60f, 50f, reactions = shaken))
    }

    @Test
    fun out_of_bounds_uses_inclusive_edges_in_the_layer_box() {
        val l = layer("a", x = 0.5f) // drawn over 100..300 (beyond the stage) x 0..100
        val id = OGReactionTransform.IDENTITY
        assertFalse(stageLayerOutOfBounds(l, 0L, id, w, h, 100f, 50f))
        assertFalse(stageLayerOutOfBounds(l, 0L, id, w, h, 300f, 100f)) // edge counts as inside
        assertTrue(stageLayerOutOfBounds(l, 0L, id, w, h, 99f, 50f))
        assertTrue(stageLayerOutOfBounds(l, 0L, id, w, h, 150f, 101f))
    }

    @Test
    fun visibility_spans_match_brute_force_and_reuse_one_list_per_span() {
        val rnd = Random(7)
        val duration = 3000L
        val layers = List(12) { i ->
            val start = rnd.nextLong(0, 2500)
            val end = if (rnd.nextBoolean()) null else start + rnd.nextLong(0, 1500)
            layer("l$i", startMs = start, endMs = end)
        }
        val vis = OGStageVisibility(layers, duration)
        for (t in -5L..duration + 5L) {
            val expected = layers.indices.filter { layers[it].isVisibleAt(t, duration) }
            assertEquals(expected, vis.visibleAt(t), "t=$t")
        }
        // Same span, same instance: a derived state over it never sees a "new" list between boundaries.
        val a = layer("a", startMs = 100L, endMs = 200L)
        val v = OGStageVisibility(listOf(a), duration)
        assertSame(v.visibleAt(120L), v.visibleAt(180L))
        assertEquals(listOf(0), v.visibleAt(200L)) // end is inclusive
        assertEquals(emptyList(), v.visibleAt(201L))
    }
}
