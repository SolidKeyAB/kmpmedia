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
 * Streams the sum of several same-rate [OGAudioSource]s, soft-limiting the summed sample once with
 * [ogSoftClip] (so the result does not depend on source order). Returns the longest chunk any source
 * produced; `0` once every source is exhausted. Shared by [OGSynthScene.Player] and [OGSynthSong.Player].
 */
internal class OGSynthMixer(private val sources: List<OGAudioSource>) {

    private var temp = FloatArray(0)

    fun read(out: FloatArray): Int {
        out.fill(0f)
        // Sources size their chunk from the array they get, so the scratch buffer must match exactly.
        if (temp.size != out.size) temp = FloatArray(out.size)
        var maxWritten = 0
        for (source in sources) {
            temp.fill(0f)
            val n = source.read(temp)
            for (i in 0 until n) out[i] += temp[i]
            if (n > maxWritten) maxWritten = n
        }
        for (i in 0 until maxWritten) out[i] = ogSoftClip(out[i])
        return maxWritten
    }
}
