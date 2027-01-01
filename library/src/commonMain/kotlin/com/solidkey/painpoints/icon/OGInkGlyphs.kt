package com.solidkey.painpoints.icon

import com.solidkey.painpoints.ai.OGAiVector
import com.solidkey.painpoints.ai.OGPointSpec
import com.solidkey.painpoints.shape.OGPoint
import kotlinx.serialization.Serializable

/**
 * The **codec** for [OGInkGlyph]: a designer or a model draws an icon as JSON strokes on a grid (24 by
 * default, the usual icon grid), and it decodes straight into a glyph for [OGInkIcon]. Same lenient JSON
 * as the other data layers (tolerant of code fences, prose and unknown keys). No network, no AI SDK.
 *
 * ```
 * {"strokes":[{"points":[[12,3],[15,9],[21,10],[16.5,14.5],[18,21],[12,17.5],[6,21],[7.5,14.5],[3,10],[9,9]],"closed":true}]}
 * ```
 */
object OGInkGlyphs {
    /** The shared lenient JSON config. */
    val json get() = OGAiVector.json

    @Serializable
    private data class StrokeJson(val points: List<OGPointSpec> = emptyList(), val closed: Boolean = false, val fill: Boolean = false)

    @Serializable
    private data class GlyphJson(val strokes: List<StrokeJson> = emptyList())

    /**
     * Decode a JSON glyph drawn on a [grid] × [grid] canvas. Strokes with fewer than 2 points are
     * dropped. Throws on malformed input or when no stroke is left.
     */
    fun decodeGlyph(text: String, grid: Float = 24f): OGInkGlyph {
        val raw = json.decodeFromString(GlyphJson.serializer(), OGAiVector.extractJson(text))
        val strokes = raw.strokes.filter { it.points.size >= 2 }.map { s ->
            OGInkStroke(s.points.map { OGPoint(it.x.coerceIn(0f, grid), it.y.coerceIn(0f, grid)) }, s.closed, s.fill)
        }
        require(strokes.isNotEmpty()) { "A glyph needs at least one stroke with 2+ points" }
        return OGInkGlyph.fromGrid(strokes, grid)
    }

    /** [decodeGlyph] but `null` instead of throwing. */
    fun decodeGlyphOrNull(text: String, grid: Float = 24f): OGInkGlyph? = runCatching { decodeGlyph(text, grid) }.getOrNull()

    /** Serialize a glyph to JSON on a [grid] × [grid] canvas (coordinates rounded to 0.01). */
    fun encode(glyph: OGInkGlyph, grid: Float = 24f): String = json.encodeToString(
        GlyphJson.serializer(),
        GlyphJson(
            glyph.strokes.map { s ->
                StrokeJson(s.points.map { OGPointSpec(round2(it.x * grid), round2(it.y * grid)) }, s.closed, s.fill)
            },
        ),
    )

    /** Decode an [OGInkPenSpec] (e.g. `{"width":0.15,"body":0.7}`); unknown keys are ignored. Throws on malformed input. */
    fun decodePen(text: String): OGInkPenSpec = json.decodeFromString(OGInkPenSpec.serializer(), OGAiVector.extractJson(text))

    /** [decodePen] but `null` instead of throwing. */
    fun decodePenOrNull(text: String): OGInkPenSpec? = runCatching { decodePen(text) }.getOrNull()

    /** Serialize a pen to JSON. */
    fun encodePen(pen: OGInkPenSpec): String = json.encodeToString(OGInkPenSpec.serializer(), pen)

    private fun round2(v: Float): Float = kotlin.math.round(v * 100f) / 100f

    /**
     * A ready-to-send instruction constraining a model to draw one icon as the glyph JSON [decodeGlyph]
     * expects (24 grid). Pass the model's reply to [decodeGlyph].
     *
     * @param instruction the natural-language ask, e.g. "a trophy".
     */
    fun glyphPrompt(instruction: String): String = """
        You output ONLY a JSON object describing one line icon for the KMPMedia library. The icon is
        drawn with a round pen on a 24 x 24 grid (x right, y down, 0..24), like a classic line-icon set:
        a few simple strokes, about 2 units from the edges, no text.

        Schema:
        {"strokes":[{"points":[[x,y],[x,y], ...], "closed": <bool (false): join the last point to the first>,
                     "fill": <bool (false): paint a closed stroke's inside solid, e.g. a dot or a solid body>}]}

        Keep it to 1..6 strokes and at most ~30 points in total. Use a closed stroke for an outline
        (a ring, a box) and open strokes for lines (an arrow shaft, a cross bar). Approximate curves with
        8..12 points.

        Examples:
        ← back arrow: {"strokes":[{"points":[[19,12],[5,12]]},{"points":[[11,6],[5,12],[11,18]]}]}
        ✕ close:      {"strokes":[{"points":[[6,6],[18,18]]},{"points":[[18,6],[6,18]]}]}

        Output the JSON only, with no prose and no markdown fences.

        Task: $instruction
    """.trimIndent()
}
