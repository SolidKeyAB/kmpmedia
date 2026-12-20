package com.solidkey.painpoints.particle

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.solidkey.painpoints.shape.OGParametric
import kotlinx.coroutines.flow.first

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
 * Once nothing is alive and nothing more will spawn (a one-shot `burst`, no `emissionRate`), the
 * frame loop stops; an [emitter] burst starts it again. For event-driven effects use a spec with
 * `emissionRate = 0` and fire [OGParticleEmitter.burst] where it happens:
 * ```
 * val sparks = rememberOGParticleEmitter()
 * OGParticleView(sparkSpec, Modifier.fillMaxSize(), emitter = sparks)
 * // on a score: sparks.burst(24, x = tileX, y = tileY)   // normalized 0..1
 * ```
 *
 * @param spec the emitter; changing it rebuilds the system from scratch.
 * @param playing drive the frame clock (`false` freezes the current frame).
 * @param emitter fire extra bursts from code (see [rememberOGParticleEmitter]).
 */
@Composable
fun OGParticleView(
    spec: OGParticleSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    emitter: OGParticleEmitter? = null,
) {
    val system = remember(spec) { spec.toSystem() }
    val renderer = remember(system) { OGParticleRenderer(system) }
    if (emitter != null) {
        DisposableEffect(emitter, system) {
            emitter.system = system
            onDispose { if (emitter.system === system) emitter.system = null }
        }
    }

    var tick by remember(system) { mutableStateOf(0L) }
    LaunchedEffect(system, playing, emitter) {
        if (!playing) return@LaunchedEffect
        while (true) {
            val seen = emitter?.bursts ?: 0
            var last = withFrameNanos { it }
            while (!system.isSettled) {
                withFrameNanos { now ->
                    val dtMs = (now - last) / 1_000_000f
                    last = now
                    system.update(dtMs.coerceIn(0f, 64f)) // clamp stalls so a dropped frame can't teleport everything
                    tick = now
                }
            }
            // Settled: park until the next burst (forever when there is no emitter).
            snapshotFlow { emitter?.bursts ?: 0 }.first { it != seen }
        }
    }

    Canvas(modifier) {
        tick // read so the draw re-runs each frame
        drawOGParticles(renderer, size.width, size.height)
    }
}

/**
 * Fires particle bursts into an [OGParticleView] from code — tie one to the view with its `emitter`
 * parameter, then call [burst] on a game event. Create with [rememberOGParticleEmitter].
 */
@Stable
class OGParticleEmitter internal constructor() {
    internal var system: OGParticleSystem? = null
    internal var bursts by mutableStateOf(0)
        private set

    /** Spawn [count] particles at ([x], [y]) in the view's normalized `0..1` space. No-op until the view is shown. */
    fun burst(count: Int, x: Float, y: Float) {
        val s = system ?: return
        s.burst(count, x, y)
        bursts++
    }
}

/** An [OGParticleEmitter] that lives as long as the composition. */
@Composable
fun rememberOGParticleEmitter(): OGParticleEmitter = remember { OGParticleEmitter() }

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
