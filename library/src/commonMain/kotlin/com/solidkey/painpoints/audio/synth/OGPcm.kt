package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource

/**
 * A decoded, mono audio clip: [samples] in `-1..1` at [sampleRate] Hz. Get one from
 * [OGAudioDecoder.decode] (WAV everywhere; MP3/AAC/… through the platform decoder) and play it through
 * the synth mixer with [OGSynthPlayer.playPcm] — so recorded sounds get the same pitch, variation,
 * pan, reverb, buses and limiter as synthesized ones.
 */
class OGPcm(val samples: FloatArray, val sampleRate: Int) {
    /** Length in milliseconds. */
    val durationMs: Float get() = if (sampleRate > 0) samples.size * 1000f / sampleRate else 0f
}

/**
 * Streams an [OGPcm] at an output [outputRate], transposed by [pitch] (`2` = an octave up and half as
 * long), with 4-point Hermite interpolation between samples. With [loop] it wraps seamlessly and plays
 * until [noteOff], which then lets the current pass finish.
 */
class OGPcmSource(
    private val pcm: OGPcm,
    outputRate: Int,
    pitch: Float = 1f,
    private val loop: Boolean = false,
) : OGAudioSource, OGReleasable {

    private val data = pcm.samples
    private val step: Double = pitch.coerceIn(0.05f, 20f).toDouble() * pcm.sampleRate / outputRate
    private var pos = 0.0
    private var looping = loop

    /** `true` once the clip has played out. */
    val isDone: Boolean get() = !looping && pos >= data.size

    /** Stop looping; the current pass plays to its end. */
    override fun noteOff() { looping = false }

    override fun read(out: FloatArray): Int = play(out, out.size)

    /** Advance by [frames] as [read] would, without interpolating any samples. */
    internal fun skip(frames: Int): Int = play(null, frames)

    /** Write the next [frames] into [out], or only move the read position when [out] is `null`. */
    private fun play(out: FloatArray?, frames: Int): Int {
        val n = data.size
        if (n == 0) return 0
        var written = 0
        while (written < frames) {
            if (pos >= n) {
                if (!looping) break
                pos -= n
            }
            if (out != null) {
                val i = pos.toInt()
                val t = (pos - i).toFloat()
                out[written] = hermite(at(i - 1), at(i), at(i + 1), at(i + 2), t)
            }
            written++
            pos += step
        }
        return written
    }

    /** Sample [i], wrapping when looping and clamping to silence past the ends otherwise. */
    private fun at(i: Int): Float {
        val n = data.size
        return when {
            i in 0 until n -> data[i]
            loop -> data[((i % n) + n) % n]
            else -> 0f
        }
    }

    private fun hermite(y0: Float, y1: Float, y2: Float, y3: Float, t: Float): Float {
        val c1 = 0.5f * (y2 - y0)
        val c2 = y0 - 2.5f * y1 + 2f * y2 - 0.5f * y3
        val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
        return ((c3 * t + c2) * t + c1) * t + y1
    }
}

/**
 * Decode an audio file's bytes to mono [OGPcm]: WAV is parsed in common code on every platform; other
 * formats go to the platform decoder (Android `MediaCodec`, iOS `AVAudioFile`, web
 * `decodeAudioData`), so what decodes is whatever that platform supports (MP3 / AAC / M4A everywhere
 * in practice; OGG Vorbis on Android and web). Returns `null` when the bytes cannot be decoded.
 */
object OGAudioDecoder {
    suspend fun decode(bytes: ByteArray): OGPcm? = OGWav.decode(bytes) ?: ogPlatformDecodeAudio(bytes)
}

/** Platform decoder for non-WAV audio; `null` when the format is unsupported or the data is bad. */
internal expect suspend fun ogPlatformDecodeAudio(bytes: ByteArray): OGPcm?
