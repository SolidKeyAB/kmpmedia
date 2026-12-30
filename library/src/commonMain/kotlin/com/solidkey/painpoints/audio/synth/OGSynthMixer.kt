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
 * **Balance** pan law shared by every stereo placement in the synth (a voice's [pan], a song track's
 * [OGSynthTrack.pan]): the centre plays the sound unchanged in both channels, and moving off-centre
 * attenuates only the far channel, so a hard-panned sound carries about 3 dB less power than centred. `pan` is `-1` (left) .. `0` (centre) .. `1`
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
 * placement is the source's own. The reverb send is fed from the pre-pan mono sum, so a part's reverb
 * level does not depend on where it is panned. Consumers that only need mono — the reactive meters and the offline
 * mixdown — keep calling [OGAudioSource.read], which sums every part to centre as before.
 */
interface OGStereoSource : OGAudioSource {
    /**
     * Write up to `mono.size` interleaved stereo frames (`L, R, L, R, …`) into [out]
     * (`2 * mono.size` floats) and the same frames' **pre-pan** mono sum into [mono]. Return the number
     * of frames written (`0` if none this call). Non-blocking, like [OGAudioSource.read].
     */
    fun readStereo(out: FloatArray, mono: FloatArray): Int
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
     * Like [read] but also places each source at its [pans] position into interleaved stereo [out]
     * (`2 * mono.size` floats), with the same stem [gains] ramp. [mono] gets the pre-pan sum ([read]).
     */
    fun readStereo(out: FloatArray, mono: FloatArray): Int {
        out.fill(0f)
        mono.fill(0f)
        return mix(mono.size) { k, n ->
            val gl = ogLeftGain(1f, pans[k])
            val gr = ogRightGain(1f, pans[k])
            for (i in 0 until n) {
                val s = temp[i]
                mono[i] += s
                out[2 * i] += s * gl
                out[2 * i + 1] += s * gr
            }
        }
    }

    /**
     * Advance every source (and its stem gain ramp) by [frames] as [read] would, without synthesizing
     * any of them ([ogSkip]). Returns what [read] would have returned.
     */
    fun skip(frames: Int): Int = mix(frames, silent = true) { _, _ -> }

    /**
     * Read `frames` frames of each source into [temp], apply its stem gain ramp in place, and hand the
     * result to [add]. Returns the longest frame count any source produced. Inline, so the audio
     * thread allocates no lambda.
     *
     * A source that cannot be heard — all of them when [silent], else a stem faded fully out (gain and
     * target both `0`) — is only advanced with [ogSkip] and not handed to [add]; it would add zeros.
     */
    private inline fun mix(frames: Int, silent: Boolean = false, add: (k: Int, n: Int) -> Unit): Int {
        // Sources size their chunk from the array they get, so the scratch buffer must match exactly.
        if (temp.size != frames) temp = FloatArray(frames)
        var maxWritten = 0
        for (k in sources.indices) {   // index loop: no iterator allocation on the audio thread
            var g = gains[k]
            val t = targets[k]
            val heard = !silent && (g != 0f || t != 0f)
            val n = if (heard) {
                temp.fill(0f)
                sources[k].read(temp)
            } else ogSkip(sources[k], temp)
            if (g != 1f || t != 1f) {
                for (i in 0 until n) {
                    g = if (g < t) minOf(t, g + gainStep) else maxOf(t, g - gainStep)
                    if (heard) temp[i] *= g
                }
                gains[k] = g
            }
            if (heard) add(k, n)
            if (n > maxWritten) maxWritten = n
        }
        return maxWritten
    }
}

/**
 * Advance [source] by `scratch.size` frames as a read would, discarding the output, and return the
 * count a read would have returned. The library's own sources skip without synthesizing
 * ([OGSynth.skip]); any other source can only be advanced by reading it, into [scratch].
 */
internal fun ogSkip(source: OGAudioSource, scratch: FloatArray): Int = when (source) {
    is OGSynth -> source.skip(scratch.size)
    is OGSynthTrack.Player -> source.skip(scratch.size)
    is OGSynthScene.Player -> source.skip(scratch.size)
    is OGSynthSong.Player -> source.skip(scratch.size)
    is OGPcmSource -> source.skip(scratch.size)
    else -> { scratch.fill(0f); source.read(scratch) }
}
