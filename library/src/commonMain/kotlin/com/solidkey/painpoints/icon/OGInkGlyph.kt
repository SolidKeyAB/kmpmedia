package com.solidkey.painpoints.icon

import com.solidkey.painpoints.shape.OGPoint
import com.solidkey.painpoints.style.roughenVertices
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * One pen stroke of an [OGInkGlyph]: a polyline in the glyph's **unit box** (`0..1` on both axes,
 * y down). [closed] joins the last point back to the first (a ring, a balloon); open strokes keep
 * their two loose ends (an arrow shaft, a cross bar). [fill] paints a closed stroke's interior solid with
 * the ink (a filled dot, a solid speaker body); it has no effect on an open stroke.
 */
data class OGInkStroke(val points: List<OGPoint>, val closed: Boolean = false, val fill: Boolean = false)

/**
 * A **hand-inked icon** as plain data: a few [strokes] in a unit box, drawn with a round pen and
 * roughened per instance (see [inked]) so it matches the library's sketched controls and tiles. The
 * pen's weight and ink body are an [OGInkPenSpec].
 *
 * The companion holds a small standard set of UI glyphs. Your own glyphs are built the same way,
 * from points, so app-specific icons use the same engine:
 * ```
 * val Star = OGInkGlyph.fromGrid(listOf(OGInkStroke(listOf(OGPoint(12f, 3f), ...), closed = true)))
 * ```
 * Draw one with [OGInkIcon], or cache [inked] / [toPath] yourself and draw into your own canvas.
 */
data class OGInkGlyph(val strokes: List<OGInkStroke>) {

    /**
     * The strokes scaled to a [width] × [height] box (pixels), then **roughened** into a hand-drawn
     * line with [roughenVertices]: each edge is split into pieces about [spacing] × min(width, height)
     * long and every vertex is pushed by a fixed pseudo-random offset up to [roughness] ×
     * min(width, height). Splitting by length (not a fixed count) keeps the wobble a gentle hand on
     * long lines and on dense arcs alike. Marks smaller than four times the wobble (a dot) stay clean.
     * Deterministic from [seed]: a different seed is a different hand, the same seed is identical on
     * every platform. `roughness <= 0` = clean geometry. Pure; cache the result.
     */
    fun inked(
        width: Float,
        height: Float,
        roughness: Float = DEFAULT_ROUGHNESS,
        seed: Int = 0,
        spacing: Float = DEFAULT_SPACING,
    ): List<OGInkStroke> {
        val unit = minOf(width, height)
        val amplitude = roughness * unit
        val step = (spacing * unit).coerceAtLeast(1e-3f)
        return strokes.mapIndexed { i, stroke ->
            val scaled = stroke.points.map { OGPoint(it.x * width, it.y * height) }
            if (amplitude <= 0f || scaled.size < 2 || extent(scaled) < amplitude * 4f) return@mapIndexed stroke.copy(points = scaled)
            val edges = if (stroke.closed) scaled.size else scaled.size - 1
            val meanEdge = perimeter(scaled, stroke.closed) / edges
            val detail = (kotlin.math.round(meanEdge / step).toInt() - 1).coerceAtLeast(1)
            // roughenVertices subdivides a CLOSED ring; for an open stroke, drop the points it adds on
            // the closing edge (the last `detail`) so the loose ends stay loose.
            val rough = roughenVertices(scaled, amplitude, detail, seed * 31 + i)
            stroke.copy(points = if (stroke.closed) rough else rough.dropLast(detail))
        }
    }

