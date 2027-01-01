package com.solidkey.painpoints.control

import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.solidkey.painpoints.shape.OGPoint
import com.solidkey.painpoints.style.inkOutline

/** Which side of an [OGBalloonSpec] body a [OGBalloonTail] sticks out of. Absolute (not flipped in RTL),
 *  like the popup coordinates an [OGPopover] aims it with. */
enum class OGBalloonEdge { Top, Bottom, Left, Right }

/**
 * The pointer of a speech balloon: a triangle of base [width] sticking [length] out of [edge], its tip
 * at [position] along that edge (`0` = left / top, `1` = right / bottom of the whole box; clamped so
 * the tail never runs into a rounded corner).
 */
data class OGBalloonTail(
    val edge: OGBalloonEdge = OGBalloonEdge.Bottom,
    val position: Float = 0.25f,
    val length: Dp = 12.dp,
    val width: Dp = 16.dp,
)

/**
 * A **hand-inked balloon frame**: a rounded body with an inked rim and an optional [tail]. With a tail
 * it is a speech bubble or the frame of an [OGPopover]; with `tail = null` it is a plain inked
 * **panel** for dialogs, cards and banners. One primitive for all three.
 *
 * @param fill the body colour (cream by default).
 * @param rimColor the ink colour of the outline.
 * @param rimWidth the pen width of the outline.
 * @param cornerRadius the body's corner radius.
 * @param tail the pointer, or `null` for a tail-less panel.
 * @param wobble how far the rim strays from the clean shape (`0.dp` = crisp).
 * @param wavelength how long one wobble is along the rim.
 * @param padding the content inset inside the body (the tail side gets the tail length on top).
 * @param seed varies the rim so repeated balloons don't look stamped.
 */
data class OGBalloonSpec(
    val fill: Color = Color(0xFFFFF8E7),
    val rimColor: Color = Color(0xFF3B2A1A),
    val rimWidth: Dp = 2.dp,
    val cornerRadius: Dp = 14.dp,
    val tail: OGBalloonTail? = OGBalloonTail(),
    val wobble: Dp = 1.2.dp,
    val wavelength: Dp = 18.dp,
    val padding: Dp = 12.dp,
    val seed: Int = 0,
)

/**
 * Draws an [OGBalloonSpec] frame behind the content and insets the content by [OGBalloonSpec.padding]
 * (plus the tail length on the tail side). The inked outline is built once per size.
 * `Modifier.ogBalloon(OGBalloonSpec(tail = null))` is an inked dialog panel.
 */
fun Modifier.ogBalloon(spec: OGBalloonSpec = OGBalloonSpec()): Modifier {
    val t = spec.tail
    val tailLen = t?.length ?: 0.dp
    return this
        .drawWithCache {
            val path = ogBalloonPath(size, spec)
            onDrawBehind { drawOGBalloon(path, spec) }
        }
        .absolutePadding(
            left = spec.padding + if (t?.edge == OGBalloonEdge.Left) tailLen else 0.dp,
            top = spec.padding + if (t?.edge == OGBalloonEdge.Top) tailLen else 0.dp,
            right = spec.padding + if (t?.edge == OGBalloonEdge.Right) tailLen else 0.dp,
            bottom = spec.padding + if (t?.edge == OGBalloonEdge.Bottom) tailLen else 0.dp,
        )
}

/** The balloon outline for a box of [size] pixels as a closed [Path]. Allocates: build once, cache. */
fun Density.ogBalloonPath(size: Size, spec: OGBalloonSpec): Path {
    val t = spec.tail
    val inset = spec.rimWidth.toPx() / 2f + spec.wobble.toPx()
    val pts = ogBalloonOutline(
        width = size.width,
        height = size.height,
        cornerRadius = spec.cornerRadius.toPx(),
        inset = inset,
        tailEdge = t?.edge,
        tailPosition = t?.position ?: 0f,
        tailLength = t?.length?.toPx() ?: 0f,
        tailWidth = t?.width?.toPx() ?: 0f,
        wobble = spec.wobble.toPx(),
        wavelength = spec.wavelength.toPx(),
        seed = spec.seed,
    )
    return pts.toClosedPath()
}

/** Fills [path] with the spec's fill and inks its rim. Pair with a cached [ogBalloonPath]. */
fun DrawScope.drawOGBalloon(path: Path, spec: OGBalloonSpec) {
    drawPath(path, spec.fill)
    if (spec.rimWidth > 0.dp) {
        drawPath(path, spec.rimColor, style = Stroke(spec.rimWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * The balloon outline in pixels, clockwise: a rounded body filling the `width × height` box minus
 * [tailLength] on [tailEdge] (and [inset] all round), with the tail spliced into that edge, then
 * inked with [inkOutline]. `tailEdge = null` = no tail (a panel). Pure + deterministic from [seed].
 */
fun ogBalloonOutline(
    width: Float,
    height: Float,
    cornerRadius: Float,
    inset: Float,
    tailEdge: OGBalloonEdge?,
    tailPosition: Float,
    tailLength: Float,
    tailWidth: Float,
    wobble: Float,
    wavelength: Float,
    seed: Int,
): List<OGPoint> {
    val l = inset + if (tailEdge == OGBalloonEdge.Left) tailLength else 0f
    val t = inset + if (tailEdge == OGBalloonEdge.Top) tailLength else 0f
    val r = width - inset - if (tailEdge == OGBalloonEdge.Right) tailLength else 0f
    val b = height - inset - if (tailEdge == OGBalloonEdge.Bottom) tailLength else 0f
    if (r - l <= 0f || b - t <= 0f) return emptyList()
    val steps = 8
    // roundedRectOutline insets from (0,0); shift it to the body's top-left.
    val body = roundedRectOutline(r - l, b - t, cornerRadius, 0f, steps).map { OGPoint(it.x + l, it.y + t) }
    val rad = cornerRadius.coerceIn(0f, minOf(r - l, b - t) / 2f)
    val outline = if (tailEdge == null || tailLength <= 0f || tailWidth <= 0f) {
        body
    } else {
        val perArc = steps + 1
        val horizontal = tailEdge == OGBalloonEdge.Top || tailEdge == OGBalloonEdge.Bottom
        val lo = (if (horizontal) l else t) + rad
        val hi = (if (horizontal) r else b) - rad
        val half = (tailWidth / 2f).coerceAtMost(((hi - lo) / 2f).coerceAtLeast(0f))
        val full = if (horizontal) width else height
        val c = (tailPosition.coerceIn(0f, 1f) * full).coerceIn(lo + half, (hi - half).coerceAtLeast(lo + half))
        // Body order: TL arc, top edge, TR arc, right edge, BR arc, bottom edge, BL arc, left edge.
        val (after, tail) = when (tailEdge) {
            OGBalloonEdge.Top -> perArc to listOf(OGPoint(c - half, t), OGPoint(c, t - tailLength), OGPoint(c + half, t))
            OGBalloonEdge.Right -> 2 * perArc to listOf(OGPoint(r, c - half), OGPoint(r + tailLength, c), OGPoint(r, c + half))
            OGBalloonEdge.Bottom -> 3 * perArc to listOf(OGPoint(c + half, b), OGPoint(c, b + tailLength), OGPoint(c - half, b))
            OGBalloonEdge.Left -> 4 * perArc to listOf(OGPoint(l, c + half), OGPoint(l - tailLength, c), OGPoint(l, c - half))
        }
        body.subList(0, after) + tail + body.subList(after, body.size)
    }
    return inkOutline(outline, closed = true, amplitude = wobble, wavelength = wavelength, seed = seed)
}
