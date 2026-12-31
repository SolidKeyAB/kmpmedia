package com.solidkey.painpoints.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.hypot

/** How [OGScreenTransition] reveals the incoming screen. */
enum class OGTransitionKind {
    /** The new screen fades in over the old one. */
    DISSOLVE,
    /** A straight edge sweeps left → right, revealing the new screen behind it. */
    WIPE,
    /** A slanted edge sweeps diagonally across (the anime "slash" cut). */
    DIAGONAL_WIPE,
    /** A circle opens from [OGScreenTransition]'s `center` until it covers the screen. */
    IRIS,
}

/**
 * Cross-cut between screens with a game-style transition. Like Compose's `Crossfade`: whenever
 * [targetState] changes, the old [content] keeps drawing underneath while the new one is revealed by
 * [kind] over [durationMs]. A change in the middle of a transition starts a fresh one from the
 * screen currently shown.
 *
 * Shape reveals are a clip path on the incoming screen (no shader, every platform), reusing one
 * [Path] — nothing is allocated per frame, and the running animation only redraws (it never
 * recomposes the two screens).
 *
 * @param center iris origin as a fraction of the box (`0.5, 0.5` = middle) — e.g. the tapped tile.
 */
@Composable
fun <T> OGScreenTransition(
    targetState: T,
    modifier: Modifier = Modifier,
    kind: OGTransitionKind = OGTransitionKind.IRIS,
    durationMs: Int = 450,
    center: Offset = Offset(0.5f, 0.5f),
    content: @Composable (T) -> Unit,
) {
    var shown by remember { mutableStateOf(targetState) }
    var previous by remember { mutableStateOf<T?>(null) }
    val progress = remember { Animatable(1f) }
    val path = remember { Path() }

    LaunchedEffect(targetState) {
        if (targetState == shown) return@LaunchedEffect
        previous = shown
        shown = targetState
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
        previous = null
    }

    Box(modifier) {
        previous?.let { old -> key(old) { content(old) } }
        // progress is read only inside the layer / draw lambdas, so a running transition redraws
        // without recomposing either screen.
        val reveal = if (previous == null) Modifier else when (kind) {
            OGTransitionKind.DISSOLVE -> Modifier.graphicsLayer { alpha = progress.value }
            else -> Modifier.drawWithContent {
                ogTransitionReveal(path, kind, progress.value, size, center)
                clipPath(path) { this@drawWithContent.drawContent() }
            }
        }
        Box(reveal) { key(shown) { content(shown) } }
    }
}

/**
 * How far a shape transition has travelled at [progress] `0..1` over [size], in pixels: the wipe edge
 * x, the diagonal edge's top x, or the iris radius. `0` reveals nothing and `1` exactly covers the box
 * (the iris reaches the farthest corner; the diagonal clears the bottom-right corner). Pure, testable.
 */
internal fun ogTransitionReach(kind: OGTransitionKind, progress: Float, size: Size, center: Offset): Float {
    val p = progress.coerceIn(0f, 1f)
    val w = size.width
    val h = size.height
    return when (kind) {
        OGTransitionKind.DISSOLVE, OGTransitionKind.WIPE -> w * p
        OGTransitionKind.DIAGONAL_WIPE -> p * (w + h * DIAGONAL_SLANT)
        OGTransitionKind.IRIS -> {
            val cx = center.x * w
            val cy = center.y * h
            p * maxOf(hypot(cx, cy), hypot(w - cx, cy), hypot(cx, h - cy), hypot(w - cx, h - cy))
        }
    }
}

/** Fill [path] with the region a shape transition has revealed (see [ogTransitionReach]). */
private fun ogTransitionReveal(path: Path, kind: OGTransitionKind, progress: Float, size: Size, center: Offset) {
    path.reset()
    val reach = ogTransitionReach(kind, progress, size, center)
    val w = size.width
    val h = size.height
    when (kind) {
        OGTransitionKind.DISSOLVE -> path.addRect(Rect(0f, 0f, w, h))
        OGTransitionKind.WIPE -> path.addRect(Rect(0f, 0f, reach, h))
        OGTransitionKind.DIAGONAL_WIPE -> {
            // The edge runs from (reach, 0) down-left to (reach − h·slant, h).
            path.moveTo(0f, 0f)
            path.lineTo(reach, 0f)
            path.lineTo(reach - h * DIAGONAL_SLANT, h)
            path.lineTo(0f, h)
            path.close()
        }
        OGTransitionKind.IRIS -> {
            val cx = center.x * w
            val cy = center.y * h
            path.addOval(Rect(cx - reach, cy - reach, cx + reach, cy + reach))
        }
    }
}

private const val DIAGONAL_SLANT = 0.35f
