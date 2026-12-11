package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlinx.serialization.Serializable

/**
 * A complete musical composition: one or more [tracks] (melody, bass, percussion…) that play
 * simultaneously and are mixed down to a single stereo-mono output.
 *
 * Songs are **fully synthesized at render time** — no assets, no network. The DSP is the same
 * [OGSynth] engine used by [OGSynthSpec]/[OGSynthScene]; songs are simply note sequences layered on top.
 *
 * Usage:
 * ```kotlin
 * val fanfare = OGSynths.song("victory_fanfare")!!
 * player.playSong(fanfare)                       // play through hardware
 *
 * // drive visuals off the song's energy
 * val bands = rememberOGAudioReactive(source = OGSynthSong.Player(fanfare))
 * ```
 */
@Serializable
data class OGSynthSong(
    val name: String? = null,
    val tracks: List<OGSynthTrack> = emptyList(),
) {

    /** Longest track duration in milliseconds; `0` when there are no tracks. */
    val totalDurationMs: Float get() =
        tracks.maxOfOrNull { it.totalDurationMs } ?: 0f

    /** Sample rate from the first track, or `44100` when there are no tracks. */
    val sampleRate: Int get() = tracks.firstOrNull()?.sampleRate ?: 44100

    /**
     * Render and mix all tracks to a single PCM float array. Each track is rendered in full then
     * summed; the final mix is clamped to `[-1, 1]`. Returns an empty array when there are no tracks.
     */
    fun render(): FloatArray {
        if (tracks.isEmpty()) return FloatArray(0)
        val totalSamples = (totalDurationMs * sampleRate / 1000f).toInt()
        if (totalSamples <= 0) return FloatArray(0)
        return FloatArray(totalSamples).also { Player(this).read(it) }
    }

    /**
     * Streaming [OGAudioSource] that mixes all [OGSynthSong.tracks] on first read and streams the
     * result — identical to [OGSynthScene.Player] but driven by note sequences rather than
     * continuous oscillators. Plug it into `rememberOGAudioReactive` to drive visuals off a song.
     */
    class Player(val song: OGSynthSong) : OGAudioSource {

        private var mixed: FloatArray? = null
        private var cursor = 0

        /** `true` once every sample has been consumed via [read]. */
        val isDone: Boolean get() = mixed != null && cursor >= (mixed?.size ?: 0)

        /** Reset playback to the beginning (reuses the already-rendered mix). */
        fun reset() { cursor = 0 }

        override fun read(out: FloatArray): Int {
            val buf = mixed ?: buildMix().also { mixed = it }
            if (cursor >= buf.size) return 0
            val n = minOf(out.size, buf.size - cursor)
            buf.copyInto(out, 0, cursor, cursor + n)
            cursor += n
            return n
        }

        private fun buildMix(): FloatArray {
            if (song.tracks.isEmpty()) return FloatArray(0)
            val rendered = song.tracks.map { it.render() }
            val totalSamples = rendered.maxOf { it.size }
            val out = FloatArray(totalSamples)
            for (track in rendered) {
                for (i in track.indices) out[i] += track[i]
            }
            for (i in out.indices) out[i] = out[i].coerceIn(-1f, 1f)
            return out
        }
    }
}
