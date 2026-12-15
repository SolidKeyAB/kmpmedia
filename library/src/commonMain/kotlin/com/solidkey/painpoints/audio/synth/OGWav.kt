package com.solidkey.painpoints.audio.synth

/**
 * In-memory WAV: [encode] mono float PCM to a 16-bit file, and [decode] a RIFF/WAVE file (PCM 8/16/
 * 24/32-bit, IEEE float 32/64, or WAVE_FORMAT_EXTENSIBLE of those) back to mono [OGPcm].
 */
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

    /**
     * Decode a WAV file to mono [OGPcm] (multi-channel audio is averaged). Returns `null` when [bytes]
     * is not a RIFF/WAVE file or uses an unsupported encoding (e.g. ADPCM).
     */
    fun decode(bytes: ByteArray): OGPcm? {
        fun ascii(off: Int, len: Int) = (0 until len).map { bytes[off + it].toInt().toChar() }.joinToString("")
        fun u8(off: Int) = bytes[off].toInt() and 0xff
        fun le2(off: Int) = u8(off) or (u8(off + 1) shl 8)
        fun le4(off: Int) = le2(off) or (le2(off + 2) shl 16)
        if (bytes.size < 12 || ascii(0, 4) != "RIFF" || ascii(8, 4) != "WAVE") return null

        var format = -1; var channels = 0; var rate = 0; var bits = 0
        var dataOff = -1; var dataLen = 0
        var off = 12
        while (off + 8 <= bytes.size) {
            val id = ascii(off, 4)
            val len = le4(off + 4)
            val body = off + 8
            if (len < 0 || body > bytes.size) return null
            when (id) {
                "fmt " -> {
                    if (len < 16) return null
                    format = le2(body); channels = le2(body + 2); rate = le4(body + 4); bits = le2(body + 14)
                    if (format == 0xFFFE && len >= 26) format = le2(body + 24)   // extensible: sub-format GUID head
                }
                "data" -> { dataOff = body; dataLen = minOf(len, bytes.size - body) }
            }
            off = body + len + (len and 1)   // chunks are word-aligned
        }
        if (dataOff < 0 || channels <= 0 || rate <= 0) return null
        val bytesPerSample = bits / 8
        val frameBytes = bytesPerSample * channels
        if (frameBytes <= 0) return null
        val read: (Int) -> Float = when {
            format == 1 && bits == 8 -> { o -> (u8(o) - 128) / 128f }
            format == 1 && bits == 16 -> { o -> (le2(o).toShort()) / 32768f }
            format == 1 && bits == 24 -> { o -> ((u8(o) or (u8(o + 1) shl 8) or (u8(o + 2) shl 16)) shl 8 shr 8) / 8388608f }
            format == 1 && bits == 32 -> { o -> le4(o) / 2147483648f }
            format == 3 && bits == 32 -> { o -> Float.fromBits(le4(o)) }
            format == 3 && bits == 64 -> { o -> Double.fromBits((le4(o).toLong() and 0xffffffffL) or (le4(o + 4).toLong() shl 32)).toFloat() }
            else -> return null
        }
        val frames = dataLen / frameBytes
        val out = FloatArray(frames)
        for (f in 0 until frames) {
            var sum = 0f
            val base = dataOff + f * frameBytes
            for (c in 0 until channels) sum += read(base + c * bytesPerSample)
            out[f] = sum / channels
        }
        return OGPcm(out, rate)
    }
}
