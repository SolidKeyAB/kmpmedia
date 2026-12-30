package com.solidkey.painpoints.image.animating

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** [OGAnimatedContainer] runs a frame channel only for primitives that move at the given intensity. */
class OGAnimatedContainerGateTest {

    private val all = OGAnimationType.entries.toSet()

    @Test
    fun zero_intensity_runs_nothing_including_rotate() {
        assertTrue(ogRunningAnimations(all, 0f).isEmpty())
        assertTrue(ogRunningAnimations(setOf(OGAnimationType.ROTATE), 0f).isEmpty())
    }

    @Test
    fun negative_intensity_counts_as_zero() {
        assertTrue(ogRunningAnimations(all, -1f).isEmpty())
    }

    @Test
    fun positive_intensity_runs_exactly_the_selected_primitives() {
        assertEquals(setOf(OGAnimationType.ROTATE), ogRunningAnimations(setOf(OGAnimationType.ROTATE), 0.01f))
        assertEquals(all, ogRunningAnimations(all, 1f))
        assertEquals(setOf(OGAnimationType.SCALE, OGAnimationType.FADE), ogRunningAnimations(setOf(OGAnimationType.SCALE, OGAnimationType.FADE), 2.5f))
    }

    @Test
    fun empty_set_runs_nothing() {
        assertTrue(ogRunningAnimations(emptySet(), 1f).isEmpty())
    }
}
