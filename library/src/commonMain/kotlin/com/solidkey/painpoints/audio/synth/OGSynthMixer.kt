package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource

/**
 * Streams the sum of several same-rate [OGAudioSource]s, clamping the summed sample once to
 * `[-1, 1]` (so the result does not depend on source order). Returns the longest chunk any source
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
        for (i in 0 until maxWritten) out[i] = out[i].coerceIn(-1f, 1f)
        return maxWritten
    }
}
