package com.solidkey.painpoints.control

import com.solidkey.painpoints.ai.OGAiVector
import com.solidkey.painpoints.ai.OGFillSpec
import com.solidkey.painpoints.ai.OGPointSpec
import com.solidkey.painpoints.ai.OGStopSpec
import com.solidkey.painpoints.icon.OGInkGlyph
import com.solidkey.painpoints.icon.OGInkStroke
import com.solidkey.painpoints.shape.OGPoint
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The **skin** of an [OGSlider]: a serializable, designer- or model-authorable description of its look.
 * The behaviour (tap, drag, snap, accessibility) stays in the composable; everything here is data that
 * can live in a `.slider` JSON pack, round-tripped by [OGSliders]. For a look this can't express, pass
 * the composable's `track` / `thumb` draw slots instead.
 *
 * Sizes are in `dp`; colours are SVG colour strings (`#RRGGBB`, `#AARRGGBB`, `rgb()`, names) or theme
 * roles such as `"@accent"` (see `OGColorRoles`); an unparseable colour draws transparent, as in the
 * SVG renderer.
 */
@Serializable
data class OGSliderSpec(
    /** The touch height in `dp` (44 = the minimum comfortable target). */
    val height: Float = 44f,
    val track: OGSliderTrackSpec = OGSliderTrackSpec(),
    val thumb: OGSliderThumbSpec = OGSliderThumbSpec(),
    /** The hand-drawn rims on the track and thumb; `null` = crisp, no rims. */
    val ink: OGSliderInkSpec? = OGSliderInkSpec(),
    /** Draw a tick at every snap point when the slider has `steps`. */
    val ticks: Boolean = false,
    /** How much the thumb grows while held (`0.18` = 18% wider). */
    val pressScale: Float = 0.18f,
    /** Opacity of the whole slider when disabled. */
    val disabledAlpha: Float = 0.45f,
)

/** The track: a bar of [thickness] with ends from square (`roundness = 0`) to pill (`1`). */
@Serializable
data class OGSliderTrackSpec(
    val thickness: Float = 10f,
    val roundness: Float = 1f,
    /** The empty part. */
    val color: String = "#E8DCC0",
    /** The part up to the value (used when [fill] is null). */
    val fillColor: String = "#54A69B",
    /** Optional gradient spanning the whole track, revealed up to the value (e.g. cold to hot). */
    val fill: OGFillSpec? = null,
)

/**
 * The thumb: [shape] is `circle` | `pill` | `square` | `diamond` | `polygon` | `glyph` | `none`.
 * `polygon` uses [points] (a closed outline in a `0..1` box, e.g. a star); `glyph` draws the named
 * [OGInkGlyph.standard] glyph in the ink colour (no body); `none` = a track-only meter.
 */
@Serializable
data class OGSliderThumbSpec(
    val shape: String = "circle",
    val size: Float = 24f,
    val color: String = "#FFF8E7",
    val points: List<OGPointSpec>? = null,
    val glyph: String? = null,
)

/** Ink for the rims: pen [width] and how far ([wobble]) and how often ([wavelength]) it strays, in `dp`. */
@Serializable
data class OGSliderInkSpec(
    val color: String = "#3B2A1A",
    val width: Float = 2f,
    val wobble: Float = 0.8f,
    val wavelength: Float = 16f,
)

/** Half the thumb's width in the thumb's own units (a pill is wider than it is tall). Pure. */
internal fun OGSliderThumbSpec.halfWidthFactor(): Float = if (shape.trim().lowercase() == "pill") 0.7f else 0.5f

/**
 * The thumb's outline strokes for a thumb [size] pixels tall, centred on `(0, 0)`. Closed strokes are
 * filled with the thumb colour and inked; open strokes (a glyph) are inked only. Empty for `none` or an
 * unusable polygon / glyph. Pure.
 */
fun ogSliderThumbOutline(spec: OGSliderThumbSpec, size: Float): List<OGInkStroke> {
    val r = size / 2f
    fun ring(n: Int, rx: Float, ry: Float, phase: Float = 0f) = List(n) {
        val a = phase + it * (2f * PI.toFloat() / n)
        OGPoint(cos(a) * rx, sin(a) * ry)
    }
    return when (spec.shape.trim().lowercase()) {
        "circle" -> listOf(OGInkStroke(ring(32, r, r), closed = true))
        "pill" -> listOf(OGInkStroke(roundedRectOutline(size * 1.4f, size, r, 0f, 8).map { OGPoint(it.x - size * 0.7f, it.y - r) }, closed = true))
        "square" -> listOf(OGInkStroke(roundedRectOutline(size, size, size * 0.22f, 0f, 6).map { OGPoint(it.x - r, it.y - r) }, closed = true))
        "diamond" -> listOf(OGInkStroke(ring(4, r, r, -PI.toFloat() / 2f), closed = true))
        "polygon" -> spec.points?.takeIf { it.size >= 3 }
            ?.let { pts -> listOf(OGInkStroke(pts.map { OGPoint((it.x - 0.5f) * size, (it.y - 0.5f) * size) }, closed = true)) }
            .orEmpty()
        "glyph" -> spec.glyph?.let { OGInkGlyph.standard[it] }
            ?.strokes?.map { s -> OGInkStroke(s.points.map { OGPoint((it.x - 0.5f) * size, (it.y - 0.5f) * size) }, s.closed) }
            .orEmpty()
        else -> emptyList()
    }
}

