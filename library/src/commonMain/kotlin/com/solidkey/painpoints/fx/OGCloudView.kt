package com.solidkey.painpoints.fx

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import com.solidkey.painpoints.ai.toSpecColor

/**
 * Draw and run an [spec]'s **cloud**, filling this composable's bounds. Set [playing] to `false` to
 * freeze it. A cloud with no [OGCloudSpec.churn] and no [OGCloudSpec.drift] runs no frame loop at all.
 * [pitchDeg] is the view angle, as in [drawOGCloud].
 *
 * Overlay it in a `Box`; it is transparent outside the silhouettes. For several clouds or a cloud
 * inside a larger scene, call [drawOGCloud] from your own `Canvas` instead.
 */
@Composable
fun OGCloudView(
    spec: OGCloudSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    pitchDeg: Float = 0f,
) {
    val scratch = remember { OGCloudScratch() }
    val timeSec = cloudClockSec(spec.isMoving, playing)
    Canvas(modifier.clipToBounds()) {
        drawOGCloud(spec, timeSec.value, Rect(0f, 0f, size.width, size.height), scratch, pitchDeg = pitchDeg)
    }
}

/**
 * Seconds a cloud animation has been running, for animating churn and drift. Stays put and runs no
 * frame loop unless [moving] and [playing], so a still cloud costs nothing per frame. Resumes from
 * where it stopped.
 */
@Composable
internal fun cloudClockSec(moving: Boolean, playing: Boolean = true): State<Float> {
    val elapsed = remember { mutableStateOf(0f) }
    LaunchedEffect(moving, playing) {
        if (!moving || !playing) return@LaunchedEffect
        val start = withFrameMillis { it } - (elapsed.value * 1000f).toLong()
        while (true) withFrameMillis { elapsed.value = (it - start) / 1000f }
    }
    return elapsed
}

/** Whether [this] cloud changes over time (has churn or drift once sanitized, so NaN or negative churn counts as still). */
internal val OGCloudSpec.isMoving: Boolean get() = sanitized().let { it.churn != 0f || it.drift != 0f }

/**
 * Caller-owned working memory for [drawOGCloud]: one reusable [Path] and height profile per layer,
 * plus the sanitized spec and resolved colours of the last spec drawn. Keep one per cloud you draw
 * (`remember { OGCloudScratch() }`) so a frame builds no paths, arrays or colours.
 */
class OGCloudScratch {
    // Lazy, so a scratch can be created where no graphics backend exists (unit tests, resolve steps).
    internal val paths by lazy { Array(MAX_CLOUD_LAYERS) { Path() } }
    internal val profiles = Array(MAX_CLOUD_LAYERS) { FloatArray(CLOUD_COLS + 1) }
    internal val work = OGCloudProfileWork()
    private var source: OGCloudSpec? = null
    internal var spec: OGCloudSpec = OGCloudSpec().sanitized()
        private set
    internal var litColor: Color = Color.White
        private set
    internal var shadeColor: Color = Color.Gray
        private set

    /** Re-sanitize and re-resolve colours only when the spec changes. */
    internal fun prepare(next: OGCloudSpec) {
        if (next === source || next == source) return
        source = next
        spec = next.sanitized()
        litColor = spec.color.toSpecColor() ?: Color.White
        shadeColor = spec.shadeColor.toSpecColor() ?: litColor
    }
}

/**
 * Draw one frame of [spec]'s cloud at [timeSec] into [bounds] of the current [DrawScope]. With anchor
 * `"bottom"` the flat base sits on `bounds.bottom` and the lumps rise up to `bounds.top`; with `"top"`
 * the base is `bounds.top` and the lumps hang down. [alpha] multiplies [OGCloudSpec.opacity] (for
 * fading a cloud in and out). [seedOffset] is added to [OGCloudSpec.seed], so a
 * field of clouds can share one spec (and one [scratch]) while each looks different. Each layer is faded
 * separately, so overlapping layers show through each other while translucent.
 *
 * [pitchDeg] is the view angle: `0` is straight from the side, positive looks down onto the cloud and
 * negative looks up at it, clamped to +/-[MAX_CLOUD_PITCH_DEG]. Pitch changes the layer heights (looking
 * down the far layers stand taller behind the near ones; looking up the near layers rise toward the far
 * ones, so the stack levels out), the tallest layer always fills [bounds] and no layer passes it, and it shifts the shading: sunlit tops looking down, a
 * shadowed underside looking up (toward [OGCloudSpec.shadeColor], whatever its tone). It changes heights and
 * tone only; no base or top plane is drawn.
 * Pass the same value to every cloud in a scene so they share one camera.
 *
 * Cost: [OGCloudSpec.layers] path fills (at most 4), no gradients. With a reused [scratch] it builds no
 * paths, arrays or colours per frame; the only per-call object is the [bounds] `Rect` the caller passes.
 */
fun DrawScope.drawOGCloud(
    spec: OGCloudSpec,
    timeSec: Float,
    bounds: Rect,
    scratch: OGCloudScratch,
    alpha: Float = 1f,
    seedOffset: Int = 0,
    pitchDeg: Float = 0f,
) {
    if (bounds.width <= 0f || bounds.height <= 0f) return
    scratch.prepare(spec)
    val s = scratch.spec
    val a = (s.opacity * alpha).coerceIn(0f, 1f)
    if (a <= 0f) return
    val hangs = s.anchor == OGCloudSpec.ANCHOR_TOP
    val base = if (hangs) bounds.top else bounds.bottom
    val dir = if (hangs) 1f else -1f
    val h = bounds.height
    val dx = bounds.width / CLOUD_COLS
    for (layer in 0 until s.layers) {
        val profile = scratch.profiles[layer]
        // Arcs are laid out for the layer's pitched height, so they stay round.
        val edgeH = cloudEdgeHeight(layer, s.layers, pitchDeg, hangs, h)
        cloudProfile(s, layer, timeSec, bounds.width / edgeH, profile, scratch.work, seedOffset)
        val path = scratch.paths[layer]
        path.reset()
        path.moveTo(bounds.left, base)
        var px = bounds.left
        // A pitched layer can be scaled taller than the box; capping keeps an arc's overshoot inside [bounds].
        var py = base + dir * minOf(profile[0] * edgeH, h)
        path.lineTo(px, py)
        // Quadratic segments through the midpoints: each sample is a control point, so the edge is smooth.
        for (i in 1..CLOUD_COLS) {
            val x = bounds.left + i * dx
            val y = base + dir * minOf(profile[i] * edgeH, h)
            path.quadraticTo(px, py, (px + x) * 0.5f, (py + y) * 0.5f)
            px = x; py = y
        }
        path.lineTo(px, py)
        path.lineTo(bounds.right, base)
        path.close()
        val t = cloudLayerShade(layer, s.layers, pitchDeg)
        drawPath(path, lerp(scratch.litColor, scratch.shadeColor, t), alpha = a)
    }
}
