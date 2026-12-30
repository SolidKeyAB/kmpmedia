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
 * Set [ringOut] to let each note's release ring past its boundary, overlapping the next note (bells,
 * plucks, pads), instead of finishing inside its own length.
 *
 * [intensity] makes the track an adaptive **stem**: it fades in while the song player's
 * [OGSynthSong.Player.intensity] is at or above it and out when it drops below (`0` = always on).
 *
 * [pan] places the track in the stereo field (`-1` = hard left, `0` = centre, `1` = hard right), so a
 * song can be spread into a wide image (bass centred, pads apart) instead of every track stacking in
 * the middle. It only takes effect when the song is heard in stereo (live playback via
 * [OGSynthPlayer.playSong] or [OGSynthSong.Player.readStereo]); the mono mixdown ignores it.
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
    val ringOut: Boolean = false,
    val intensity: Float = 0f,
    val pan: Float = 0f,
) {

    /** Total duration in ms at [bpm] (sum of all note lengths). [bpm] only matters for notes using beats. */
    fun totalDurationMs(bpm: Float = 0f): Float = notes.sumOf { it.resolvedDurationMs(bpm).toDouble() }.toFloat()

    /** ends[i] = first sample after note i, from cumulative time (no per-note rounding drift). */
    internal fun noteEnds(bpm: Float): LongArray {
        var cumulativeMs = 0.0
        return LongArray(notes.size) { i ->
            cumulativeMs += notes[i].resolvedDurationMs(bpm)
            (cumulativeMs * sampleRate / 1000.0).roundToLong()
        }
    }

    /** Render all notes in sequence to a single PCM array at [bpm]. Empty when there are no notes. */
    fun render(bpm: Float = 0f): FloatArray {
        val player = Player(this, bpm)
        return FloatArray(player.totalSamples.toInt()).also { player.read(it) }
    }

    /**
     * Streaming [OGAudioSource] for one track: each note's engine is built up front (on the caller's
     * thread) and only [OGSynth.reset] when the playhead reaches it, so playing allocates nothing.
     * With [loopSamples] > 0 the track wraps at that length (shorter tracks are silent until then);
     * [OGSynthTrack.ringOut] tails keep sounding across note boundaries and the loop point.
     * Throws [IllegalArgumentException] up front if a note name is invalid or beats are used without [bpm].
     */
    class Player(val track: OGSynthTrack, bpm: Float = 0f, private val loopSamples: Long = 0L) : OGAudioSource, OGReleasable {

        private val frequencies: List<Float> = track.notes.map { it.resolvedFrequency() }
        private val ends: LongArray = track.noteEnds(bpm)

        /** Total length in samples (one pass, without loop padding). */
        val totalSamples: Long = ends.lastOrNull() ?: 0L

        /** Where the playhead wraps: the loop length, or the track's own end when not looping. */
        private val periodSamples: Long = if (loopSamples > 0L) loopSamples else totalSamples

        private val synths: Array<OGSynth?> = Array(track.notes.size) { buildNote(it) }

        /** Notes still ringing out after their boundary (fixed pool; oldest tail is dropped when full). */
        private val ringing = arrayOfNulls<OGSynth>(MAX_TAILS)
        private var scratch = FloatArray(0)

        private var pos = 0L
        private var index = 0
        private var engine: OGSynth? = null
        private var released = false

        val isDone: Boolean get() =
            if (released) (engine?.isDone ?: true) && ringing.all { it == null || it.isDone }
            else loopSamples <= 0L && pos >= totalSamples && ringing.all { it == null || it.isDone }

        fun reset() {
            pos = 0L; index = 0; engine = null; released = false
            ringing.fill(null)
        }

        /** Release the note currently sounding; no later notes start. */
        override fun noteOff() {
            released = true
            engine?.noteOff()
        }

        override fun read(out: FloatArray): Int {
            out.fill(0f)
            if (scratch.size != out.size) scratch = FloatArray(out.size)
            return play(out, out.size)
        }

        /**
         * Advance by [frames] exactly as [read] would (note scheduling, loop wrap, ring-out tails),
         * without synthesizing: see [OGSynth.skip]. Returns what [read] would have returned.
         */
        internal fun skip(frames: Int): Int = play(null, frames)

        /** Render the next [frames] into [out], or only advance through them when [out] is `null`. */
        private fun play(out: FloatArray?, frames: Int): Int {
            if (released) return maxOf(engine?.let { render(it, out, 0, frames) } ?: 0, mixTails(out, 0, frames))
            var written = 0
            var produced = 0
            while (written < frames && pos < periodSamples) {
                val chunk: Int
                if (pos >= totalSamples) {
                    // Silent padding up to the loop point (a shorter stem in a longer song).
                    handOff()
                    chunk = minOf((frames - written).toLong(), periodSamples - pos).toInt()
                } else {
                    while (pos >= ends[index]) advance()
                    chunk = minOf((frames - written).toLong(), ends[index] - pos).toInt()
                    val voice = engine ?: synths[index]?.also { it.reset(); engine = it }
                    voice?.let { render(it, out, written, chunk) }
                }
                // Tails ring under exactly this span, so one handed over mid-buffer starts here.
                produced = maxOf(produced, mixTails(out, written, chunk))
                written += chunk
                pos += chunk
                if (pos >= periodSamples && loopSamples > 0L) wrap()
            }
            // Past the end: the last note joins the tails, which keep ringing to the end of the buffer.
            if (pos >= totalSamples) handOff()
            if (written < frames) produced = maxOf(produced, mixTails(out, written, frames - written))
            return maxOf(written, produced)
        }

        private fun render(s: OGSynth, out: FloatArray?, offset: Int, length: Int): Int =
            if (out != null) s.read(out, offset, length) else s.skip(length)

        /** The current note has reached its boundary: a ring-out note moves to the tail pool. */
        private fun handOff() {
            engine?.let { if (track.ringOut && !it.isDone) addTail(it) }
            engine = null
        }

        private fun advance() { handOff(); index++ }

        private fun wrap() { handOff(); pos = 0L; index = 0 }

        private fun addTail(s: OGSynth) {
            for (k in ringing.indices) if (ringing[k] == null || ringing[k]!!.isDone) { ringing[k] = s; return }
            ringing.copyInto(ringing, 0, 1)   // full: drop the oldest tail
            ringing[MAX_TAILS - 1] = s
        }

        /**
         * Add every ringing tail into `out[offset until offset + length]` (or only advance them when
         * [out] is `null`); returns the end index reached.
         */
        private fun mixTails(out: FloatArray?, offset: Int, length: Int): Int {
            var end = 0
            for (k in ringing.indices) {
                val t = ringing[k] ?: continue
                if (t.isDone) { ringing[k] = null; continue }
                val n = if (out == null) t.skip(length) else t.read(scratch, 0, length)
                if (out != null) for (i in 0 until n) out[offset + i] += scratch[i]
                if (n > 0) end = maxOf(end, offset + n)
            }
            return end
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
            // A ring-out note holds for its full length, then releases past the boundary.
            val tailMs = if (track.ringOut) (instrument?.releaseMs ?: track.releaseMs) else 0f
            val spec = if (instrument != null) {
                instrument.copy(
                    frequency = frequency,
                    frequencyEnd = if (instrument.frequencyEnd > 0f && instrument.frequency > 0f) {
                        instrument.frequencyEnd * frequency / instrument.frequency
                    } else instrument.frequencyEnd,
                    amplitude = instrument.amplitude * velocity,
                    durationMs = lengthMs + tailMs,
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
                    durationMs = lengthMs + tailMs,
                    sampleRate = track.sampleRate,
                )
            }
            return OGSynth(spec)
        }

        private companion object {
            const val MAX_TAILS = 8
        }
    }
}
