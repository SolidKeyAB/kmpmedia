package com.solidkey.painpoints.reflection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OGReflectionTest {

    // ── OGReflectionMode defaults ────────────────────────────────────────────────────────────────────

    @Test
    fun mode_defaults_intensity_ordered() {
        val (glass, _, _)  = OGReflectionMode.GLASS.defaults()
        val (wet, _, _)    = OGReflectionMode.WET_FLOOR.defaults()
        val (water, _, _)  = OGReflectionMode.WATER.defaults()
        val (mirror, _, _) = OGReflectionMode.MIRROR.defaults()
        assertTrue(glass < wet,    "glass < wet_floor intensity")
        assertTrue(wet < water,    "wet_floor < water intensity")
        assertTrue(water < mirror, "water < mirror intensity")
    }

    @Test
    fun mode_water_has_highest_fresnel() {
        val (_, waterF, _)  = OGReflectionMode.WATER.defaults()
        val (_, mirrorF, _) = OGReflectionMode.MIRROR.defaults()
        val (_, glassF, _)  = OGReflectionMode.GLASS.defaults()
        assertTrue(waterF > mirrorF, "water Fresnel > mirror")
        assertTrue(waterF > glassF,  "water Fresnel > glass")
    }

    @Test
    fun mode_mirror_and_glass_have_zero_ripple() {
        val (_, _, mirrorR) = OGReflectionMode.MIRROR.defaults()
        val (_, _, glassR)  = OGReflectionMode.GLASS.defaults()
        assertEquals(0f, mirrorR, 0.001f)
        assertEquals(0f, glassR,  0.001f)
    }

    // ── OGReflectionSpec.sanitized ───────────────────────────────────────────────────────────────────

    @Test
    fun sanitized_expands_negative_sentinels_from_mode() {
        val spec = OGReflectionSpec(mode = OGReflectionMode.WATER).sanitized()
        val (di, df, dr) = OGReflectionMode.WATER.defaults()
        assertEquals(di, spec.intensity, 0.001f)
        assertEquals(df, spec.fresnel,   0.001f)
        assertEquals(dr, spec.ripple,    0.001f)
    }

    @Test
    fun sanitized_respects_explicit_values() {
        val spec = OGReflectionSpec(mode = OGReflectionMode.WATER, intensity = 0.1f, fresnel = 0.2f, ripple = 0.3f).sanitized()
        assertEquals(0.1f, spec.intensity, 0.001f)
        assertEquals(0.2f, spec.fresnel,   0.001f)
        assertEquals(0.3f, spec.ripple,    0.001f)
    }

    @Test
    fun sanitized_clamps_out_of_range() {
        val spec = OGReflectionSpec(intensity = 5f, fresnel = -2f, ripple = 99f).sanitized()
        assertTrue(spec.intensity in 0f..1f, "intensity clamped")
        assertTrue(spec.fresnel   in 0f..1f, "fresnel clamped")
        assertTrue(spec.ripple    in 0f..1f, "ripple clamped")
    }

    @Test
    fun none_is_identity() {
        assertTrue(OGReflectionSpec.None.isIdentity)
    }

    @Test
    fun non_zero_intensity_is_not_identity() {
        assertFalse(OGReflectionSpec(mode = OGReflectionMode.MIRROR).sanitized().isIdentity)
    }

    // ── OGReflection presets ─────────────────────────────────────────────────────────────────────────

    @Test
    fun all_presets_have_names() {
        OGReflection.presets.values.forEach { assertNotNull(it.name) }
    }

    @Test
    fun preset_count_is_ten() {
        assertEquals(10, OGReflection.presets.size)
    }

    @Test
    fun presets_map_keyed_by_name() {
        OGReflection.presets.forEach { (key, spec) -> assertEquals(key, spec.name) }
    }

    @Test
    fun water_presets_have_nonzero_ripple() {
        listOf(OGReflection.WATER_CALM, OGReflection.WATER_CHOPPY).forEach { spec ->
            assertTrue(spec.sanitized().ripple > 0f, "${spec.name} should have ripple")
        }
    }

    @Test
    fun mirror_presets_have_zero_ripple() {
        listOf(OGReflection.FLAT_MIRROR, OGReflection.TINTED_MIRROR, OGReflection.PORTAL_FLOOR).forEach { spec ->
            assertEquals(0f, spec.sanitized().ripple, 0.001f, "${spec.name} should have no ripple")
        }
    }

    @Test
    fun wet_floor_presets_use_wet_floor_mode() {
        listOf(OGReflection.WET_PAVEMENT, OGReflection.POLISHED_FLOOR).forEach { spec ->
            assertEquals(OGReflectionMode.WET_FLOOR, spec.mode)
        }
    }

    // ── reflectionDirection ──────────────────────────────────────────────────────────────────────────

    @Test
    fun direction_zero_degrees_points_right() {
        val (dx, dy) = reflectionDirection(0f)
        assertEquals(1f, dx, 0.001f)
        assertEquals(0f, dy, 0.001f)
    }

    @Test
    fun direction_ninety_degrees_points_down() {
        val (dx, dy) = reflectionDirection(90f)
        assertEquals(0f, dx, 0.001f)
        assertEquals(1f, dy, 0.001f)
    }

    // ── isRippling (gates OGReflectionView's frame clock) ────────────────────────────────────────────

    @Test
    fun isRippling_onlyForVisibleRipple() {
        assertTrue(OGReflection.WATER_CALM.sanitized().isRippling)
        assertTrue(OGReflection.WET_PAVEMENT.sanitized().isRippling)
        // mirror / glass derive ripple 0; a 0.05 ripple is below the draw threshold
        assertFalse(OGReflection.FLAT_MIRROR.sanitized().isRippling)
        assertFalse(OGReflection.GLASS_PANE.sanitized().isRippling)
        assertFalse(OGReflection.POLISHED_FLOOR.sanitized().isRippling)
        // a rippling spec at zero intensity draws nothing at all
        assertFalse(OGReflection.WATER_CHOPPY.copy(intensity = 0f).sanitized().isRippling)
    }
}
