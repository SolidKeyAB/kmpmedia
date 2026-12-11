package com.solidkey.painpoints.audio.synth

import kotlinx.serialization.Serializable

/**
 * A single note in an [OGSynthTrack]: a pitch at a given frequency held for [durationMs] milliseconds.
 *
 * Set [frequency] to `0f` for a rest (silence). [velocity] scales the track's amplitude per note,
 * giving melodic expression without changing the master level.
 */
@Serializable
data class OGSynthNote(
    val frequency: Float = 440f, // Hz; 0 = rest
    val durationMs: Float = 250f, // length of this note or rest
    val velocity: Float = 1f,     // 0..1 amplitude multiplier applied on top of track amplitude
)

/**
 * Common equal-temperament note frequencies in Hz — the standard reference a model (or a developer)
 * can use when composing with [OGSynthNote] without looking up the math.
 *
 * Names follow the convention: letter + octave number, with `s` for sharps and `b` for flats.
 * Example: `OGSynthNotes.A4 == 440f`, `OGSynthNotes.Cs4 == 277.18f`.
 */
object OGSynthNotes {
    // ── Octave 3 ───────────────────────────────────────────────────────────────
    const val C3 = 130.81f; const val D3 = 146.83f; const val E3 = 164.81f
    const val F3 = 174.61f; const val G3 = 196.00f; const val A3 = 220.00f; const val B3 = 246.94f
    const val Cs3 = 138.59f; const val Eb3 = 155.56f; const val Fs3 = 185.00f
    const val Ab3 = 207.65f; const val Bb3 = 233.08f

    // ── Octave 4 (middle C) ────────────────────────────────────────────────────
    const val C4 = 261.63f; const val D4 = 293.66f; const val E4 = 329.63f
    const val F4 = 349.23f; const val G4 = 392.00f; const val A4 = 440.00f; const val B4 = 493.88f
    const val Cs4 = 277.18f; const val Eb4 = 311.13f; const val Fs4 = 369.99f
    const val Ab4 = 415.30f; const val Bb4 = 466.16f

    // ── Octave 5 ───────────────────────────────────────────────────────────────
    const val C5 = 523.25f; const val D5 = 587.33f; const val E5 = 659.25f
    const val F5 = 698.46f; const val G5 = 783.99f; const val A5 = 880.00f; const val B5 = 987.77f
    const val Cs5 = 554.37f; const val Eb5 = 622.25f; const val Fs5 = 739.99f
    const val Ab5 = 830.61f; const val Bb5 = 932.33f

    // ── Octave 6 ───────────────────────────────────────────────────────────────
    const val C6 = 1046.50f; const val A6 = 1760.00f
}
