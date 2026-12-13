package com.solidkey.painpoints.particle

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.solidkey.painpoints.shape.OGParametric

/**
 * Draw and run a [spec]'s particle system, filling this composable's bounds. The simulation advances
 * on the frame clock (one [OGParticleSystem.update] per frame, capped at the spec's `maxParticles`),
 * and each particle is drawn as its [OGParticleSpec.shape]. Set [playing] to `false` to freeze it.
 *
 * It holds 60fps: the sim is a tight struct-of-arrays loop and the draw reuses a cached path and
 * glow sprites, so a frame allocates nothing. The spec's `blend`, `glow`, `stretch` and `colorRamp`
 * knobs turn flat dots into additive glowing embers or motion-streaked sparks. Good as an overlay (confetti on a win, sparks on a
 * tap) — put it in a `Box` above your content; the areas with no particles are fully transparent.
 *
 * @param spec the emitter; changing it rebuilds the system from scratch.
 * @param playing drive the frame clock (`false` freezes the current frame).
 */
@Composable
fun OGParticleView(
    spec: OGParticleSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val system = remember(spec) { spec.toSystem() }
    val renderer = remember(system) { OGParticleRenderer(system) }

    var tick by remember(system) { mutableStateOf(0L) }
    LaunchedEffect(system, playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dtMs = (now - last) / 1_000_000f
                last = now
                system.update(dtMs.coerceIn(0f, 64f)) // clamp stalls so a dropped frame can't teleport everything
                tick = now
            }
        }
    }

    Canvas(modifier) {
        tick // read so the draw re-runs each frame
        drawOGParticles(renderer, size.width, size.height)
    }
}

/** Unit outline (centred, spanning `[-1,1]`) for a non-circle shape; `null` means draw a circle.
 *  Shared with the off-screen stage exporter so an exported particle has the same silhouette. */
internal fun unitOutline(shape: OGParticleShape): List<Offset>? = when (shape) {
    OGParticleShape.CIRCLE -> null
    OGParticleShape.SQUARE -> listOf(Offset(-1f, -1f), Offset(1f, -1f), Offset(1f, 1f), Offset(-1f, 1f))
    OGParticleShape.TRIANGLE -> OGParametric.regularPolygon(3).map { Offset((it.x - 0.5f) * 2f, (it.y - 0.5f) * 2f) }
    OGParticleShape.STAR -> OGParametric.star(5, innerRatio = 0.45f).map { Offset((it.x - 0.5f) * 2f, (it.y - 0.5f) * 2f) }
    // A lens / almond — cherry-blossom petal or leaf (pointed at both ends, bulging sides).
    OGParticleShape.PETAL -> listOf(
        Offset(0f, -1f), Offset(0.4f, -0.4f), Offset(0.5f, 0f), Offset(0.4f, 0.4f),
        Offset(0f, 1f), Offset(-0.4f, 0.4f), Offset(-0.5f, 0f), Offset(-0.4f, -0.4f),
    )
    // A teardrop — pointed at the top, round at the bottom (a water droplet / ember).
    OGParticleShape.TEARDROP -> listOf(
        Offset(0f, -1f), Offset(0.5f, -0.1f), Offset(0.65f, 0.4f), Offset(0.38f, 0.82f),
        Offset(0f, 1f), Offset(-0.38f, 0.82f), Offset(-0.65f, 0.4f), Offset(-0.5f, -0.1f),
    )
    // Kira-kira diamond sparkle — 4 elongated points at the cardinal directions, very thin.
    // Models the astroid cusp look (Spencer 1995) as a polygon for GPU compositing.
    OGParticleShape.SPARKLE -> listOf(
        Offset(0f, -1f), Offset(0.07f, -0.07f), Offset(1f, 0f), Offset(0.07f, 0.07f),
        Offset(0f, 1f), Offset(-0.07f, 0.07f), Offset(-1f, 0f), Offset(-0.07f, -0.07f),
    )
}
