package com.solidkey.painpoints.stage

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The stage player draws each layer's transform in the DRAW phase (see OGStageView), so Compose's own
// hit testing no longer sees where a layer is drawn. Tappable layers are hit-tested here instead: one
// pointer handler maps the touch back through each layer's current drawn transform, topmost first, and
// otherwise follows `detectTapGestures(onTap = …)` step for step, so taps behave exactly as they did when
// every tappable layer carried its own transformed pointerInput.

/**
 * Evaluate [layer]'s drawn transform at absolute [timeMs], with the tap [reaction] folded in, for a
 * [w] × [h] stage box: translation in pixels, uniform scale and rotation (degrees, clockwise) about the
 * box centre. The draw pass and the hit test both read it from here, so they can never disagree.
 */
internal inline fun <R> stageLayerPose(
    layer: OGStageLayer,
    timeMs: Long,
    reaction: OGReactionTransform,
    w: Float,
    h: Float,
    block: (tx: Float, ty: Float, scale: Float, rotationDeg: Float) -> R,
): R = block(
    (layer.x.valueAt(timeMs) + reaction.txAdd) * w,
    (layer.y.valueAt(timeMs) + reaction.tyAdd) * h,
    layer.scale.valueAt(timeMs) * reaction.scaleMul,
    layer.rotationDeg.valueAt(timeMs) + reaction.rotationAdd,
)

/**
 * Map the stage-box point ([x], [y]) back into a layer's own box coordinates, through the inverse of the
 * drawn transform (translate by ([tx], [ty]), rotate [rotationDeg] and scale [scale] about the centre of
 * the [w] × [h] box, the same order as a `graphicsLayer`). [Offset.Unspecified] when the transform cannot
 * be inverted (zero scale), i.e. the layer covers no area.
 */
internal fun stageLayerLocalPoint(
    x: Float,
    y: Float,
    tx: Float,
    ty: Float,
    scale: Float,
    rotationDeg: Float,
    w: Float,
    h: Float,
): Offset {
    if (scale == 0f) return Offset.Unspecified
    val cx = w / 2f
    val cy = h / 2f
    val dx = x - tx - cx
    val dy = y - ty - cy
    val rad = -rotationDeg * (PI.toFloat() / 180f)
    val c = cos(rad)
    val s = sin(rad)
    return Offset(cx + (dx * c - dy * s) / scale, cy + (dx * s + dy * c) / scale)
}

/**
 * The index (into [layers]) of the topmost tappable layer whose drawn box contains the stage-box point
 * ([x], [y]), or `-1`. Only layers in [visible] (back-to-front indices) that carry an
 * [OGStageLayer.onTap] take part, so taps fall through inert layers to an interactive one behind, as
 * before. Containment matches Compose's pointer hit test (`0 <= p < size` in the layer's own box).
 */
internal fun stageTopmostTappable(
    layers: List<OGStageLayer>,
    visible: List<Int>,
    timeMs: Long,
    w: Float,
    h: Float,
    x: Float,
    y: Float,
    reactionOf: (layerId: String) -> OGReactionTransform,
): Int {
    for (k in visible.indices.reversed()) {
        val i = visible[k]
        val layer = layers[i]
        if (layer.onTap == null) continue
        val p = stageLayerPose(layer, timeMs, reactionOf(layer.id), w, h) { tx, ty, s, rot ->
            stageLayerLocalPoint(x, y, tx, ty, s, rot, w, h)
        }
        if (p.isSpecified && p.x >= 0f && p.y >= 0f && p.x < w && p.y < h) return i
    }
    return -1
}

/** Whether the stage-box point lies outside [layer]'s drawn box, by `PointerInputChange.isOutOfBounds`'
 *  rule (edges inclusive). Used to cancel a tap that slides off its layer. */
