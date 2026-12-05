package com.solidkey.painpoints.reflection

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Visual mode — drives intensity, Fresnel, and ripple defaults. All params in [OGReflectionSpec]
 * accept `-1f` to inherit the mode's default.
 */
@Serializable
enum class OGReflectionMode {
    /** Sharp, near-perfect mirror — neutral tint, tight band, minimal Fresnel. */
    MIRROR,
    /** Animated water surface — blue-green tint, strong Fresnel, sinusoidal ripple. */
    WATER,
    /** Partial glass-pane reflection — pale blue, edge-only Fresnel, no ripple. */
    GLASS,
    /** Wet pavement or polished floor — dark-tinted streaks, medium Fresnel, slight ripple. */
    WET_FLOOR;

    /** `(intensity, fresnel, ripple)` defaults for this mode. */
    fun defaults(): Triple<Float, Float, Float> = when (this) {
        MIRROR    -> Triple(0.75f, 0.20f, 0.00f)
        WATER     -> Triple(0.55f, 0.70f, 0.40f)
        GLASS     -> Triple(0.25f, 0.50f, 0.00f)
        WET_FLOOR -> Triple(0.45f, 0.40f, 0.10f)
    }
}

/**
 * Simulated surface reflection — mirror, water, glass, or wet floor. Pure Canvas 2D: fakes the
 * *appearance* of a reflective surface (highlight band + Fresnel rim + optional ripple) without
 * scene capture. Apply as [Modifier.ogReflection] on any composable, or animate with
 * [OGReflectionView].
 */
@Serializable
data class OGReflectionSpec(
    val name: String? = null,
    val mode: OGReflectionMode = OGReflectionMode.MIRROR,
    /** Simulated sky / room tint — the colour of the imagined reflected environment. */
    val reflectedColor: String = "#E8F4FF",
    /** Opacity of the reflection band `0..1`. `-1` = derive from [mode]. */
    val intensity: Float = -1f,
    /** Fresnel factor `0..1`: `0` = uniform band, `1` = edge-only. `-1` = derive from [mode]. */
    val fresnel: Float = -1f,
    /** Sinusoidal ripple amplitude `0..1`. Only visible when animated. `-1` = derive from [mode]. */
    val ripple: Float = -1f,
    /** Orientation in degrees: `90` = horizontal (floor/water), `0` = vertical (wall/mirror). */
    val angleDeg: Float = 90f,
) {
    fun sanitized(): OGReflectionSpec {
        val (di, df, dr) = mode.defaults()
        return copy(
            intensity = if (intensity < 0f) di else intensity.coerceIn(0f, 1f),
            fresnel   = if (fresnel   < 0f) df else fresnel.coerceIn(0f, 1f),
            ripple    = if (ripple    < 0f) dr else ripple.coerceIn(0f, 1f),
        )
    }

    val isIdentity: Boolean get() = intensity == 0f

    companion object {
        val None = OGReflectionSpec(intensity = 0f)
    }
}

internal fun reflectionDirection(angleDeg: Float): Pair<Float, Float> {
    val rad = angleDeg.toDouble() * PI / 180.0
    return cos(rad).toFloat() to sin(rad).toFloat()
}
