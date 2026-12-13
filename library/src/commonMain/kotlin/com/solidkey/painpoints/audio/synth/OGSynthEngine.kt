@file:OptIn(ExperimentalAtomicApi::class)

package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * A source that can be asked to finish gracefully — release from its current level instead of
 * stopping dead. Implemented by [OGSynth], [OGSynthScene.Player] and [OGSynthSong.Player].
 */
interface OGReleasable {
    /** Begin the release phase; the source then runs out on its own. */
    fun noteOff()
}

/**
 * Handle to one sound playing in an [OGSynthPlayer]. Safe to call from any thread: requests are
 * picked up by the audio thread on its next block.
 *
 * [volume] and [pan] can be changed while the sound plays (e.g. pan following a moving sprite, or a
 * fade); the audio thread ramps to the new value over one block so the change does not click.
 */
class OGSynthVoice internal constructor(
    internal val source: OGAudioSource,
    volume: Float = 1f,
    pan: Float = 0f,
) {

    private val state = AtomicInt(PLAYING)

    /** Linear gain `0..2` (`1` = as authored). */
    @Volatile
    var volume: Float = volume.coerceIn(0f, 2f)
        set(value) { field = value.coerceIn(0f, 2f) }

    /**
     * Stereo position `-1` (left) .. `0` (centre) .. `1` (right). Balance law: the centre plays the
     * sound unchanged in both channels; moving off-centre attenuates the far channel only.
     */
    @Volatile
    var pan: Float = pan.coerceIn(-1f, 1f)
        set(value) { field = value.coerceIn(-1f, 1f) }

    /** `true` until the sound has run out or been stopped. */
    val isPlaying: Boolean get() = state.load() != FINISHED

    /** Stop now, with a few-millisecond fade so it does not click. */
    fun stop() { state.compareAndSet(PLAYING, STOP_REQUESTED); state.compareAndSet(RELEASE_REQUESTED, STOP_REQUESTED) }

    /**
     * Let the sound finish naturally: an [OGReleasable] source fades out over its own release time
     * (the way to end a looping sound); any other source stops as with [stop].
     */
    fun release() {
        if (source is OGReleasable) state.compareAndSet(PLAYING, RELEASE_REQUESTED) else stop()
    }

    // ── audio-thread side ────────────────────────────────────────────────────

    private var releaseApplied = false
    private var fadeRemaining = -1   // < 0 = not fading
    private var gainL = leftGain(this.volume, this.pan)
    private var gainR = rightGain(this.volume, this.pan)

    /**
     * Add this voice's next `scratch.size` frames into the interleaved stereo [mix]
     * (`2 * scratch.size` floats), ramping the channel gains to the current [volume]/[pan].
     * Returns `false` once the voice is finished and should be dropped.
     */
    internal fun mixInto(mix: FloatArray, scratch: FloatArray): Boolean {
        when (state.load()) {
            FINISHED -> return false
            RELEASE_REQUESTED -> if (!releaseApplied) { (source as OGReleasable).noteOff(); releaseApplied = true }
            STOP_REQUESTED -> if (fadeRemaining < 0) fadeRemaining = DECLICK_SAMPLES
        }
        val frames = scratch.size
        scratch.fill(0f)
        val n = source.read(scratch)
        val v = volume
        val p = pan
        val targetL = leftGain(v, p)
        val targetR = rightGain(v, p)
        val stepL = (targetL - gainL) / frames
        val stepR = (targetR - gainR) / frames
        var gl = gainL
        var gr = gainR
        for (i in 0 until n) {
            var s = scratch[i]
            if (fadeRemaining >= 0) {
                s *= fadeRemaining.toFloat() / DECLICK_SAMPLES
                if (fadeRemaining > 0) fadeRemaining--
            }
            gl += stepL
            gr += stepR
            mix[2 * i] += s * gl
            mix[2 * i + 1] += s * gr
        }
        gainL = targetL
        gainR = targetR
        val done = n < frames || fadeRemaining == 0
        if (done) state.store(FINISHED)
        return !done
    }

    internal fun finish() = state.store(FINISHED)

    private companion object {
        const val PLAYING = 0
        const val RELEASE_REQUESTED = 1
        const val STOP_REQUESTED = 2
        const val FINISHED = 3
        const val DECLICK_SAMPLES = 256   // ≈ 6 ms at 44.1 kHz

        fun leftGain(volume: Float, pan: Float) = volume * minOf(1f, 1f - pan)
        fun rightGain(volume: Float, pan: Float) = volume * minOf(1f, 1f + pan)
    }
}

