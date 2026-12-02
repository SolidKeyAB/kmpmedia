package com.solidkey.painpoints.fx

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds

/**
 * Renders a debris burst ([spec]) ejected from ([originX], [originY]) as [progress] runs `0..1`.
 * Set [OGDebrisSpec.gravity] to `0` for a space / zero-g effect. The view is transparent everywhere
 * it isn't drawn.
 */
@Composable
fun OGDebrisView(
    spec: OGDebrisSpec,
    modifier: Modifier = Modifier,
    originX: Float = 0.5f,
    originY: Float = 0.5f,
    progress: Float = 1f,
) {
    val s = remember(spec) { spec.sanitized() }
    val particles = remember(s) { debrisParticles(s) }
    Canvas(modifier.clipToBounds()) {
        drawOGDebrisFrame(s, particles, originX, originY, progress)
    }
}
