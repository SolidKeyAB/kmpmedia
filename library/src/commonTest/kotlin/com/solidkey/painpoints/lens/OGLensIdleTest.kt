package com.solidkey.painpoints.lens

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A lens overlay that doesn't pulse runs no frame clock. */
class OGLensIdleTest {

    @Test
    fun lightLeak_isAnimated_onlyWhenVisibleAndPulsing() {
        assertTrue(OGLightLeakSpec().isAnimated)
        assertFalse(OGLightLeakSpec(pulse = 0f).isAnimated)
        assertFalse(OGLightLeakSpec(opacity = 0f).isAnimated)
    }

    @Test
    fun anamorphic_isAnimated_onlyWhenVisibleAndPulsing() {
        assertTrue(OGAnamorphicSpec().isAnimated)
        assertFalse(OGAnamorphicSpec(pulse = 0f).isAnimated)
        assertFalse(OGAnamorphicSpec(opacity = 0f).isAnimated)
    }

    @Test
    fun lensFlare_isAnimated_onlyWhenVisibleAndTwinkling() {
        assertTrue(OGLensFlareSpec().isAnimated)
        assertFalse(OGLensFlareSpec(pulse = 0f).isAnimated)
        assertFalse(OGLensFlareSpec(opacity = 0f).isAnimated)
        assertFalse(OGLensFlareSpec(pulse = -2f).sanitized().isAnimated)
    }
}
