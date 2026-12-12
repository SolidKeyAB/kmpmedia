package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlinx.serialization.Serializable

/**
 * A complete musical composition: one or more [tracks] (melody, bass, percussion…) that play
 * simultaneously and are mixed down to a single mono output.
 *
 * Songs are **fully synthesized** — no assets, no network. The DSP is the same [OGSynth] engine
 * used by [OGSynthSpec]/[OGSynthScene]; songs are note sequences layered on top.
 *
 * Set [bpm] > 0 to write note lengths in [OGSynthNote.beats] instead of milliseconds — every track
 * then shares one tempo grid and stays aligned without summing durations by hand.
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
    val bpm: Float = 0f,
) {

    /** Longest track duration in milliseconds; `0` when there are no tracks. */
    val totalDurationMs: Float get() = tracks.maxOfOrNull { it.totalDurationMs(bpm) } ?: 0f

    /** Sample rate shared by every track (`44100` when there are no tracks). */
    val sampleRate: Int get() = tracks.firstOrNull()?.sampleRate ?: 44100

    /**
     * Throws [IllegalArgumentException] if tracks differ in sample rate, a note name does not parse,
     * or a note uses beats while [bpm] is not positive.
     */
    fun requireValid() {
        require(tracks.all { it.sampleRate == sampleRate }) {
            "all tracks must share one sampleRate, got ${tracks.map { it.sampleRate }.distinct()}"
        }
        tracks.forEach { track ->
            track.notes.forEach { it.resolvedFrequency(); it.resolvedDurationMs(bpm) }
        }
    }

    /** Render and mix all tracks to one PCM array (soft-limited once). Empty when there are no tracks. */
    fun render(): FloatArray {
        val player = Player(this)
        return FloatArray(player.totalSamples.toInt()).also { mix ->
            player.read(mix)
            for (i in mix.indices) mix[i] = ogSoftClip(mix[i])
        }
    }

    /**
     * Streaming [OGAudioSource] that mixes all tracks as it goes — each note is synthesized only when
     * the playhead reaches it. Plug it into `rememberOGAudioReactive` to drive visuals off a song.
     */
    class Player(val song: OGSynthSong) : OGAudioSource, OGReleasable {

        init { song.requireValid() }

        private val players = song.tracks.map { OGSynthTrack.Player(it, song.bpm) }
        private val mixer = OGSynthMixer(players)

        /** Length of the longest track in samples. */
        val totalSamples: Long = players.maxOfOrNull { it.totalSamples } ?: 0L

        /** `true` once every track has played out. */
        val isDone: Boolean get() = players.all { it.isDone }

        /** Restart from the beginning. */
        fun reset() = players.forEach { it.reset() }

        /** Release the notes currently sounding and play nothing further. */
        override fun noteOff() = players.forEach { it.noteOff() }

        override fun read(out: FloatArray): Int = mixer.read(out)
    }
}

/** This song with every track (and its instrument) re-targeted to [rate] Hz. */
internal fun OGSynthSong.atSampleRate(rate: Int): OGSynthSong =
    if (tracks.all { it.sampleRate == rate && (it.instrument?.sampleRate ?: rate) == rate }) this
    else copy(tracks = tracks.map { it.copy(sampleRate = rate, instrument = it.instrument?.atSampleRate(rate)) })
