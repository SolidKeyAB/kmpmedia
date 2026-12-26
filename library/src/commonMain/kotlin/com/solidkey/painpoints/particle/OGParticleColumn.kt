package com.solidkey.painpoints.particle

import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * **Vortex column**: a vertical funnel that particles are drawn onto and orbit, seen from the side.
 * The look of a tornado, dust devil or waterspout: debris that spawns anywhere is sucked in toward
 * the funnel wall and swings around it, shrinking and dimming as it passes behind.
 *
 * Set it on [OGParticleSpec.column]. Coordinates are the spec's normalized `0..1` view space.
 *
 * **How it works.** Seen side-on, a circular orbit of angular speed ω is simple harmonic motion in x,
 * so the column is a horizontal spring toward [axisX] (`ax = −ω²·dx`) plus a limit-cycle damping term
 * that grows a particle's swing amplitude when it is inside the funnel wall and shrinks it when it is
 * outside (`−2·inflow·(A²/R² − 1)·vx`, where `A = √(dx² + (vx/ω)²)` is the current swing amplitude
 * and `R` the funnel radius at the particle's height). It is a force on the velocity, so gravity,
 * wind, drag and turbulence keep working on top; use a negative `gravityY` for the updraft. A
 * particle sitting exactly on the axis with no sideways speed has no swing to grow, so give the
 * emitter a `spawnRadius > 0`.
 */
@Serializable
data class OGParticleColumn(
    /** The funnel's vertical axis (normalized x). */
    val axisX: Float = 0.5f,
    /** Top of the funnel (normalized y). Above it the radius stays [topRadius]. */
    val topY: Float = 0f,
    /** Bottom of the funnel (normalized y). Below it the radius stays [bottomRadius]. */
    val bottomY: Float = 1f,
    /** Funnel radius at [topY], in normalized x units. */
    val topRadius: Float = 0.2f,
    /** Funnel radius at [bottomY], in normalized x units; the radius is linear in between. */
    val bottomRadius: Float = 0.03f,
    /** Orbit speed in revolutions per second; the sign picks the spin direction. Magnitude clamped `0.05..3`. */
    val swirl: Float = 0.8f,
    /** How fast (per second) a particle's orbit converges onto the funnel wall. Clamped `0..4`. */
    val inflow: Float = 2f,
    /** `0..1` how much particles on the far side shrink (up to half) and fade: `0` = flat, no depth cue. */
    val depth: Float = 0.5f,
) {
    /** Clamped copy: keeps the integrator stable at the view's 64 ms frame clamp (ω·dt ≤ 1.2). */
    fun sanitized(): OGParticleColumn {
        val mag = abs(swirl).coerceIn(MIN_SWIRL, MAX_SWIRL)
        return copy(
            topRadius = topRadius.coerceAtLeast(MIN_RADIUS),
            bottomRadius = bottomRadius.coerceAtLeast(MIN_RADIUS),
            swirl = if (swirl < 0f) -mag else mag,
            inflow = inflow.coerceIn(0f, MAX_INFLOW),
            depth = depth.coerceIn(0f, 1f),
        )
    }

    private companion object {
        const val MIN_SWIRL = 0.05f
        const val MAX_SWIRL = 3f
        const val MAX_INFLOW = 4f
        const val MIN_RADIUS = 1e-3f
    }
}
