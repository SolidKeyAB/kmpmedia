package com.solidkey.painpoints.puppet

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import com.solidkey.painpoints.image.loading.loadImageFromResource
import kotlin.math.min

/**
 * Plays a cut-out [OGPuppetSpec] as a live raster puppet: the still base with each jointed mover rotating
 * about its pivot, breathing, leaning and watching the [look] target — the whole-figure + per-part transforms
 * come from the deterministic [OGPuppetRig]. The host feeds a `look` (`-1..1`, or `null` for a gentle idle
 * glance) and an optional [pose] (its own game beat — a score pop, a tap, a reaction) folded on top.
 *
 * This painter overload takes the already-decoded [base] + [parts] painters (and an optional [headPainter] to
 * swap the head's sprite, e.g. an expression frame), so the host keeps control of loading / sprite-swapping.
 * The [OGPuppetView] spec overload below loads the sprites for you by resource name — the fully self-contained
 * "pure-lib" path for a puppet with no runtime sprite swaps.
 *
 * Size + aspect: the puppet fills [modifier]'s box; give it a box matching [OGPuppetSpec.aspect] so the base
 * frame isn't letterboxed (then every mover's pivot fraction lines up with the drawn pixels).
 */
@Composable
fun OGPuppetView(
    base: Painter?,
    parts: List<Painter?>,
    spec: OGPuppetSpec,
    modifier: Modifier = Modifier,
    look: Float? = null,
    pose: OGPuppetPose = OGPuppetPose.Idle,
    headPainter: Painter? = null,
    playing: Boolean = true,
) {
    var tSec by remember { mutableStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var start = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { nanos ->
                if (start == 0L) start = nanos
                tSec = (nanos - start) / 1_000_000_000f
            }
        }
    }

    // Everything time-varying is read and applied in the DRAW phase, in one Canvas. The clock read in draw
    // only redraws; nothing about the node's layout or layer changes per frame. (A per-frame graphicsLayer
    // transform here made Compose report a layout change every frame, which, with an accessibility service
    // on, re-walked and re-sorted the app's whole semantics tree about every 100ms.)
    val described = spec.name?.let { name -> modifier.semantics { contentDescription = name } } ?: modifier
    Canvas(described) {
        val t = tSec
        val look01 = OGPuppetRig.effectiveLook(look, t)
        val breathe = OGPuppetRig.figureBreathe(spec, t)
        val float = OGPuppetRig.figureFloat(spec, t)
        val lean = OGPuppetRig.figureLean(spec, look01)
        val bend = OGPuppetRig.figureRotation(spec, t, look01)
        // Grounded puppets pivot about their feet and never lift; flying ones float in place.
        val pivot = Offset(size.width / 2f, if (spec.grounded) size.height else size.height / 2f)
        val s = breathe * pose.scale
        withTransform({
            translate(lean * size.width, (float + pose.dy) * size.height)
            rotate(bend + pose.rot, pivot)
            scale(s, s, pivot)
        }) {
            // The still base (Fit, so each mover's pivot fraction lines up with the pixels), then the movers,
            // each through its rig transform (parents compose in, z = list order).
            base?.let { drawFit(it) }
            val world = OGPuppetRig.worldTransforms(spec, t, look01, size.width, size.height)
            spec.parts.forEachIndexed { i, part ->
                val painter = if (part.head && headPainter != null) headPainter else parts.getOrNull(i)
                painter?.let { withTransform({ transform(world[i].toMatrix()) }) { drawFit(it) } }
            }
        }
    }
}

internal fun OGAffine.toMatrix() = Matrix().also {
    it[0, 0] = a; it[0, 1] = b
    it[1, 0] = c; it[1, 1] = d
    it[3, 0] = tx; it[3, 1] = ty
}

/** Draws [painter] like `Image(contentScale = Fit)` in this scope: scaled to fit, centred. */
private fun DrawScope.drawFit(painter: Painter) {
    val src = painter.intrinsicSize
    if (src.isUnspecified || src.width <= 0f || src.height <= 0f) {
        with(painter) { draw(size) }
        return
    }
    val k = min(size.width / src.width, size.height / src.height)
    val dst = Size(src.width * k, src.height * k)
    translate((size.width - dst.width) / 2f, (size.height - dst.height) / 2f) {
        with(painter) { draw(dst) }
    }
}

/**
 * The self-loading overload: give it a decoded [OGPuppetSpec] and it resolves the base + part sprites by
 * resource name (via the platform image loader) and plays the rig — the fully "pure-lib" path for a puppet
 * with no runtime sprite swaps. For a puppet that swaps a sprite at runtime (e.g. an expression head frame),
 * use the painter overload above and pass the current painters yourself.
 */
@Composable
fun OGPuppetView(
    spec: OGPuppetSpec,
    modifier: Modifier = Modifier,
    look: Float? = null,
    pose: OGPuppetPose = OGPuppetPose.Idle,
    playing: Boolean = true,
) {
    var base by remember(spec.base) { mutableStateOf<Painter?>(null) }
    loadImageFromResource(spec.base) { base = it }
    val parts = remember(spec) { mutableStateListOf<Painter?>().apply { repeat(spec.parts.size) { add(null) } } }
    spec.parts.forEachIndexed { i, part ->
        loadImageFromResource(part.res) { parts[i] = it }
    }
    OGPuppetView(
        base = base, parts = parts, spec = spec, modifier = modifier,
        look = look, pose = pose, headPainter = null, playing = playing,
    )
}
