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

    fun read(out: FloatArray): Int {
        out.fill(0f)
        // Sources size their chunk from the array they get, so the scratch buffer must match exactly.
        if (temp.size != out.size) temp = FloatArray(out.size)
        var maxWritten = 0
        for (k in sources.indices) {   // index loop: no iterator allocation on the audio thread
            val source = sources[k]
            temp.fill(0f)
            val n = source.read(temp)
            var g = gains[k]
            val t = targets[k]
            if (g == 1f && t == 1f) {
                for (i in 0 until n) out[i] += temp[i]
            } else {
                for (i in 0 until n) {
                    g = if (g < t) minOf(t, g + gainStep) else maxOf(t, g - gainStep)
                    out[i] += temp[i] * g
                }
                gains[k] = g
            }
            if (n > maxWritten) maxWritten = n
        }
        return maxWritten
    }
}
