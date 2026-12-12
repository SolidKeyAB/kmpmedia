@file:OptIn(ExperimentalAtomicApi::class)

package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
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
 */
class OGSynthVoice internal constructor(internal val source: OGAudioSource) {

    private val state = AtomicInt(PLAYING)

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

    /**
     * Mix up to [length] samples of this voice into [mix], using [scratch] (size == length).
     * Returns `false` once the voice is finished and should be dropped.
     */
    internal fun mixInto(mix: FloatArray, scratch: FloatArray, length: Int): Boolean {
        when (state.load()) {
            FINISHED -> return false
            RELEASE_REQUESTED -> if (!releaseApplied) { (source as OGReleasable).noteOff(); releaseApplied = true }
            STOP_REQUESTED -> if (fadeRemaining < 0) fadeRemaining = DECLICK_SAMPLES
        }
        scratch.fill(0f)
        val n = source.read(scratch)
        for (i in 0 until n) {
            var s = scratch[i]
            if (fadeRemaining >= 0) {
                s *= fadeRemaining.toFloat() / DECLICK_SAMPLES
                if (fadeRemaining > 0) fadeRemaining--
            }
            mix[i] += s
        }
        val done = n < length || fadeRemaining == 0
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
    }
}

/**
 * Polyphonic streaming mixer behind [OGSynthPlayer]. The platform output pulls blocks with [render]
 * on its audio thread; any thread may [start] voices. Every voice is synthesized block by block as it
 * plays — nothing is pre-rendered, so infinite sounds work and [OGSynthPlayer.play] returns at once.
 *
 * All voices must run at [sampleRate]. When more than [maxVoices] sound at once, the oldest is stopped.
 */
class OGSynthEngine(val sampleRate: Int = 44100, val maxVoices: Int = 32) {

    private val voices = AtomicReference<List<OGSynthVoice>>(emptyList())
    private var scratch = FloatArray(0)

    /** Number of voices currently sounding (including ones fading out). */
    val activeVoices: Int get() = voices.load().size

    /** Add [source] (generated at [sourceRate] Hz) as a new voice and return its handle. */
    fun start(source: OGAudioSource, sourceRate: Int): OGSynthVoice {
        require(sourceRate == sampleRate) {
            "sound is at $sourceRate Hz but this player runs at $sampleRate Hz — author it at $sampleRate Hz"
        }
        val voice = OGSynthVoice(source)
        while (true) {
            val current = voices.load()
            val playing = current.filter { it.isPlaying }
            playing.take((playing.size - maxVoices + 1).coerceAtLeast(0)).forEach { it.stop() }
            if (voices.compareAndSet(current, current + voice)) return voice
        }
    }

    /** Stop every voice (with the short de-click fade). */
    fun stopAll() = voices.load().forEach { it.stop() }

    /**
     * Fill `out[0 until length]` with the next block of the mix (audio thread only). Voices that run
     * out are dropped. The sum is soft-limited once ([ogSoftClip]).
     */
    fun render(out: FloatArray, length: Int = out.size) {
        out.fill(0f, 0, length)
        if (scratch.size != length) scratch = FloatArray(length)
        val current = voices.load()
        if (current.isEmpty()) return
        var finished: MutableList<OGSynthVoice>? = null
        for (voice in current) {
            if (!voice.mixInto(out, scratch, length)) {
                (finished ?: mutableListOf<OGSynthVoice>().also { finished = it }).add(voice)
            }
        }
        for (i in 0 until length) out[i] = ogSoftClip(out[i])
        finished?.let { done ->
            while (true) {
                val now = voices.load()
                if (voices.compareAndSet(now, now - done.toSet())) break
            }
        }
    }

    /** Drop every voice immediately (used when the output shuts down). */
    internal fun clear() {
        voices.exchange(emptyList()).forEach { it.finish() }
    }
}
