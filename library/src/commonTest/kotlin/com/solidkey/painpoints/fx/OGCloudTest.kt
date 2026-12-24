package com.solidkey.painpoints.fx

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OGCloudTest {

    private fun profile(spec: OGCloudSpec, layer: Int = 0, t: Float = 1.25f, seedOffset: Int = 0) =
        FloatArray(CLOUD_COLS + 1).also { cloudProfile(spec.sanitized(), layer, t, 2.5f, it, OGCloudProfileWork(), seedOffset) }

    @Test
    fun presets_exist_and_are_case_insensitive() {
        for (n in listOf("cumulus", "bank", "storm-canopy", "fog-bank")) assertNotNull(OGClouds.preset(n), "preset $n")
        assertNotNull(OGClouds.preset("CUMULUS"))
        assertEquals(4, OGClouds.presets.size)
    }

    @Test
    fun codec_round_trips_every_preset() {
        for (p in OGClouds.presets.values) assertEquals(p, OGClouds.decodeSpec(OGClouds.encode(p)))
    }

    @Test
    fun default_spec_encodes_to_empty_object() {
        assertEquals("{}", OGClouds.encode(OGCloudSpec()))
    }

    @Test
    fun decode_tolerates_prose_and_partial_json() {
        val s = OGClouds.decodeSpec("here you go: {\"anchor\":\"top\",\"layers\":2,\"unknown\":1} done")
        assertEquals("top", s.anchor)
        assertEquals(2, s.layers)
        assertNull(OGClouds.decodeSpecOrNull("no json at all"))
    }

    @Test
    fun sanitized_clamps_and_normalizes() {
        val s = OGCloudSpec(
            anchor = " TOP ", envelope = 9f, layers = 99, billow = -1f, lumps = 1000f, detail = 0,
            churn = Float.NaN, drift = Float.POSITIVE_INFINITY, opacity = 3f,
        ).sanitized()
        assertEquals(OGCloudSpec.ANCHOR_TOP, s.anchor)
        assertEquals(1f, s.envelope)
        assertEquals(MAX_CLOUD_LAYERS, s.layers)
        assertEquals(0f, s.billow)
        assertEquals(32f, s.lumps)
        assertEquals(1, s.detail)
        assertEquals(MAX_CLOUD_DETAIL, OGCloudSpec(detail = 99).sanitized().detail)
        assertEquals(0f, s.churn)
        assertEquals(0f, s.drift)
        assertEquals(1f, s.opacity)
        assertEquals(OGCloudSpec.ANCHOR_BOTTOM, OGCloudSpec(anchor = "sideways").sanitized().anchor)
    }

    @Test
    fun profile_is_deterministic_and_seed_dependent() {
        assertContentEquals(profile(OGClouds.CUMULUS), profile(OGClouds.CUMULUS))
        assertFalse(profile(OGClouds.CUMULUS).contentEquals(profile(OGClouds.CUMULUS.copy(seed = 99))))
    }

    @Test
    fun seed_offset_adds_to_the_seed() {
        assertContentEquals(profile(OGClouds.CUMULUS.copy(seed = 8), seedOffset = 0), profile(OGClouds.CUMULUS.copy(seed = 5), seedOffset = 3))
        assertFalse(profile(OGClouds.CUMULUS, seedOffset = 0).contentEquals(profile(OGClouds.CUMULUS, seedOffset = 1)))
    }

    @Test
    fun neighbouring_seeds_are_not_shifted_copies() {
        // With a linear seed offset, seed n+1 was nearly seed n slid sideways; hashing spreads them apart.
        val a = profile(OGClouds.BANK.copy(seed = 1))
        val b = profile(OGClouds.BANK.copy(seed = 2))
        var best = Float.MAX_VALUE
        for (shift in -12..12) {
            var d = 0f; var n = 0
            for (i in 0..CLOUD_COLS) { val k = i + shift; if (k in 0..CLOUD_COLS) { d += kotlin.math.abs(a[i] - b[k]); n++ } }
            best = minOf(best, d / n)
        }
        assertTrue(best > 0.01f, "closest shifted match differs by only $best")
    }

    @Test
    fun profile_stays_finite_and_in_range_for_extremes() {
        val extremes = listOf(
            OGCloudSpec(billow = 1f, lumps = 32f, detail = 4, layers = 4, churn = 10f, drift = -10f),
            OGCloudSpec(billow = 0f, envelope = 0f),
            OGCloudSpec(lumps = 0.5f, envelope = 1f, anchor = "top"),
        )
        for (spec in extremes) for (layer in 0 until spec.sanitized().layers) for (t in listOf(0f, 3.7f, 10_000f)) {
            for (v in profile(spec, layer, t)) assertTrue(v.isFinite() && v in 0f..1f, "$spec layer=$layer t=$t v=$v")
        }
    }

    @Test
    fun front_layers_are_never_taller_than_their_step_allows() {
        val spec = OGClouds.CUMULUS
        for (layer in 1 until spec.layers) {
            val cap = cloudLayerScale(layer, spec.layers)
            for (v in profile(spec, layer)) assertTrue(v <= cap + 1e-6f, "layer $layer v=$v cap=$cap")
        }
    }

    @Test
    fun layer_scale_runs_from_full_at_the_back_to_forty_percent_at_the_front() {
        assertEquals(1f, cloudLayerScale(0, 1))
        for (n in 2..MAX_CLOUD_LAYERS) {
            assertEquals(1f, cloudLayerScale(0, n))
            assertEquals(0.4f, cloudLayerScale(n - 1, n), 1e-6f)
        }
    }

    @Test
    fun envelope_one_tapers_to_zero_at_the_edges_and_bank_does_not() {
        val dome = profile(OGCloudSpec(envelope = 1f))
        assertTrue(dome.first() < 1e-3f && dome.last() < 1e-3f, "dome edges ${dome.first()} ${dome.last()}")
        val bank = profile(OGCloudSpec(envelope = 0f, billow = 0f))
        assertTrue(bank.all { it == 1f }, "flat bank with no billow fills the height")
    }

    @Test
    fun zero_billow_gives_a_smooth_noise_free_outline() {
        val a = profile(OGCloudSpec(billow = 0f, seed = 1))
        val b = profile(OGCloudSpec(billow = 0f, seed = 2))
        assertContentEquals(a, b)
    }

    @Test
    fun still_cloud_does_not_change_over_time() {
        val still = OGCloudSpec(churn = 0f, drift = 0f)
        assertContentEquals(profile(still, t = 0f), profile(still, t = 42f))
    }

    @Test
    fun zero_pitch_is_the_side_view() {
        assertEquals(0f, cloudPitchSpan(0f))
        for (l in 0 until 3) {
            assertEquals(0f, cloudLayerLift(l, 3, 0f, hangs = false))
            assertEquals(0f, cloudLayerLift(l, 3, 0f, hangs = true))
        }
        assertEquals(0f, cloudLayerShade(0, 3, 0f))
        assertEquals(0.5f, cloudLayerShade(1, 3, 0f))
        assertEquals(1f, cloudLayerShade(2, 3, 0f))
    }

    @Test
    fun looking_down_lifts_far_layers_and_looking_up_lifts_near_ones() {
        val span = cloudPitchSpan(30f)
        assertEquals(0.25f, span, 1e-5f) // 0.5 * sin(30)
        assertEquals(span, cloudLayerLift(0, 3, 30f, hangs = false), 1e-6f) // back rises
        assertEquals(0f, cloudLayerLift(2, 3, 30f, hangs = false))
        assertEquals(0f, cloudLayerLift(0, 3, -30f, hangs = false), 1e-6f)
        assertEquals(span, cloudLayerLift(2, 3, -30f, hangs = false), 1e-6f) // front rises
    }

    @Test
    fun a_hanging_cloud_flips_the_lift_and_stays_in_bounds() {
        for (pitch in listOf(-45f, -20f, 20f, 45f)) for (hangs in listOf(false, true)) {
            val span = cloudPitchSpan(pitch)
            val lifts = (0 until 4).map { cloudLayerLift(it, 4, pitch, hangs) }
            assertEquals(0f, lifts.min(), 1e-6f, "lowest layer stays on the base")
            assertEquals(span, lifts.max(), 1e-6f)
        }
        // Looking down at a hanging cloud, the near (front) layer is the one that moves away from the base.
        assertEquals(0f, cloudLayerLift(0, 3, 30f, hangs = true), 1e-6f)
        assertEquals(cloudPitchSpan(30f), cloudLayerLift(2, 3, 30f, hangs = true), 1e-6f)
    }

    @Test
    fun pitch_is_clamped_and_sanitized() {
        assertEquals(cloudPitchSpan(45f), cloudPitchSpan(90f))
        assertEquals(cloudPitchSpan(45f), cloudPitchSpan(-90f))
        assertEquals(0f, cloudPitchSpan(Float.NaN))
        assertEquals(0f, cloudLayerLift(0, 3, Float.NaN, hangs = false))
    }

    @Test
    fun pitch_shading_lightens_looking_down_and_darkens_looking_up() {
        assertEquals(0.4f, cloudLayerShade(2, 3, 45f), 1e-6f) // tops sunlit, layers still apart
        assertTrue(cloudLayerShade(2, 3, 20f) < cloudLayerShade(2, 3, 0f))
        assertTrue(cloudLayerShade(0, 3, -45f) > cloudLayerShade(0, 3, 0f)) // underside in shadow
        assertEquals(1f, cloudLayerShade(2, 3, -45f))
        assertEquals(0f, cloudLayerShade(0, 1, 30f))
    }

    @Test
    fun zero_pitch_edge_height_is_exactly_the_box() {
        for (layers in 1..MAX_CLOUD_LAYERS) for (l in 0 until layers) for (hangs in listOf(false, true)) {
            assertEquals(120f, cloudEdgeHeight(l, layers, 0f, hangs, 120f), "layer $l of $layers")
        }
    }

    @Test
    fun tallest_layer_fills_the_box_and_none_passes_it_at_any_pitch() {
        for (pitch in listOf(-45f, -30f, -10f, 10f, 30f, 45f)) for (hangs in listOf(false, true))
            for (layers in 1..MAX_CLOUD_LAYERS) {
                val peaks = (0 until layers).map { cloudLayerScale(it, layers) * cloudEdgeHeight(it, layers, pitch, hangs, 1f) }
                assertEquals(1f, peaks.max(), 1e-5f, "pitch $pitch hangs $hangs layers $layers")
            }
    }

    @Test
    fun looking_up_the_near_layers_rise_toward_the_far_ones() {
        fun peak(l: Int, pitch: Float) = cloudLayerScale(l, 3) * cloudEdgeHeight(l, 3, pitch, false, 1f)
        assertTrue(peak(2, -45f) > peak(2, 0f) + 0.3f) // front rises from 0.4 toward the back
        assertTrue(peak(2, 45f) < peak(2, 0f)) // looking down it sinks below the far layers
        assertEquals(1f, peak(0, -45f), 1e-5f)
    }

    @Test
    fun a_single_layer_cloud_keeps_its_full_height_both_ways() {
        for (pitch in listOf(-45f, 45f)) for (hangs in listOf(false, true)) {
            assertEquals(1f, cloudEdgeHeight(0, 1, pitch, hangs, 1f), 1e-5f, "pitch $pitch hangs $hangs")
        }
    }

    @Test
    fun the_densest_drifting_cloud_stays_in_range() {
        val dense = OGCloudSpec(lumps = 32f, detail = MAX_CLOUD_DETAIL, drift = 3f, billow = 1f)
        for (t in listOf(0f, 7.3f, 100f)) for (p in profile(dense, layer = 2, t = t)) assertTrue(p in 0f..1f)
    }

    @Test
    fun invalid_churn_counts_as_still() {
        assertFalse(OGCloudSpec(churn = Float.NaN, drift = 0f).isMoving)
        assertFalse(OGCloudSpec(churn = -1f, drift = 0f).isMoving)
        assertTrue(OGCloudSpec(churn = 0f, drift = 0.1f).isMoving)
    }
}
