package com.solidkey.painpoints.audio.synth

import kotlinx.serialization.Serializable
import kotlin.math.pow

/**
 * A single note in an [OGSynthTrack]: a pitch held for a length of time.
 *
 * **Pitch** — give either a [note] name (`"C4"`, `"C#4"`, `"Db4"`, `"Bb3"`; `"rest"` / `"R"` for
 * silence) or a raw [frequency] in Hz (`0f` = rest). When [note] is set it wins; it is resolved with
 * the equal-temperament MIDI formula (A4 = 440 Hz) by [OGSynthNotes.frequencyOf].
 *
 * **Length** — give either [beats] (resolved against the song's `bpm`, so tracks line up without
 * summing milliseconds) or a raw [durationMs]. When [beats] is set it wins and the owning song must
 * have `bpm > 0`.
 *
 * [velocity] scales the track's amplitude per note (0..1), giving melodic expression without changing
 * the master level.
 */
@Serializable
data class OGSynthNote(
    val frequency: Float = 440f,
    val durationMs: Float = 250f,
    val velocity: Float = 1f,
    val note: String? = null,
    val beats: Float? = null,
) {
    /** The pitch in Hz this note plays (`0f` for a rest). Throws if [note] is not a valid name. */
    fun resolvedFrequency(): Float = note?.let(OGSynthNotes::frequencyOf) ?: frequency

    /** The length in ms at [bpm]. Throws if [beats] is set but [bpm] is not positive. */
    fun resolvedDurationMs(bpm: Float): Float {
        val b = beats ?: return durationMs
        require(bpm > 0f) { "note uses beats=$b but the song has no bpm" }
        return b * 60_000f / bpm
    }
}

/**
 * Equal-temperament note frequencies in Hz plus a note-name parser, so a model (or a developer) can
 * compose with [OGSynthNote] by name instead of looking up numbers.
 *
 * Constant names follow letter + octave, with `s` for sharps and `b` for flats
 * (`OGSynthNotes.A4 == 440f`, `OGSynthNotes.Cs4 == 277.18f`). [frequencyOf] accepts the usual
 * written forms (`"C#4"`, `"Db4"`, `"Cs4"`) for any octave.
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

    private val semitoneOf = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
    private val noteRegex = Regex("""^([A-Ga-g])(#|s|b)?(-?\d)$""")

    /**
     * Parse a note name into Hz: letter `A`–`G`, optional accidental (`#` or `s` = sharp, `b` = flat),
     * octave `-1`..`9`. `"rest"` / `"R"` → `0f`. Uses `f = 440 · 2^((midi − 69) / 12)`.
     * Throws [IllegalArgumentException] for anything else.
     */
    fun frequencyOf(name: String): Float {
        val trimmed = name.trim()
        if (trimmed.equals("rest", ignoreCase = true) || trimmed.equals("r", ignoreCase = true)) return 0f
        val m = requireNotNull(noteRegex.matchEntire(trimmed)) { "not a note name: \"$name\"" }
        val (letter, accidental, octave) = m.destructured
        val shift = when (accidental) { "#", "s" -> 1; "b" -> -1; else -> 0 }
        val midi = 12 * (octave.toInt() + 1) + semitoneOf.getValue(letter.uppercase()[0]) + shift
        return (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
    }
}