    companion object {
        /** The default ink roughness: 2.5% of the icon size. */
        const val DEFAULT_ROUGHNESS: Float = 0.025f

        /** The default roughen spacing: a jittered point every ~10% of the icon size. */
        const val DEFAULT_SPACING: Float = 0.1f

        private fun extent(pts: List<OGPoint>): Float =
            maxOf(pts.maxOf { it.x } - pts.minOf { it.x }, pts.maxOf { it.y } - pts.minOf { it.y })

        private fun perimeter(pts: List<OGPoint>, closed: Boolean): Float {
            var sum = 0f
            val n = if (closed) pts.size else pts.size - 1
            for (k in 0 until n) {
                val a = pts[k]; val b = pts[(k + 1) % pts.size]
                sum += kotlin.math.hypot(b.x - a.x, b.y - a.y)
            }
            return sum
        }

        /** Builds a glyph from strokes drawn on a [grid] × [grid] canvas (24 = the usual icon grid). */
        fun fromGrid(strokes: List<OGInkStroke>, grid: Float = 24f): OGInkGlyph =
            OGInkGlyph(strokes.map { s -> s.copy(points = s.points.map { OGPoint(it.x / grid, it.y / grid) }) })

        /** ← A left-pointing arrow. */
        val Back: OGInkGlyph = fromGrid(
            listOf(
                open(19f, 12f, 5f, 12f),
                open(11f, 6f, 5f, 12f, 11f, 18f),
            ),
        )

        /** ✕ A close / dismiss cross. */
        val Close: OGInkGlyph = fromGrid(listOf(open(6f, 6f, 18f, 18f), open(18f, 6f, 6f, 18f)))

        /** ☰ Three bars. */
        val Menu: OGInkGlyph = fromGrid(listOf(open(5f, 7f, 19f, 7f), open(5f, 12f, 19f, 12f), open(5f, 17f, 19f, 17f)))

        /** A speech balloon with a tail at the lower left. */
        val Chat: OGInkGlyph = fromGrid(listOf(OGInkStroke(balloon(), closed = true)))

        /** A speaker with two sound waves (sound on). */
        val Speaker: OGInkGlyph = fromGrid(
            listOf(speakerBody(), OGInkStroke(arc(13f, 12f, 3.5f, -50f, 50f, segments = 2)), OGInkStroke(arc(13f, 12f, 7f, -50f, 50f, segments = 3))),
        )

        /** A speaker crossed by one slash through the whole glyph (sound switched off). */
        val SpeakerOff: OGInkGlyph = fromGrid(listOf(speakerBody(), open(3f, 3f, 21f, 21f)))

        /** A speaker with a small ✕ where the waves would be (muted). */
        val SpeakerMuted: OGInkGlyph = fromGrid(listOf(speakerBody(), open(16f, 9f, 21f, 15f), open(21f, 9f, 16f, 15f)))

        /** ⟳ A clockwise circular arrow (replay / retry). */
        val Replay: OGInkGlyph = fromGrid(replay())

        /** ⓘ A ring with an "i" in it. */
        val Info: OGInkGlyph = fromGrid(
            listOf(
                OGInkStroke(arc(12f, 12f, 8.5f, 0f, 360f, segments = 12).dropLast(1), closed = true),
                open(12f, 11f, 12f, 16.5f),
                open(12f, 7.4f, 12f, 7.6f),
            ),
        )

        /** Every standard glyph by name, e.g. for a data-driven UI or a demo grid. */
        val standard: Map<String, OGInkGlyph> by lazy {
            mapOf(
                "back" to Back, "close" to Close, "menu" to Menu, "chat" to Chat, "speaker" to Speaker,
                "speakerOff" to SpeakerOff, "speakerMuted" to SpeakerMuted, "replay" to Replay, "info" to Info,
            )
        }

        // ── grid-space builders ─────────────────────────────────────────────────────────────────

        private fun open(vararg xy: Float): OGInkStroke =
            OGInkStroke(List(xy.size / 2) { OGPoint(xy[it * 2], xy[it * 2 + 1]) })

        /** Points on a circle arc, angles in degrees, y down (so increasing angle turns clockwise). */
        private fun arc(cx: Float, cy: Float, r: Float, fromDeg: Float, toDeg: Float, segments: Int = 8): List<OGPoint> =
            List(segments + 1) {
                val a = (fromDeg + (toDeg - fromDeg) * it / segments) * (PI.toFloat() / 180f)
                OGPoint(cx + r * cos(a), cy + r * sin(a))
            }

        private fun speakerBody(): OGInkStroke = OGInkStroke(
            listOf(OGPoint(4f, 9f), OGPoint(8f, 9f), OGPoint(13f, 5f), OGPoint(13f, 19f), OGPoint(8f, 15f), OGPoint(4f, 15f)),
            closed = true,
        )

        /** A rounded body (4,5)-(20,16) with a tail dropping from its bottom edge to (7.5,20.5). */
        private fun balloon(): List<OGPoint> {
            val l = 4f; val t = 5f; val r = 20f; val b = 16f; val rad = 3.5f
            return buildList {
                addAll(arc(l + rad, t + rad, rad, 180f, 270f, 2))
                addAll(arc(r - rad, t + rad, rad, 270f, 360f, 2))
                addAll(arc(r - rad, b - rad, rad, 0f, 90f, 2))
                add(OGPoint(12.5f, b)); add(OGPoint(7.5f, 20.5f)); add(OGPoint(9f, b))
                addAll(arc(l + rad, b - rad, rad, 90f, 180f, 2))
            }
        }

        /** A 300° clockwise ring with an arrow head at its open end (upper right). */
        private fun replay(): List<OGInkStroke> {
            val cx = 12f; val cy = 12f; val r = 7f
            val ring = arc(cx, cy, r, 30f, 330f, 10)
            val end = ring.last()
            val a = 330f * (PI.toFloat() / 180f)
            // Clockwise travel direction at the end (tangent for increasing angle, y down).
            val dx = -sin(a); val dy = cos(a)
            val head = 3.6f
            fun wing(turnDeg: Float): OGPoint {
                val t = turnDeg * (PI.toFloat() / 180f)
                val bx = -(dx * cos(t) - dy * sin(t)); val by = -(dx * sin(t) + dy * cos(t))
                return OGPoint(end.x + bx * head, end.y + by * head)
            }
            return listOf(OGInkStroke(ring), OGInkStroke(listOf(wing(35f), end, wing(-35f))))
        }
    }
}