internal fun stageLayerOutOfBounds(
    layer: OGStageLayer,
    timeMs: Long,
    reaction: OGReactionTransform,
    w: Float,
    h: Float,
    x: Float,
    y: Float,
): Boolean {
    val p = stageLayerPose(layer, timeMs, reaction, w, h) { tx, ty, s, rot ->
        stageLayerLocalPoint(x, y, tx, ty, s, rot, w, h)
    }
    return !p.isSpecified || p.x < 0f || p.x > w || p.y < 0f || p.y > h
}

/** What the tap handler needs from the player: where the stage box is, which tappable layer sits under a
 *  point right now, whether a point has left a layer, and what to do when a layer is tapped. */
internal interface OGStageTapTarget {
    /** The stage box's coordinates (the layers' common parent), or `null` before it is placed. */
    val stageCoordinates: LayoutCoordinates?

    /** Topmost tappable layer index under the stage-box point, or `-1`. */
    fun layerAt(x: Float, y: Float, stageSize: IntSize): Int

    /** True when the stage-box point lies outside layer [index]'s drawn box. */
    fun outside(index: Int, x: Float, y: Float, stageSize: IntSize): Boolean

    /** Layer [index] was tapped. */
    fun tap(index: Int)
}

/** Installs the stage's single tap handler. See [OGStageTapNode]. */
internal fun Modifier.ogStageTaps(target: OGStageTapTarget): Modifier = this then OGStageTapElement(target)

private data class OGStageTapElement(val target: OGStageTapTarget) : ModifierNodeElement<OGStageTapNode>() {
    override fun create() = OGStageTapNode(target)
    override fun update(node: OGStageTapNode) {
        node.target = target
    }
}

/**
 * The tap handler, placed on the player's outermost node. It shares pointer input with siblings: before,
 * a tap that missed every tappable layer hit no pointer node at all and reached whatever the host drew
 * behind the player, and sharing keeps that so. When a layer IS hit the down is consumed in the Initial
 * pass, so anything behind sees it already consumed (as it did when the layer's own handler won the hit
 * test) whatever order shared siblings are dispatched in.
 */
private class OGStageTapNode(var target: OGStageTapTarget) : DelegatingNode(), PointerInputModifierNode {

    private val input = delegate(SuspendingPointerInputModifierNode {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
            val hit = toStage(down.position)
                ?.takeIf { (p, size) -> p.x >= 0f && p.y >= 0f && p.x < size.width && p.y < size.height }
                ?.let { (p, size) -> target.layerAt(p.x, p.y, size) } ?: -1
            if (hit < 0) return@awaitEachGesture
            down.consume()
            // detectTapGestures' waitForUpOrCancellation, with "out of bounds" judged in the hit layer's
            // drawn box rather than this node's.
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.isDownOf(down.id)) continue // the down's own Main pass, already handled
                if (event.changes.all { it.changedToUp() }) {
                    event.changes[0].consume()
                    target.tap(hit)
                    break
                }
                if (event.changes.any { it.isConsumed || leftLayer(hit, it.position) }) break
                val final = awaitPointerEvent(PointerEventPass.Final)
                if (final.changes.any { it.isConsumed }) break
            }
        }
    })

    private fun PointerEvent.isDownOf(id: PointerId) =
        changes.any { it.id == id && it.changedToDownIgnoreConsumed() }

    private fun leftLayer(index: Int, position: Offset): Boolean {
        val (p, size) = toStage(position) ?: return true
        return target.outside(index, p.x, p.y, size)
    }

    /** This node's [position] in the stage box's coordinates, with the stage size; `null` before the stage
     *  box is placed. The hit test also requires the point to be inside the stage box, which clips its
     *  layers (Compose's hit test honoured that clip); the slide-off check does not (neither did Compose's). */
    private fun toStage(position: Offset): Pair<Offset, IntSize>? {
        val stage = target.stageCoordinates?.takeIf { it.isAttached } ?: return null
        return stage.localPositionOf(requireLayoutCoordinates(), position) to stage.size
    }

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) =
        input.onPointerEvent(pointerEvent, pass, bounds)

    override fun onCancelPointerInput() = input.onCancelPointerInput()

    override fun sharePointerInputWithSiblings(): Boolean = true
}
