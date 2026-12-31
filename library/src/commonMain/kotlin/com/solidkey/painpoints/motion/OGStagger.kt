package com.solidkey.painpoints.motion

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Apply this easing to [t] (clamped to `0..1` on input). Allocation-free. */
fun OGEasing.ease(t: Float): Float = transform(t.coerceIn(0f, 1f))

/**
 * Parse an easing from text: a name, read leniently (case and separators ignored, so `"easeOut"`,
 * `"ease_out"`, `"EASE_OUT"` and `"out"` are the same), or a curve such as `"cubic-bezier(0.4,0,0.2,1)"`,
 * `"steps(4)"` or `"linear(0,1.1,1)"`. Same as [OGEasing.parse]: throws [IllegalArgumentException] for
 * an unknown name or a malformed curve. Parse once and keep the result; do not call it per frame.
 */
fun ogEasingOf(name: String): OGEasing = OGEasing.parse(name)

/**
 * **Stagger** turns one global `progress` into a *per-element* progress so a group animates with
 * offset timing instead of in lockstep — the move that makes a list "cascade" in, letters pop one
 * after another, or a row of icons ripple. It is pure maths: give it the element's [index], the group
 * [count], and the shared timeline position [t] (`0..1`), and it returns that element's own `0..1`
 * progress, which you feed to a draw-on, a motion path, a scale, an alpha — anything.
 *
 * [stagger] (`0..1`) controls how spread out the starts are: `0` = everyone moves together (no
 * stagger), approaching `1` = fully sequential (each element waits for the previous). The first index
 * leads; [reverse] makes the last index lead instead. [easing] shapes each element's local curve.
 *
 * There is no state and no allocation, so staggering hundreds of elements per frame is free.
 */
object OGStagger {
    /**
     * The `0..1` progress of element [index] of [count], at shared timeline position [t].
     * See the class doc for [stagger] / [easing] / [reverse].
     */
    fun progressFor(
        index: Int,
        count: Int,
        t: Float,
        stagger: Float = 0.5f,
        easing: OGEasing = OGEasing.EASE_IN_OUT,
        reverse: Boolean = false,
    ): Float {
        val tt = (if (t.isFinite()) t else 0f).coerceIn(0f, 1f)
        if (count <= 1) return easing.ease(tt)
        val f = stagger.coerceIn(0f, 0.999f) // spread of start offsets; cap below 1 so the window stays > 0
        val window = 1f - f
        val order = if (reverse) (count - 1 - index) else index
        val start = (order.coerceIn(0, count - 1) / (count - 1f)) * f
        val local = ((tt - start) / window).coerceIn(0f, 1f)
        return easing.ease(local)
    }
}

/**
 * The **data** form of a stagger (JSON-friendly, model-authorable), mirroring the library's other
 * specs. Decode/encode and reach for a [OGMotions.staggerPresets] via [OGMotions].
 *
 * @param stagger spread of start offsets `0..1` (`0` = together, near `1` = sequential).
 * @param easing an [OGEasing] in text form: a name ("linear", "easeOut", "overshoot", ...) or a curve
 *   ("cubic-bezier(0.4,0,0.2,1)", "steps(4)"). An unknown name throws when the spec is built or decoded.
 * @param reverse let the last element lead instead of the first.
 */
@Serializable
data class OGStaggerSpec(
    val name: String? = null,
    val stagger: Float = 0.5f,
    val easing: String = "easeInOut",
    val reverse: Boolean = false,
) {
    // Parsed once at construction / decode, so an unknown name fails there and per-frame calls don't re-parse.
    @Transient private val curve: OGEasing = ogEasingOf(easing)

    /** This spec's [OGStagger.progressFor] for element [index] of [count] at timeline position [t]. */
    fun progressFor(index: Int, count: Int, t: Float): Float =
        OGStagger.progressFor(index, count, t, stagger, curve, reverse)
}
