package com.solidkey.painpoints.icon

import androidx.compose.ui.graphics.Path
import com.solidkey.painpoints.shape.OGPoint
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * The **pen** an [OGInkGlyph] is drawn with: plain `@Serializable` data, so a designer or a model can
 * author an icon's weight as JSON (`OGInkGlyphs.decodePen`) next to its strokes.
 *
 * With `body = 0` the pen is an even round nib (a classic line icon). Raising [body] gives the strokes an
 * inked body: they swell in the middle, thin toward loose ends and both edges waver on their own, the way
 * a filled hand-lettered glyph looks. That is what lets an icon sit beside filled, roughened text (such as
 * `OGStyledText`) at the same visual weight. Closed strokes marked `fill` are filled solid with the ink.
 *
 * @param width the pen width as a fraction of the icon size (`0.09` = a light line icon, `0.14..0.18` bold).
 * @param roughness how shaky the hand is, as a fraction of the icon size (`0` = clean geometry).
 * @param body `0..1`: how much the stroke width varies along and across the line (`0` = even nib).
 */
@Serializable
data class OGInkPenSpec(
    val width: Float = 0.09f,
    val roughness: Float = OGInkGlyph.DEFAULT_ROUGHNESS,
    val body: Float = 0f,
) {
    companion object {
        /** A heavy inked pen that reads like bold filled lettering. */
        val Bold: OGInkPenSpec = OGInkPenSpec(width = 0.13f, body = 0.7f)
    }
}

/**
 * The glyph [inked] into a [width] × [height] box, offset by ([dx], [dy]), as **filled** outlines drawn
 * with [pen] whose nib is [penPx] pixels wide: each stroke becomes a variable-width ribbon with round ends
 * and joins, and every `fill` closed stroke adds its solid interior. All outlines share one winding, so
 * filling them together (non-zero) gives their union. Pure and deterministic from [seed]; cache it.
 */
fun OGInkGlyph.inkOutlines(
    width: Float,
    height: Float,
    penPx: Float,
    pen: OGInkPenSpec = OGInkPenSpec(),
    seed: Int = 0,
    dx: Float = 0f,
    dy: Float = 0f,
): List<List<OGPoint>> {
    val body = pen.body.coerceIn(0f, 1f)
    val out = ArrayList<List<OGPoint>>()
    inked(width, height, pen.roughness, seed).forEachIndexed { index, stroke ->
        val pts = stroke.points.map { OGPoint(it.x + dx, it.y + dy) }
        if (pts.isEmpty()) return@forEachIndexed
        if (stroke.fill && stroke.closed && pts.size >= 3) out += oriented(pts)
        val ring = if (stroke.closed && pts.size > 2) pts + pts[0] else pts
        val half = halfWidths(ring, stroke.closed, penPx / 2f, body, Random(seed * 131 + index))
        for (i in ring.indices) out += disc(ring[i], half[i])
        for (i in 0 until ring.size - 1) segment(ring[i], ring[i + 1], half[i], half[i + 1])?.let { out += it }
    }
    return out
}

/** [inkOutlines] as one [Path] to fill with the ink colour. Allocates: build once, cache, fill per frame. */
fun OGInkGlyph.toInkPath(
    width: Float,
    height: Float,
    penPx: Float,
    pen: OGInkPenSpec = OGInkPenSpec(),
    seed: Int = 0,
    dx: Float = 0f,
    dy: Float = 0f,
): Path = Path().apply {
    for (poly in inkOutlines(width, height, penPx, pen, seed, dx, dy)) {
        moveTo(poly[0].x, poly[0].y)
        for (i in 1 until poly.size) lineTo(poly[i].x, poly[i].y)
        close()
    }
}

/**
 * Half the nib width at each vertex. An open stroke swells toward its middle and thins toward its
 * loose ends; on top, the width breathes slowly along the line (a smooth wave with a per-stroke random
 * phase, whole cycles around a closed ring so it joins up). Both scale with [body]; `0` = even.
 */
private fun halfWidths(pts: List<OGPoint>, closed: Boolean, half: Float, body: Float, rnd: Random): FloatArray {
    val n = pts.size
    val along = FloatArray(n)
    for (i in 1 until n) along[i] = along[i - 1] + hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
    val total = along[n - 1]
    val phase = rnd.nextFloat() * 2f * PI.toFloat()
    val cycles = if (closed) 2f else 1.3f
    return FloatArray(n) { i ->
        val u = if (total > 0f) along[i] / total else 0.5f
        val swell = if (closed) 0f else SWELL * sin(PI.toFloat() * u) - THIN_ENDS
        val wobble = WOBBLE * sin(2f * PI.toFloat() * cycles * u + phase)
        half * (1f + body * (swell + wobble)).coerceAtLeast(0.3f)
    }.also { if (closed && n > 1) it[n - 1] = it[0] } // the ring's repeated start keeps one width
}

private const val SWELL = 0.4f
private const val THIN_ENDS = 0.22f
private const val WOBBLE = 0.16f

/** The widest nib this pen draws, as a multiple of its even width (for insetting inside a box). */
internal fun OGInkPenSpec.maxSwell(): Float = 1f + body.coerceIn(0f, 1f) * (SWELL - THIN_ENDS + WOBBLE)

/** A round nib print: a 12-gon of radius [r] around [c], in the shared winding. */
private fun disc(c: OGPoint, r: Float): List<OGPoint> =
    List(12) { k ->
        val a = k * (2f * PI.toFloat() / 12f)
        OGPoint(c.x + r * cos(a), c.y + r * sin(a))
    }

/** The quad joining two nib prints of half-widths [ha] / [hb], in the shared winding; null if a == b. */
private fun segment(a: OGPoint, b: OGPoint, ha: Float, hb: Float): List<OGPoint>? {
    val len = hypot(b.x - a.x, b.y - a.y)
    if (len < 1e-4f) return null
    val nx = -(b.y - a.y) / len
    val ny = (b.x - a.x) / len
    return oriented(
        listOf(
            OGPoint(a.x + nx * ha, a.y + ny * ha),
            OGPoint(b.x + nx * hb, b.y + ny * hb),
            OGPoint(b.x - nx * hb, b.y - ny * hb),
            OGPoint(a.x - nx * ha, a.y - ny * ha),
        ),
    )
}

/** [pts] reversed if needed so its signed (shoelace) area is positive: the winding [disc] uses. */
internal fun oriented(pts: List<OGPoint>): List<OGPoint> = if (signedArea(pts) < 0f) pts.asReversed() else pts

internal fun signedArea(pts: List<OGPoint>): Float {
    var s = 0f
    for (i in pts.indices) {
        val p = pts[i]; val q = pts[(i + 1) % pts.size]
        s += p.x * q.y - q.x * p.y
    }
    return s / 2f
}
