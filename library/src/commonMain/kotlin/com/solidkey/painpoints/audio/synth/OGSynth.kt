package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.math.PI
import kotlin.math.sin

/**
 * Pure-Kotlin DSP engine that generates PCM samples from an [OGSynthSpec].
 *
 * Two uses:
 *  1. **Platform audio output** — call [render] to get a `FloatArray` of all samples, then hand it
 *     to [OGSynthPlayer] (which writes to `AudioTrack` / `AVAudioEngine` / Web Audio).
 *  2. **Audio-reactive pipeline** — [OGSynth] implements [OGAudioSource], so you can pass it
 *     directly to `rememberOGAudioReactive` to close the generate→analyse→visualise loop without
 *     any microphone or hardware.
 *
 * The engine is stateful: successive [read] calls advance the playhead. Call [reset] to replay from
 * the start. For one-shot rendering prefer [render], which is stateless (creates its own engine).
 */
class OGSynth(val spec: OGSynthSpec) : OGAudioSource {

    private var samplePos = 0L

    private val totalSamples: Long =
        if (spec.durationMs > 0f) (spec.durationMs * spec.sampleRate / 1000f).toLong()
        else Long.MAX_VALUE

    private val attackSamples = (spec.attackMs * spec.sampleRate / 1000f).toLong().coerceAtLeast(1L)
    private val decaySamples = (spec.decayMs * spec.sampleRate / 1000f).toLong()
    private val sustainStartSample = attackSamples + decaySamples
    private val releaseSamples = (spec.releaseMs * spec.sampleRate / 1000f).toLong().coerceAtLeast(1L)
    private val releaseStartSample: Long =
        (totalSamples - releaseSamples).coerceAtLeast(sustainStartSample)

    /** `true` once every sample in the envelope has been generated (always `false` for infinite specs). */
    val isDone: Boolean get() = samplePos >= totalSamples

    /** Reset the playhead to the beginning. */
    fun reset() { samplePos = 0L; phase = 0.0 }

    /**
     * Render the entire sound to a new `FloatArray`. Stateless — does not advance this instance's
     * playhead. For infinite specs ([OGSynthSpec.durationMs] == 0) this returns an empty array.
     */
    fun render(): FloatArray {
        if (spec.durationMs <= 0f) return FloatArray(0)
        val engine = OGSynth(spec)
        return FloatArray(totalSamples.toInt()).also { engine.read(it) }
    }

    /**
     * Render to a WAV-encoded [ByteArray] (16-bit mono PCM, little-endian). Useful for passing
     * directly to platform audio APIs that accept in-memory audio data (e.g. iOS `AVAudioPlayer(data:)`).
     * Returns an empty array for infinite specs.
     */
    fun renderWav(): ByteArray {
        val pcm = render()
        if (pcm.isEmpty()) return ByteArray(0)
        val dataSize = pcm.size * 2            // 16-bit = 2 bytes per sample
        val headerSize = 44
        val buf = ByteArray(headerSize + dataSize)
        fun Int.le4(off: Int) { buf[off] = (this and 0xff).toByte(); buf[off+1] = ((this shr 8) and 0xff).toByte(); buf[off+2] = ((this shr 16) and 0xff).toByte(); buf[off+3] = ((this shr 24) and 0xff).toByte() }
        fun Int.le2(off: Int) { buf[off] = (this and 0xff).toByte(); buf[off+1] = ((this shr 8) and 0xff).toByte() }
        // RIFF header
        buf[0]='R'.code.toByte(); buf[1]='I'.code.toByte(); buf[2]='F'.code.toByte(); buf[3]='F'.code.toByte()
        (headerSize - 8 + dataSize).le4(4)
        buf[8]='W'.code.toByte(); buf[9]='A'.code.toByte(); buf[10]='V'.code.toByte(); buf[11]='E'.code.toByte()
        // fmt chunk
        buf[12]='f'.code.toByte(); buf[13]='m'.code.toByte(); buf[14]='t'.code.toByte(); buf[15]=' '.code.toByte()
        16.le4(16)         // chunk size
        1.le2(20)          // PCM
        1.le2(22)          // mono
        spec.sampleRate.le4(24)
        (spec.sampleRate * 2).le4(28)   // byteRate
        2.le2(32)          // blockAlign
        16.le2(34)         // bitsPerSample
        // data chunk
        buf[36]='d'.code.toByte(); buf[37]='a'.code.toByte(); buf[38]='t'.code.toByte(); buf[39]='a'.code.toByte()
        dataSize.le4(40)
        // PCM samples: float → int16, little-endian
        var off = 44
        for (s in pcm) {
            val v = (s.coerceIn(-1f, 1f) * 32767f).toInt()
            buf[off++] = (v and 0xff).toByte()
            buf[off++] = ((v shr 8) and 0xff).toByte()
        }
        return buf
    }

