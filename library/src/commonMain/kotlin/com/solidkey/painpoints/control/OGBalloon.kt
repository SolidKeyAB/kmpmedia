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
import androidx.compose.ui.unit.dp
import com.solidkey.painpoints.ai.OGAiVector
import com.solidkey.painpoints.ai.OGColorRoles
import com.solidkey.painpoints.shape.OGPoint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.solidkey.painpoints.style.inkOutline

/** Which side of an [OGBalloonSpec] body a [OGBalloonTail] sticks out of. Absolute (not flipped in RTL),
 *  like the popup coordinates an [OGPopover] aims it with. JSON: `"top"` | `"bottom"` | `"left"` | `"right"`. */
@Serializable
enum class OGBalloonEdge {
    @SerialName("top") Top,
    @SerialName("bottom") Bottom,
    @SerialName("left") Left,
    @SerialName("right") Right,
}

/**
 * The pointer of a speech balloon: a triangle of base [width] `dp` sticking [length] `dp` out of
 * [edge], its tip at [position] along that edge (`0` = left / top, `1` = right / bottom of the whole
 * box; clamped so the tail never runs into a rounded corner).
 */
@Serializable
data class OGBalloonTail(
    val edge: OGBalloonEdge = OGBalloonEdge.Bottom,
    val position: Float = 0.25f,
    val length: Float = 12f,
    val width: Float = 16f,
)

/**
 * A **hand-inked balloon frame**: a rounded body with an inked rim and an optional [tail]. With a tail
 * it is a speech bubble or the frame of an [OGPopover]; with `tail = null` it is a plain inked
 * **panel** for dialogs, cards and banners. One primitive for all three.
 *
 * It is plain `@Serializable` data, so a designer or a model can author it as JSON ([OGBalloons]).
 * Sizes are in `dp`; colours are SVG colour strings (`#RRGGBB`, `#AARRGGBB`, `rgb()`, names) or theme
 * roles such as `"@panel"` (see `OGColorRoles`); an unparseable colour draws transparent, as in the
 * SVG renderer.
 *
 * @param fill the body colour (cream by default).
 * @param rimColor the ink colour of the outline.
 * @param rimWidth the pen width of the outline (`0` = no rim).
 * @param cornerRadius the body's corner radius.
 * @param tail the pointer, or `null` for a tail-less panel.
 * @param wobble how far the rim strays from the clean shape (`0` = crisp).
 * @param wavelength how long one wobble is along the rim.
 * @param padding the content inset inside the body (the tail side gets the tail length on top).
 * @param seed varies the rim so repeated balloons don't look stamped.
 */
@Serializable
data class OGBalloonSpec(
    val fill: String = "#FFF8E7",
    val rimColor: String = "#3B2A1A",
    val rimWidth: Float = 2f,
    val cornerRadius: Float = 14f,
    val tail: OGBalloonTail? = OGBalloonTail(),
    val wobble: Float = 1.2f,
    val wavelength: Float = 18f,
    val padding: Float = 12f,
    val seed: Int = 0,
)

/**
 * Draws an [OGBalloonSpec] frame behind the content and insets the content by [OGBalloonSpec.padding]
 * (plus the tail length on the tail side). The inked outline is built once per size.
 * `Modifier.ogBalloon(OGBalloonSpec(tail = null))` is an inked dialog panel.
 */
fun Modifier.ogBalloon(spec: OGBalloonSpec = OGBalloonSpec(), roles: OGColorRoles = OGColorRoles.None): Modifier {
    val t = spec.tail
    val tailLen = (t?.length ?: 0f).dp
    val pad = spec.padding.dp
    return this
        .drawWithCache {
            // Resolved once per size/spec, never per frame. An unparseable colour draws transparent,
            // like the SVG renderer and every other spec in the library; an unknown role throws.
            val path = ogBalloonPath(size, spec)
            val fill = roles.color(spec.fill) ?: Color.Transparent
            val rim = roles.color(spec.rimColor) ?: Color.Transparent
            onDrawBehind { drawOGBalloon(path, spec.rimWidth, fill, rim) }
        }
        .absolutePadding(
            left = pad + if (t?.edge == OGBalloonEdge.Left) tailLen else 0.dp,
            top = pad + if (t?.edge == OGBalloonEdge.Top) tailLen else 0.dp,
            right = pad + if (t?.edge == OGBalloonEdge.Right) tailLen else 0.dp,
            bottom = pad + if (t?.edge == OGBalloonEdge.Bottom) tailLen else 0.dp,
        )
}