/**
 * Polyphonic streaming **stereo** mixer behind [OGSynthPlayer]. The platform output pulls interleaved
 * blocks with [render] on its audio thread; any thread may [start] voices. Every voice is synthesized
 * block by block as it plays — nothing is pre-rendered, so infinite sounds work and
 * [OGSynthPlayer.play] returns at once.
 *
 * The audio thread allocates nothing: voices are synthesized in fixed [BLOCK_FRAMES] blocks into
 * preallocated buffers (a carry buffer serves whatever block size the platform asks for), and
 * finished voices are pruned on the caller's thread in [start] / [stopAll].
 *
 * All voices must run at [sampleRate]. When more than [maxVoices] sound at once, the oldest is stopped.
 */
class OGSynthEngine(val sampleRate: Int = 44100, val maxVoices: Int = 32) {

    private val voices = AtomicReference<List<OGSynthVoice>>(emptyList())
    private val scratch = FloatArray(BLOCK_FRAMES)
    private val block = FloatArray(BLOCK_FRAMES * 2)
    private var blockPos = BLOCK_FRAMES   // frames of [block] already handed out

    /** Number of voices currently sounding (including ones fading out). */
    val activeVoices: Int get() = voices.load().count { it.isPlaying }

    /**
     * Add [source] (generated at [sourceRate] Hz) as a new voice at [volume] and [pan] and return its
     * handle. Also prunes voices that have finished.
     */
    fun start(source: OGAudioSource, sourceRate: Int, volume: Float = 1f, pan: Float = 0f): OGSynthVoice {
        require(sourceRate == sampleRate) {
            "sound is at $sourceRate Hz but this player runs at $sampleRate Hz — author it at $sampleRate Hz"
        }
        val voice = OGSynthVoice(source, volume, pan)
        while (true) {
            val current = voices.load()
            val playing = current.filter { it.isPlaying }
            playing.take((playing.size - maxVoices + 1).coerceAtLeast(0)).forEach { it.stop() }
            if (voices.compareAndSet(current, playing + voice)) return voice
        }
    }

    /** Stop every voice (with the short de-click fade). */
    fun stopAll() {
        voices.load().forEach { it.stop() }
        prune()
    }

    /**
     * Fill `out[0 until 2 * frames]` with the next [frames] of the mix as **interleaved stereo**
     * (`L, R, L, R, …`), audio thread only. Each channel is soft-limited once ([ogSoftClip]).
     */
    fun render(out: FloatArray, frames: Int = out.size / 2) {
        var f = 0
        while (f < frames) {
            if (blockPos == BLOCK_FRAMES) { renderBlock(); blockPos = 0 }
            val n = minOf(frames - f, BLOCK_FRAMES - blockPos)
            block.copyInto(out, 2 * f, 2 * blockPos, 2 * (blockPos + n))
            f += n
            blockPos += n
        }
    }

    private fun renderBlock() {
        block.fill(0f)
        for (voice in voices.load()) voice.mixInto(block, scratch)
        for (i in block.indices) block[i] = ogSoftClip(block[i])
    }

    private fun prune() {
        while (true) {
            val now = voices.load()
            if (now.all { it.isPlaying } || voices.compareAndSet(now, now.filter { it.isPlaying })) return
        }
    }

    /** Drop every voice immediately (used when the output shuts down). */
    internal fun clear() {
        voices.exchange(emptyList()).forEach { it.finish() }
    }

    companion object {
        /** Frames synthesized per internal block (≈ 5.8 ms at 44.1 kHz). */
        const val BLOCK_FRAMES = 256
    }
}
