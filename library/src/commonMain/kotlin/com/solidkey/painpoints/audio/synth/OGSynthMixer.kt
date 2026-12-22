package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

private const val KNEE = 0.8f

/**
 * Soft limiter used at every mix point: identity below ±0.8, then a tanh knee that approaches ±1
 * smoothly instead of chopping the waveform (hard clipping is what makes stacked sounds crackle).
 * Slope is continuous at the knee, so quiet sounds are bit-identical and loud ones stay clean.
 */
internal fun ogSoftClip(x: Float): Float {
    val a = abs(x)
    if (a <= KNEE) return x
    return sign(x) * (KNEE + (1f - KNEE) * tanh((a - KNEE) / (1f - KNEE)))
}

/**
 * Constant-ish **balance** pan law shared by every stereo placement in the synth (a voice's [pan],
 * a song track's [OGSynthTrack.pan]): the centre plays the sound unchanged in both channels, and
 * moving off-centre attenuates only the far channel. `pan` is `-1` (left) .. `0` (centre) .. `1`
 * (right). Having one definition keeps the per-voice and per-track images identical.
 */
internal fun ogLeftGain(volume: Float, pan: Float) = volume * minOf(1f, 1f - pan)
internal fun ogRightGain(volume: Float, pan: Float) = volume * minOf(1f, 1f + pan)

/**
 * An [OGAudioSource] that can also render itself **already placed in the stereo field** as interleaved
 * `L, R, L, R, …` — used when a source mixes several independently-panned parts (an [OGSynthSong] whose
 * tracks have their own [OGSynthTrack.pan]) that a single mono stream could not carry.
 *
 * When a voice's source is an [OGStereoSource], [OGSynthEngine] reads it with [readStereo] and applies
 * only volume (and the voice's own [OGSynthVoice.pan] as a master balance on top); the per-part
 * placement is the source's own. Consumers that only need mono — the reactive meters and the offline
 * mixdown — keep calling [OGAudioSource.read], which sums every part to centre as before.
 */
interface OGStereoSource : OGAudioSource {
    /**
     * Write up to `out.size / 2` interleaved stereo frames (`L, R, L, R, …`) into [out] and return the
     * number of frames written (`0` if none this call). Non-blocking, like [OGAudioSource.read].
     */
    fun readStereo(out: FloatArray): Int
}

/**
 * Streams the plain sum of several same-rate [OGAudioSource]s — no limiting here, so a scene or song
 * inside [OGSynthPlayer] is limited exactly once, by the master limiter. Offline renders
 * ([OGSynthScene.render], [OGSynthSong.render]) soft-limit their finished mix once with [ogSoftClip].
 * Returns the longest chunk any source produced; `0` once every source is exhausted. Shared by
 * [OGSynthScene.Player] and [OGSynthSong.Player].
 */
internal class OGSynthMixer(private val sources: List<OGAudioSource>) {

    private var temp = FloatArray(0)

    /** Per-source gain, moving toward [targets] by at most [gainStep] per sample (`1` = unity). */
    val gains = FloatArray(sources.size) { 1f }
    val targets = FloatArray(sources.size) { 1f }
    var gainStep = 1f

    /** Per-source stereo pan (`-1`..`1`), applied only by [readStereo]; `0` = centre (the mono default). */
    val pans = FloatArray(sources.size) { 0f }

    /** Mono sum of every source into [out]. */
    fun read(out: FloatArray): Int {
        out.fill(0f)
        return mix(out.size) { k, n ->
            for (i in 0 until n) out[i] += temp[i]
        }
    }

    /**
     * Like [read] but places each source at its [pans] position into interleaved stereo [out]
     * (`2 * frames` floats), with the same stem [gains] ramp as the mono path.
     */
    fun readStereo(out: FloatArray): Int {
        out.fill(0f)
        return mix(out.size / 2) { k, n ->
            val gl = ogLeftGain(1f, pans[k])
            val gr = ogRightGain(1f, pans[k])
            for (i in 0 until n) {
                out[2 * i] += temp[i] * gl
                out[2 * i + 1] += temp[i] * gr
            }
        }
    }

    /**
     * Read `frames` frames of each source into [temp], apply its stem gain ramp in place, and hand the
     * result to [add]. Returns the longest frame count any source produced. Inline, so the audio
     * thread allocates no lambda.
     */
    private inline fun mix(frames: Int, add: (k: Int, n: Int) -> Unit): Int {
        // Sources size their chunk from the array they get, so the scratch buffer must match exactly.
        if (temp.size != frames) temp = FloatArray(frames)
        var maxWritten = 0
        for (k in sources.indices) {   // index loop: no iterator allocation on the audio thread
            temp.fill(0f)
            val n = sources[k].read(temp)
            var g = gains[k]
            val t = targets[k]
            if (g != 1f || t != 1f) {
                for (i in 0 until n) {
                    g = if (g < t) minOf(t, g + gainStep) else maxOf(t, g - gainStep)
                    temp[i] *= g
                }
                gains[k] = g
            }
            add(k, n)
            if (n > maxWritten) maxWritten = n
        }
        return maxWritten
    }
}