/** The balloon outline for a box of [size] pixels as a closed [Path]. Allocates: build once, cache. */
fun Density.ogBalloonPath(size: Size, spec: OGBalloonSpec): Path {
    val t = spec.tail
    val inset = spec.rimWidth.dp.toPx() / 2f + spec.wobble.dp.toPx()
    val pts = ogBalloonOutline(
        width = size.width,
        height = size.height,
        cornerRadius = spec.cornerRadius.dp.toPx(),
        inset = inset,
        tailEdge = t?.edge,
        tailPosition = t?.position ?: 0f,
        tailLength = t?.length?.dp?.toPx() ?: 0f,
        tailWidth = t?.width?.dp?.toPx() ?: 0f,
        wobble = spec.wobble.dp.toPx(),
        wavelength = spec.wavelength.dp.toPx(),
        seed = spec.seed,
    )
    return pts.toClosedPath()
}

/** Fills [path] with [fill] and inks its rim [rimWidth] `dp` wide in [rim]. */
private fun DrawScope.drawOGBalloon(path: Path, rimWidth: Float, fill: Color, rim: Color) {
    drawPath(path, fill)
    if (rimWidth > 0f) {
        drawPath(path, rim, style = Stroke(rimWidth.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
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

/**
 * The **codec** for [OGBalloonSpec]: decode a JSON `.balloon` pack (designer- or model-authored), encode
 * one back, and build a prompt that constrains a model to emit a valid balloon / panel skin. Same lenient
 * JSON as [OGControls] (tolerant of code fences, prose and unknown keys). No network, no AI SDK.
 */
object OGBalloons {
    /** The shared lenient JSON config. */
    val json get() = OGAiVector.json

    /** Decode a JSON balloon pack. Throws on malformed input. */
    fun decodeSpec(text: String): OGBalloonSpec =
        json.decodeFromString(OGBalloonSpec.serializer(), OGAiVector.extractJson(text))

    /** [decodeSpec] but `null` instead of throwing. */
    fun decodeSpecOrNull(text: String): OGBalloonSpec? = runCatching { decodeSpec(text) }.getOrNull()

    /** Serialize a balloon pack to JSON (compact; defaults omitted). */
    fun encode(spec: OGBalloonSpec): String = json.encodeToString(OGBalloonSpec.serializer(), spec)

    /** Ready-made balloon skins, keyed by name. Each is a plain [OGBalloonSpec] you can `copy()`. */
    val presets: Map<String, OGBalloonSpec> = linkedMapOf(
        // The default cream speech bubble, tail at the lower left.
        "speech" to OGBalloonSpec(),
        // A tail-less inked panel for dialogs and cards.
        "panel" to OGBalloonSpec(tail = null, cornerRadius = 18f, padding = 18f),
        // A slim tail-less strip for banners and HUD placards.
        "banner" to OGBalloonSpec(tail = null, cornerRadius = 8f, padding = 8f, wobble = 0.8f),
        // A small tooltip with a short tail.
        "tooltip" to OGBalloonSpec(cornerRadius = 10f, padding = 8f, tail = OGBalloonTail(position = 0.5f, length = 8f, width = 12f)),
        // A dark panel with a light rim.
        "night" to OGBalloonSpec(fill = "#2B2340", rimColor = "#F4E9C8", tail = null, cornerRadius = 18f, padding = 18f),
    )

    /** Look up a [presets] entry by name, or `null`. */
    fun preset(name: String): OGBalloonSpec? = presets[name.lowercase()]

    /**
     * A ready-to-send instruction constraining a model to output exactly the balloon-pack JSON
     * [decodeSpec] expects. Pass the model's reply to [decodeSpec].
     *
     * @param instruction the natural-language ask, e.g. "a spooky dialog panel".
     */
    fun balloonPrompt(instruction: String): String = """
        You output ONLY a JSON object describing a hand-inked balloon frame for the KMPMedia library: a
        speech bubble, a popover, or (with "tail": null) a dialog panel. Every field is optional; omit a
        field to accept its default. Sizes are dp; colours are "#RRGGBB" or "#AARRGGBB".

        Schema (defaults in parentheses):
        {
          "fill":         <body colour ("#FFF8E7")>,
          "rimColor":     <ink colour ("#3B2A1A")>,
          "rimWidth":     <dp (2): 0 = no rim>,
          "cornerRadius": <dp (14)>,
          "tail": {                          // null for a tail-less panel
            "edge": "top" | "bottom" | "left" | "right" ("bottom"),
            "position": <0..1 along that edge (0.25)>, "length": <dp (12)>, "width": <dp (16)>
          },
          "wobble":     <dp (1.2): how far the rim strays; 0 = crisp>,
          "wavelength": <dp (18): how long one wobble is>,
          "padding":    <dp (12): content inset>,
          "seed":       <int (0): a different hand>
        }

        Examples:
        {"tail":null,"cornerRadius":18,"padding":18}
        {"fill":"#2B2340","rimColor":"#F4E9C8","tail":{"edge":"top","position":0.8}}

        Output the JSON only, with no prose and no markdown fences.

        Task: $instruction
    """.trimIndent()
}
