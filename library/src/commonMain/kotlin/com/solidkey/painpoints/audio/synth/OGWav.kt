package com.solidkey.painpoints.audio.synth

/** Encodes mono float PCM as an in-memory WAV file (16-bit signed, little-endian, mono). */
object OGWav {

    private const val HEADER_SIZE = 44

    /** Encode [pcm] (samples in `[-1, 1]`, clamped) at [sampleRate] Hz. Empty input → empty array. */
    fun encode(pcm: FloatArray, sampleRate: Int): ByteArray {
        if (pcm.isEmpty()) return ByteArray(0)
        val dataSize = pcm.size * 2
        val buf = ByteArray(HEADER_SIZE + dataSize)
        fun ascii(off: Int, s: String) = s.forEachIndexed { i, c -> buf[off + i] = c.code.toByte() }
        fun le2(off: Int, v: Int) { buf[off] = v.toByte(); buf[off + 1] = (v shr 8).toByte() }
        fun le4(off: Int, v: Int) { le2(off, v); le2(off + 2, v shr 16) }

        ascii(0, "RIFF"); le4(4, HEADER_SIZE - 8 + dataSize); ascii(8, "WAVE")
        ascii(12, "fmt "); le4(16, 16)        // fmt chunk size
        le2(20, 1)                             // PCM
        le2(22, 1)                             // mono
        le4(24, sampleRate)
        le4(28, sampleRate * 2)                // byte rate
        le2(32, 2)                             // block align
        le2(34, 16)                            // bits per sample
        ascii(36, "data"); le4(40, dataSize)

        var off = HEADER_SIZE
        for (s in pcm) {
            le2(off, (s.coerceIn(-1f, 1f) * 32767f).toInt())
            off += 2
        }
        return buf
    }
}