/**
 * The **codec** for [OGSliderSpec]: decode a JSON `.slider` pack (designer- or model-authored), encode
 * one back, and build a prompt that constrains a model to emit a valid slider skin. Same lenient JSON
 * as [OGControls] (tolerant of code fences, prose and unknown keys). No network, no AI SDK.
 */
object OGSliders {
    /** The shared lenient JSON config. */
    val json get() = OGAiVector.json

    /** Decode a JSON slider pack. Throws on malformed input. */
    fun decodeSpec(text: String): OGSliderSpec =
        json.decodeFromString(OGSliderSpec.serializer(), OGAiVector.extractJson(text))

    /** [decodeSpec] but `null` instead of throwing. */
    fun decodeSpecOrNull(text: String): OGSliderSpec? = runCatching { decodeSpec(text) }.getOrNull()

    /** Serialize a slider pack to JSON (compact; defaults omitted). */
    fun encode(spec: OGSliderSpec): String = json.encodeToString(OGSliderSpec.serializer(), spec)

    /** A five-pointed star in a `0..1` box, for a `polygon` thumb. */
    val starPoints: List<OGPointSpec> = List(10) {
        val a = -PI.toFloat() / 2f + it * (PI.toFloat() / 5f)
        val rr = if (it % 2 == 0) 0.5f else 0.22f
        OGPointSpec(0.5f + cos(a) * rr, 0.53f + sin(a) * rr)
    }

    /** Ready-made slider skins, keyed by name. Each is a plain [OGSliderSpec] you can `copy()`. */
    val presets: Map<String, OGSliderSpec> = linkedMapOf(
        // The default hand-inked pill track with a round thumb.
        "ink" to OGSliderSpec(),
        // Clean: no rims, so the thumb takes a darker shade of the fill to stay visible.
        "plain" to OGSliderSpec(ink = null, thumb = OGSliderThumbSpec(color = "#3B8F84")),
        // A thin line with a small round thumb.
        "thin" to OGSliderSpec(
            track = OGSliderTrackSpec(thickness = 4f),
            thumb = OGSliderThumbSpec(size = 18f),
            // A gentler hand: the default wobble is as big as a 4dp track is thick.
            ink = OGSliderInkSpec(width = 1.6f, wobble = 0.35f, wavelength = 22f),
        ),
        // A chunky square-ended bar with a square thumb and ticks.
        "chunky" to OGSliderSpec(
            track = OGSliderTrackSpec(thickness = 16f, roundness = 0.3f),
            thumb = OGSliderThumbSpec(shape = "square", size = 28f),
            ticks = true,
        ),
        // A cold-to-hot gradient with a star thumb.
        "star" to OGSliderSpec(
            track = OGSliderTrackSpec(
                fill = OGFillSpec(
                    from = OGPointSpec(0f, 0.5f),
                    to = OGPointSpec(1f, 0.5f),
                    stops = listOf(OGStopSpec(0f, "#4FC3F7"), OGStopSpec(1f, "#FF7043")),
                ),
            ),
            thumb = OGSliderThumbSpec(shape = "polygon", size = 30f, color = "#FFD54F", points = starPoints),
        ),
    )

    /** Look up a [presets] entry by name, or `null`. */
    fun preset(name: String): OGSliderSpec? = presets[name.lowercase()]

    /**
     * A ready-to-send instruction constraining a model to output exactly the slider-pack JSON
     * [decodeSpec] expects. Pass the model's reply to [decodeSpec].
     *
     * @param instruction the natural-language ask, e.g. "a thermometer slider, blue to red".
     */
    fun sliderPrompt(instruction: String): String = """
        You output ONLY a JSON object describing a slider skin for the KMPMedia library.
        Every field is optional; omit a field to accept its default. The value, range and steps are set
        in code, NOT here: this is purely the look. Colours are "#RRGGBB" or "#AARRGGBB".

        Schema (defaults in parentheses):
        {
          "height": <dp (44): touch height>,
          "track": {
            "thickness": <dp (10)>, "roundness": <0..1 (1): 0 square ends, 1 pill>,
            "color": <empty part ("#E8DCC0")>, "fillColor": <part up to the value ("#54A69B")>,
            "fill": {"from":[0,0.5],"to":[1,0.5],"stops":[[0,"#RRGGBB"],[1,"#RRGGBB"]]}
                                             // optional gradient across the whole track
          },
          "thumb": {
            "shape": "circle" | "pill" | "square" | "diamond" | "polygon" | "glyph" | "none" ("circle"),
            "size": <dp (24)>, "color": <("#FFF8E7")>,
            "points": [[0.5,0],[1,1],[0,1]],      // polygon only: closed outline in a 0..1 box
            "glyph": "back"|"close"|"menu"|"chat"|"speaker"|"speakerOff"|"speakerMuted"|"replay"|"info"
          },
          "ink": {                           // hand-drawn rims; null for a clean slider
            "color": <("#3B2A1A")>, "width": <dp (2)>, "wobble": <dp (0.8)>, "wavelength": <dp (16)>
          },
          "ticks": <bool (false): marks at each step>,
          "pressScale": <0..0.5 (0.18): thumb growth while held>,
          "disabledAlpha": <0..1 (0.45)>
        }

        Examples:
        {"track":{"thickness":4},"thumb":{"size":18}}
        {"ink":null,"thumb":{"shape":"diamond","color":"#FFD54F"},"ticks":true}

        Output the JSON only, with no prose and no markdown fences.

        Task: $instruction
    """.trimIndent()
}