    // ── OGAudioSource ─────────────────────────────────────────────────────────

    /**
     * Write the next chunk of synthesized samples into [out] and return how many were written
     * (`0` once [isDone]). Advances the internal playhead.
     */
    override fun read(out: FloatArray): Int {
        var written = 0
        for (i in out.indices) {
            if (samplePos >= totalSamples) break
            val t = samplePos.toDouble() / spec.sampleRate
            out[i] = (oscillator(samplePos, t) * envelope(samplePos) * tremolo(samplePos) * spec.amplitude)
                .toFloat().coerceIn(-1f, 1f)
            samplePos++
            written++
        }
        return written
    }

    // ── DSP ───────────────────────────────────────────────────────────────────

    // Phase accumulator for band-limited frequency sweep — avoids clicks on frequency changes.
    private var phase = 0.0

    private fun oscillator(sample: Long, t: Double): Float {
        val freq = currentFrequency(sample).toDouble()
        phase += 2.0 * PI * freq / spec.sampleRate
        return when (spec.waveform) {
            OGWaveform.SINE   -> sin(phase).toFloat()
            OGWaveform.SQUARE -> if (phase % (2.0 * PI) < PI) 1f else -1f
            OGWaveform.SAW    -> ((phase % (2.0 * PI)) / PI - 1.0).toFloat()
            OGWaveform.NOISE  -> noise(sample)
        }
    }

    /** Linear pitch sweep from [OGSynthSpec.frequency] → [OGSynthSpec.frequencyEnd] over duration. */
    private fun currentFrequency(sample: Long): Float {
        if (spec.frequencyEnd <= 0f || totalSamples <= 1L) return spec.frequency
        val t = (sample.toFloat() / (totalSamples - 1).coerceAtLeast(1L)).coerceIn(0f, 1f)
        return spec.frequency + (spec.frequencyEnd - spec.frequency) * t
    }

    /** Tremolo: cyclic amplitude modulation at [OGSynthSpec.tremoloRate] Hz. */
    private fun tremolo(sample: Long): Float {
        if (spec.tremoloRate <= 0f || spec.tremoloDepth <= 0f) return 1f
        val t = sample.toDouble() / spec.sampleRate
        val mod = ((1.0 + sin(2.0 * PI * spec.tremoloRate * t)) / 2.0).toFloat()  // 0..1
        return 1f - spec.tremoloDepth * (1f - mod)
    }

    private fun envelope(sample: Long): Float = when {
        sample < attackSamples ->
            sample.toFloat() / attackSamples
        sample < sustainStartSample -> {
            val t = (sample - attackSamples).toFloat() / decaySamples.coerceAtLeast(1L)
            1f - t * (1f - spec.sustain)
        }
        sample < releaseStartSample -> spec.sustain
        else -> {
            val t = (sample - releaseStartSample).toFloat() / releaseSamples
            (spec.sustain * (1f - t)).coerceAtLeast(0f)
        }
    }

    private fun noise(sample: Long): Float {
        var x = (sample * 2654435761L) and 0x7fffffffL
        x = x xor (x shr 13)
        x = (x * 1274126177L) and 0x7fffffffL
        return (x.toFloat() / 0x3fffffffL) - 1f
    }
}
