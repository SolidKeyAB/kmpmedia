package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

/**
 * A single melodic or rhythmic voice in an [OGSynthSong]: one waveform, one ADSR envelope, one list of
 * [notes] played in sequence. Rests produce silence for their duration.
 *
 * All notes in the track share the same waveform and envelope; [OGSynthNote.velocity] scales the per-note
 * amplitude relative to the track's [amplitude], giving melodic expression without changing the master level.
 *
 * Note boundaries are placed on the sample grid from the *cumulative* time, so tracks with the same
 * total length end on the same sample regardless of how their notes divide it.
 *
 * Set [instrument] to give every note the full [OGSynthSpec] sound design (filter, FM, drive, curves,
 * sweeps…): each note plays a copy of it at the note's pitch and length. The instrument's own pitch
 * sweep is transposed with the note (frequencyEnd keeps its ratio to frequency). When [instrument] is
 * set, the track's own waveform / envelope fields are ignored.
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
    val instrument: OGSynthSpec? = null,
) {

    /** Total duration in ms at [bpm] (sum of all note lengths). [bpm] only matters for notes using beats. */
    fun totalDurationMs(bpm: Float = 0f): Float = notes.sumOf { it.resolvedDurationMs(bpm).toDouble() }.toFloat()

    /** Render all notes in sequence to a single PCM array at [bpm]. Empty when there are no notes. */
    fun render(bpm: Float = 0f): FloatArray {
        val player = Player(this, bpm)
        return FloatArray(player.totalSamples.toInt()).also { player.read(it) }
    }

    /**
     * Streaming [OGAudioSource] for one track: synthesizes each note only when the playhead reaches it.
     * Throws [IllegalArgumentException] up front if a note name is invalid or beats are used without [bpm].
     */
    class Player(val track: OGSynthTrack, bpm: Float = 0f) : OGAudioSource, OGReleasable {

        private val frequencies: List<Float> = track.notes.map { it.resolvedFrequency() }
        /** ends[i] = first sample after note i, from cumulative time (no per-note rounding drift). */
        private val ends: LongArray = run {
            var cumulativeMs = 0.0
            LongArray(track.notes.size) { i ->
                cumulativeMs += track.notes[i].resolvedDurationMs(bpm)
                (cumulativeMs * track.sampleRate / 1000.0).roundToLong()
            }
        }

        /** Total length in samples. */
        val totalSamples: Long = ends.lastOrNull() ?: 0L

        /**
         * One engine per note, built up front on the caller's thread (`null` = rest), so starting a
         * note on the audio thread is a [OGSynth.reset] — no allocation while playing.
         */
        private val synths: Array<OGSynth?> = Array(track.notes.size) { buildNote(it) }

        private var pos = 0L
        private var index = 0
        private var engine: OGSynth? = null

        private var released = false

        val isDone: Boolean get() = if (released) engine?.isDone ?: true else pos >= totalSamples

        fun reset() { pos = 0L; index = 0; engine = null; released = false }

        /** Release the note currently sounding; no later notes start. */
        override fun noteOff() {
            released = true
            engine?.noteOff()
        }

        override fun read(out: FloatArray): Int {
            if (released) return engine?.read(out) ?: 0
            var written = 0
            while (written < out.size && pos < totalSamples) {
                while (pos >= ends[index]) { index++; engine = null }
                val chunk = minOf((out.size - written).toLong(), ends[index] - pos).toInt()
                val voice = engine ?: synths[index]?.also { it.reset(); engine = it }
                out.fill(0f, written, written + chunk)
                voice?.read(out, written, chunk)
                written += chunk
                pos += chunk
            }
            return written
        }

        /** The engine for note [i], or `null` for a rest. */
        private fun buildNote(i: Int): OGSynth? {
            val frequency = frequencies[i]
            if (frequency <= 0f) return null
            val start = if (i == 0) 0L else ends[i - 1]
            val lengthMs = (ends[i] - start) * 1000f / track.sampleRate
            if (lengthMs <= 0f) return null
            val velocity = track.notes[i].velocity.coerceIn(0f, 1f)
            val instrument = track.instrument
            val spec = if (instrument != null) {
                instrument.copy(
                    frequency = frequency,
                    frequencyEnd = if (instrument.frequencyEnd > 0f && instrument.frequency > 0f) {
                        instrument.frequencyEnd * frequency / instrument.frequency
                    } else instrument.frequencyEnd,
                    amplitude = instrument.amplitude * velocity,
                    durationMs = lengthMs,
                    delayMs = 0f,
                    sampleRate = track.sampleRate,
                )
            } else {
                OGSynthSpec(
                    waveform = track.waveform,
                    frequency = frequency,
                    amplitude = track.amplitude * velocity,
                    attackMs = track.attackMs,
                    decayMs = track.decayMs,
                    sustain = track.sustain,
                    releaseMs = track.releaseMs,
                    durationMs = lengthMs,
                    sampleRate = track.sampleRate,
                )
            }
            return OGSynth(spec)
        }
    }
}
