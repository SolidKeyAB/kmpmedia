package com.solidkey.painpoints.control

import androidx.compose.ui.graphics.Color
import com.solidkey.painpoints.ai.OGAiVector
import com.solidkey.painpoints.ai.OGColorRoles
import kotlinx.serialization.Serializable

/**
 * The **skin** of an [OGTextField]: a serializable, designer- or model-authorable description of its
 * look. Editing, the keyboard, selection and accessibility stay in the composable; everything here is
 * data that can live in a `.field` JSON pack, round-tripped by [OGTextFields].
 *
 * The frame is a hand-inked tail-less panel (an [OGBalloonSpec], see [frame]). Colours are SVG colour
 * strings or theme roles such as `"@ink"` (see [OGColorRoles]); an unparseable colour draws transparent.
 *
 * @param fill the frame's body colour.
 * @param rimColor the frame's ink colour.
 * @param rimWidth the frame's pen width in `dp` (`0` = no rim).
 * @param cornerRadius the frame's corner radius in `dp`.
 * @param wobble how far the rim strays from the clean shape in `dp` (`0` = crisp).
 * @param wavelength how long one wobble is along the rim in `dp`.
 * @param padding the text inset inside the frame in `dp`.
 * @param seed varies the rim so repeated fields don't look stamped.
 * @param focusedRimColor the frame's rim colour while the field has focus; `null` = unchanged.
 * @param textColor the typed text.
 * @param placeholderColor the hint shown while the field is empty.
 * @param caretColor the cursor and selection handles; `null` = [textColor].
 * @param selectionColor the selected-text highlight; `null` = the caret colour at 35% opacity.
 * @param fontSize text size in `sp`.
 * @param minHeight the smallest field height in `dp` (44 = a comfortable touch target).
 * @param disabledAlpha the whole field's opacity when disabled.
 */
@Serializable
data class OGTextFieldSpec(
    val fill: String = "#FFF8E7",
    val rimColor: String = "#3B2A1A",
    val rimWidth: Float = 2f,
    val cornerRadius: Float = 12f,
    val wobble: Float = 0.9f,
    val wavelength: Float = 18f,
    val padding: Float = 12f,
    val seed: Int = 0,
    val focusedRimColor: String? = null,
    val textColor: String = "#3B2A1A",
    val placeholderColor: String = "#8C7B66",
    val caretColor: String? = null,
    val selectionColor: String? = null,
    val fontSize: Float = 16f,
    val minHeight: Float = 44f,
    val disabledAlpha: Float = 0.45f,
) {
    /** The inked frame this skin draws: a tail-less [OGBalloonSpec], with [focusedRimColor] when [focused]. */
    fun frame(focused: Boolean = false): OGBalloonSpec = OGBalloonSpec(
        fill = fill,
        rimColor = if (focused && focusedRimColor != null) focusedRimColor else rimColor,
        rimWidth = rimWidth,
        cornerRadius = cornerRadius,
        tail = null,
        wobble = wobble,
        wavelength = wavelength,
        padding = padding,
        seed = seed,
    )
}

/** An [OGTextFieldSpec]'s colours resolved against theme roles, once per spec / roles change. */
internal class OGTextFieldColors(spec: OGTextFieldSpec, private val roles: OGColorRoles) {
    private fun c(s: String) = roles.color(s) ?: Color.Transparent
    val text: Color = c(spec.textColor)
    val placeholder: Color = c(spec.placeholderColor)
    val caret: Color = spec.caretColor?.let(::c) ?: text
    val selection: Color = spec.selectionColor?.let(::c) ?: caret.copy(alpha = caret.alpha * 0.35f)
}

/**
 * The **codec** for [OGTextFieldSpec]: decode a JSON `.field` pack (designer- or model-authored), encode
 * one back, and build a prompt that constrains a model to emit a valid text-field skin. Same lenient
 * JSON as [OGBalloons] (tolerant of code fences, prose and unknown keys). No network, no AI SDK.
 */
