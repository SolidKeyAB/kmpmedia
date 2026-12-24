package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlinx.serialization.Serializable
import kotlin.concurrent.Volatile

/**
 * A complete musical composition: one or more [tracks] (melody, bass, percussion…) that play
 * simultaneously. Each track can sit at its own [OGSynthTrack.pan] when played live; the offline
 * [render] is a mono mixdown.
 *
 * Songs are **fully synthesized** — no assets, no network. The DSP is the same [OGSynth] engine
 * used by [OGSynthSpec]/[OGSynthScene]; songs are note sequences layered on top.
 *
 * Set [bpm] > 0 to write note lengths in [OGSynthNote.beats] instead of milliseconds — every track
 * then shares one tempo grid and stays aligned without summing durations by hand.
 *
 * **Background music:** set [loop] for an endless song, give tracks an [OGSynthTrack.intensity] to
 * make them stems, and raise [Player.intensity] as the game heats up — stems fade in and out.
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
    /** Play forever, wrapping every track at the song's length (ring-out tails carry over the seam). */
    val loop: Boolean = false,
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
        require(tracks.all { it.pan in -1f..1f }) { "track pan must be in -1..1, got ${tracks.map { it.pan }}" }
        require(tracks.all { it.sampleRate == sampleRate }) {
            "all tracks must share one sampleRate, got ${tracks.map { it.sampleRate }.distinct()}"
        }
        tracks.forEach { track ->
            track.notes.forEach { it.resolvedFrequency(); it.resolvedDurationMs(bpm) }
        }
    }

    /**
     * Render and mix all tracks to one PCM array (soft-limited once), including ring-out tails past
     * the last note. A looping song renders one pass. Empty when there are no tracks.
     */
    fun render(): FloatArray {
        val player = Player(copy(loop = false))
        val tail = tracks.filter { it.ringOut }.maxOfOrNull { (it.instrument?.releaseMs ?: it.releaseMs) } ?: 0f
        val total = player.totalSamples + (tail * sampleRate / 1000f).toLong()
        return FloatArray(total.toInt()).also { mix ->
            player.read(mix)
            for (i in mix.indices) mix[i] = ogSoftClip(mix[i])
        }
    }

    /**
     * Streaming [OGAudioSource] that mixes all tracks as it goes — each note is synthesized only when
     * the playhead reaches it. Plug it into `rememberOGAudioReactive` to drive visuals off a song.
     */
    class Player(val song: OGSynthSong) : OGStereoSource, OGReleasable {

        init { song.requireValid() }

        /** Length of one pass in samples (the longest track). */
        val totalSamples: Long = song.tracks.maxOfOrNull { it.noteEnds(song.bpm).lastOrNull() ?: 0L } ?: 0L

        private val players = song.tracks.map {
            OGSynthTrack.Player(it, song.bpm, loopSamples = if (song.loop) totalSamples else 0L)
        }
        private val stemLevels = FloatArray(song.tracks.size) { song.tracks[it].intensity }
        private val mixer = OGSynthMixer(players).apply {
            gainStep = 1f / (STEM_FADE_SEC * song.sampleRate)
            song.tracks.forEachIndexed { k, t ->
                gains[k] = if (t.intensity <= 0f) 1f else 0f
                pans[k] = t.pan
            }
        }

        /**
         * How intense the music should be, `0..1` — any thread. Tracks whose
         * [OGSynthTrack.intensity] is at or below it fade in (over ~0.6 s), the rest fade out.
         */
        @Volatile
        var intensity: Float = 0f

        /** `true` once every track has played out (never while a looping song is not released). */
        val isDone: Boolean get() = players.all { it.isDone }

        /** Restart from the beginning. */
        fun reset() = players.forEach { it.reset() }

        /** Release the notes currently sounding and play nothing further. */
        override fun noteOff() = players.forEach { it.noteOff() }

        /** Point every stem's fade target at the current [intensity] before a mixer pass. */
        private fun applyIntensity() {
            val level = intensity
            for (k in stemLevels.indices) mixer.targets[k] = if (stemLevels[k] <= level) 1f else 0f
        }

        /** Mono mixdown (every track summed to centre); drives reactive meters and offline render. */
        override fun read(out: FloatArray): Int {
            applyIntensity()
            return mixer.read(out)
        }

        /** Stereo mixdown that honours each track's [OGSynthTrack.pan]; used by live playback. */
        override fun readStereo(out: FloatArray, mono: FloatArray): Int {
            applyIntensity()
            return mixer.readStereo(out, mono)
        }

        private companion object {
            const val STEM_FADE_SEC = 0.6f
        }
    }
}

/** This song with every track (and its instrument) re-targeted to [rate] Hz. */
internal fun OGSynthSong.atSampleRate(rate: Int): OGSynthSong =
    if (tracks.all { it.sampleRate == rate && (it.instrument?.sampleRate ?: rate) == rate }) this
    else copy(tracks = tracks.map { it.copy(sampleRate = rate, instrument = it.instrument?.atSampleRate(rate)) })

/**
 * Handle to a playing [OGSynthSong] (returned by [OGSynthPlayer.playSong]): everything an
 * [OGSynthVoice] does, plus [intensity] for adaptive stems.
 */
class OGSongVoice internal constructor(
    private val player: OGSynthSong.Player,
    volume: Float,
    pan: Float,
    bus: OGSynthBus,
    reverb: Float,
) : OGSynthVoice(player, volume, pan, bus, reverb) {
    /**
     * How intense the music should be, `0..1` — any thread. Tracks whose [OGSynthTrack.intensity] is
     * at or below it fade in (over ~0.6 s), the rest fade out. Same as [OGSynthSong.Player.intensity].
     */
    var intensity: Float
        get() = player.intensity
        set(value) { player.intensity = value }
}
