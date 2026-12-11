package com.solidkey.painpoints.audio.synth

import kotlinx.serialization.Serializable

/**
 * A single melodic or rhythmic voice in an [OGSynthSong]: one waveform, one ADSR envelope, one list of
 * [notes] played in sequence. Rests ([OGSynthNote.frequency] == `0f`) produce silence for their duration.
 *
 * All notes in the track share the same waveform and envelope; [OGSynthNote.velocity] scales the per-note
 * amplitude relative to the track's [amplitude], giving melodic expression without changing the master level.
 *
 * Compose multiple tracks into an [OGSynthSong] to get harmony, bass lines, and percussion together.
 */
@Serializable
data class OGSynthTrack(
    val name: String? = null,
    val waveform: OGWaveform = OGWaveform.SINE,
    val amplitude: Float = 0.5f,
    val attackMs: Float = 10f,
    val decayMs: Float = 30f,
    val sustain: Float = 0.7f,
    val releaseMs: Float = 80f,
    val notes: List<OGSynthNote> = emptyList(),
    val sampleRate: Int = 44100,
) {

    /** Total playback duration of this track in milliseconds (sum of all note durations). */
    val totalDurationMs: Float get() = notes.sumOf { it.durationMs.toDouble() }.toFloat()

    /**
     * Render all notes in sequence to a single PCM float array.
     * Each note becomes one [OGSynth] render; rests become a silent chunk of the same length.
     * Returns an empty array if [notes] is empty.
     */
    fun render(): FloatArray {
        if (notes.isEmpty()) return FloatArray(0)
        val parts = notes.map { note ->
            if (note.frequency <= 0f || note.durationMs <= 0f) {
                FloatArray((note.durationMs * sampleRate / 1000f).toInt())
            } else {
                val spec = OGSynthSpec(
                    waveform = waveform,
                    frequency = note.frequency,
                    amplitude = amplitude * note.velocity.coerceIn(0f, 1f),
                    attackMs = attackMs,
                    decayMs = decayMs,
                    sustain = sustain,
                    releaseMs = releaseMs,
                    durationMs = note.durationMs,
                    sampleRate = sampleRate,
                )
                OGSynth(spec).render()
            }
        }
        val total = parts.sumOf { it.size }
        val out = FloatArray(total)
        var offset = 0
        for (part in parts) {
            part.copyInto(out, offset)
            offset += part.size
        }
        return out
    }
}
