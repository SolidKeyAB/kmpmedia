package com.solidkey.painpoints.fx

import kotlinx.serialization.Serializable

/**
 * Describes an animated tap-indicator overlay — a concentric ring pulse that expands outward
 * from a press point, used for demo modes, guided tutorials, and touch-highlight UIs.
 *
 * Each tap spawns [ringCount] rings, staggered in time by [ringStagger] × duration, so they
 * ripple outward one after another. Rings expand from 0 to [maxRadius] (fraction of min(W,H))
 * while fading via [decayLambda]. An optional filled centre dot ([dotRadius] > 0) marks the
 * exact impact point.
 *
 * Pure `commonMain` — zero shaders, stroked circles only.
 *
 * Presets and codec on [OGTapRipple]. Rendered by [OGTapRippleView] or [Modifier.ogTapRipple].
 */
@Serializable
data class OGTapRippleSpec(
    val name: String? = null,
    /** Ring stroke colour (HEX). */
    val color: String = "#FFFFFF",
    /** Centre-dot fill colour (HEX). Set same as [color] for a uniform look. */
    val dotColor: String = "#FFFFFF",
    /** Number of concentric rings emitted per tap (1–4). */
    val ringCount: Int = 2,
    /** Time fraction between consecutive ring starts (relative to total duration). */
    val ringStagger: Float = 0.20f,
    /** Maximum ring radius as a fraction of min(W,H) at peak expansion. */
    val maxRadius: Float = 0.22f,
    /** Exponential alpha-decay rate λ: higher = rings fade faster. */
    val decayLambda: Float = 2.5f,
    /** Ring stroke width as a fraction of min(W,H). */
    val lineWidth: Float = 0.012f,
    /** Centre-dot radius as a fraction of min(W,H). 0 = no dot. */
    val dotRadius: Float = 0.025f,
    /** Alpha of the ring at peak opacity (0..1). Lets subtle overlays stay soft. */
    val peakAlpha: Float = 0.85f,
) {
    fun sanitized() = copy(
        ringCount    = ringCount.coerceIn(1, 4),
        ringStagger  = ringStagger.coerceIn(0f, 0.5f),
        maxRadius    = maxRadius.coerceIn(0.02f, 0.8f),
        decayLambda  = decayLambda.coerceIn(0.3f, 15f),
        lineWidth    = lineWidth.coerceIn(0.001f, 0.06f),
        dotRadius    = dotRadius.coerceIn(0f, 0.15f),
        peakAlpha    = peakAlpha.coerceIn(0.05f, 1f),
    )

    /** Duration of a full tap pulse in milliseconds, derived from [decayLambda]. */
    internal fun durationMs(): Float = (3000f / decayLambda.coerceAtLeast(0.3f)).coerceIn(400f, 4000f)
}

/** A single tap event. Positions are normalised [0,1] relative to the host view. */
data class OGTapRippleEvent(
    val cx: Float,
    val cy: Float,
    /** Monotonic millisecond timestamp when this tap occurred (use [withFrameMillis] or similar). */
    val startMs: Long,
)
