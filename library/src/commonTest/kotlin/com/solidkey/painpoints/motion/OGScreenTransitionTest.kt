package com.solidkey.painpoints.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals

class OGScreenTransitionTest {
    private val box = Size(400f, 300f)

    @Test
    fun every_shape_starts_empty_and_ends_covering_the_box() {
        for (kind in OGTransitionKind.entries) {
            assertEquals(0f, ogTransitionReach(kind, 0f, box, Offset(0.5f, 0.5f)), "$kind at 0")
        }
        assertEquals(400f, ogTransitionReach(OGTransitionKind.WIPE, 1f, box, Offset(0.5f, 0.5f)))
        // Diagonal: the bottom end of the edge (reach − h·0.35) must clear the right side.
        assertEquals(400f, ogTransitionReach(OGTransitionKind.DIAGONAL_WIPE, 1f, box, Offset.Zero) - 300f * 0.35f, 1e-3f)
        // Iris from a corner-ish tap reaches the farthest corner.
        val c = Offset(0.25f, 0.2f)
        assertEquals(hypot(300f, 240f), ogTransitionReach(OGTransitionKind.IRIS, 1f, box, c), 1e-3f)
    }

    @Test
    fun hit_stop_freezes_instantly_then_snaps_back() {
        assertEquals(0f, OGTimeRamp.speedAt(OGTimeRamp.HIT_STOP, 0f))
        assertEquals(0f, OGTimeRamp.speedAt(OGTimeRamp.HIT_STOP, 0.08f))
        assertEquals(1f, OGTimeRamp.speedAt(OGTimeRamp.HIT_STOP, 0.1f))
    }
}
