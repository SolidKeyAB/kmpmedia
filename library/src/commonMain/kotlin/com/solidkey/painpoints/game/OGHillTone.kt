package com.solidkey.painpoints.game

import kotlin.math.pow

// ── OGHillTone ─────────────────────────────────────────────────────────────────

/**
 * Maps terrain slope to a pitch multiplier for a continuous audio hum.
 *
 * Feed the result to `AudioTrack` or `ToneGenerator` to give the player auditory
 * feedback about uphill drag vs downhill speed.
 *
 * Range: 0.75 (steep downhill, [slopeFrac] ≤ −1) → 1.0 (flat) → 1.35 (steep uphill, [slopeFrac] ≥ 1).
 *
 * Pure Kotlin — no Android, no Compose.
 */
object OGHillTone {

    /**
     * @param slopeFrac negative = downhill (speed boost), positive = uphill (drag).
     *   Clamped to [−1, 1] before mapping.
     * @return pitch multiplier: 1.0 at flat, >1.0 uphill, <1.0 downhill
     */
    fun pitchMultiplier(slopeFrac: Float): Float {
        val s = slopeFrac.coerceIn(-1f, 1f)
        return if (s >= 0f) {
            // flat→steep-up: 1.0 → 1.35, eased with power curve for natural feel
            1f + 0.35f * s.toDouble().pow(0.7).toFloat()
        } else {
            // flat→steep-down: 1.0 → 0.75
            1f + 0.25f * s.toDouble().pow(0.7).toFloat()   // s is negative, so result < 1
        }
    }

    /**
     * @param baseHz caller's chosen base frequency (e.g. 80Hz)
     * @param slopeFrac negative = downhill, positive = uphill
     * @return suggested playback frequency in Hz
     */
    fun hum(baseHz: Float, slopeFrac: Float): Float = baseHz * pitchMultiplier(slopeFrac)
}