object OGTextFields {
    /** The shared lenient JSON config. */
    val json get() = OGAiVector.json

    /** Decode a JSON text-field pack. Throws on malformed input. */
    fun decodeSpec(text: String): OGTextFieldSpec =
        json.decodeFromString(OGTextFieldSpec.serializer(), OGAiVector.extractJson(text))

    /** [decodeSpec] but `null` instead of throwing. */
    fun decodeSpecOrNull(text: String): OGTextFieldSpec? = runCatching { decodeSpec(text) }.getOrNull()

    /** Serialize a text-field pack to JSON (compact; defaults omitted). */
    fun encode(spec: OGTextFieldSpec): String = json.encodeToString(OGTextFieldSpec.serializer(), spec)

    /** Ready-made skins, keyed by name. Each is a plain [OGTextFieldSpec] you can `copy()`. */
    val presets: Map<String, OGTextFieldSpec> = linkedMapOf(
        // The default: a cream inked panel with dark-brown ink.
        "ink" to OGTextFieldSpec(),
        // A crisp frame with no hand wobble.
        "clean" to OGTextFieldSpec(cornerRadius = 10f, wobble = 0f, rimWidth = 1.5f),
        // A dark panel with light ink.
        "night" to OGTextFieldSpec(
            fill = "#2B2340",
            rimColor = "#F4E9C8",
            textColor = "#F4E9C8",
            placeholderColor = "#9A90B0",
            caretColor = "#FFD54F",
        ),
        // Fully themed: expects the roles "panel", "ink", "muted" and "accent" in LocalOGColorRoles.
        "roles" to OGTextFieldSpec(
            fill = "@panel",
            rimColor = "@ink",
            focusedRimColor = "@accent",
            textColor = "@ink",
            placeholderColor = "@muted",
            caretColor = "@accent",
        ),
    )

    /** Look up a [presets] entry by name, or `null`. */
    fun preset(name: String): OGTextFieldSpec? = presets[name.lowercase()]

    /**
     * A ready-to-send instruction constraining a model to output exactly the text-field JSON [decodeSpec]
     * expects. Pass the model's reply to [decodeSpec]. To let it use the app's theme, add
     * `roles.promptHint()` to the [instruction].
     *
     * @param instruction the natural-language ask, e.g. "a parchment chat input".
     */
    fun fieldPrompt(instruction: String): String = """
        You output ONLY a JSON object describing a text-input field skin for the KMPMedia library. Every
        field is optional; omit a field to accept its default. The text, hint and keyboard are set in code,
        NOT here: this is purely the look. Sizes are dp; colours are "#RRGGBB" or "#AARRGGBB".

        Schema (defaults in parentheses):
        {
          "fill":             <frame body ("#FFF8E7")>,
          "rimColor":         <frame ink ("#3B2A1A")>,
          "rimWidth":         <dp (2): 0 = no rim>,
          "cornerRadius":     <dp (12)>,
          "wobble":           <dp (0.9): how hand-drawn the rim is; 0 = crisp>,
          "wavelength":       <dp (18): how long one wobble is>,
          "padding":          <dp (12): text inset>,
          "seed":             <int (0): a different hand>,
          "focusedRimColor":  <rim colour while typing (null = unchanged)>,
          "textColor":        <("#3B2A1A")>,
          "placeholderColor": <hint colour ("#8C7B66")>,
          "caretColor":       <cursor colour (null = textColor)>,
          "selectionColor":   <selected-text highlight (null = caret at 35%)>,
          "fontSize":         <sp (16)>,
          "minHeight":        <dp (44)>,
          "disabledAlpha":    <0..1 (0.45)>
        }

        Examples:
        {"cornerRadius":20,"wobble":0,"fontSize":15}
        {"fill":"#2B2340","rimColor":"#F4E9C8","textColor":"#F4E9C8","caretColor":"#FFD54F"}

        Output the JSON only, with no prose and no markdown fences.

        Task: $instruction
    """.trimIndent()
}
