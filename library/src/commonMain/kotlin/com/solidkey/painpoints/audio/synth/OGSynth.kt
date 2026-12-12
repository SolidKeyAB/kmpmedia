package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin DSP engine that generates mono PCM samples from an [OGSynthSpec].
 *
 * Two uses:
 *  1. **Platform audio output** — [OGSynthPlayer] renders through this engine and hands the PCM to
 *     the platform (Android `AudioTrack`, iOS `AVAudioPlayer` via [OGWav]).
 *  2. **Audio-reactive pipeline** — [OGSynth] implements [OGAudioSource], so you can pass it
 *     directly to `rememberOGAudioReactive` to close the generate→analyse→visualise loop without
 *     any microphone or hardware.
 *
 * The engine is stateful: successive [read] calls advance the playhead. Call [reset] to replay from
 * the start, or [noteOff] to begin the release phase now (the way to end an infinite spec cleanly).
 * For one-shot rendering prefer [render], which is stateless (creates its own engine).
 *
 * SQUARE and SAW are band-limited with PolyBLEP (the hard edges are smoothed over one sample), so
 * they stay clean at high pitches and through sweeps instead of aliasing into harsh fizz. NOISE is white noise through a one-pole low-pass whose cutoff is the
 * current frequency, so `frequency` / `frequencyEnd` shape its colour (60 Hz = rumble, 5 kHz = hiss).
 */
class OGSynth(val spec: OGSynthSpec) : OGAudioSource, OGReleasable {

    private val sampleRate = spec.sampleRate
    private val amplitude = spec.amplitude.coerceIn(0f, 1f)

    private val specTotalSamples: Long =
        if (spec.durationMs > 0f) msToSamples(spec.durationMs) else Long.MAX_VALUE
    private val attackSamples = msToSamples(spec.attackMs).coerceAtLeast(1L)
    private val decaySamples = msToSamples(spec.decayMs)
    private val releaseSamples = msToSamples(spec.releaseMs).coerceAtLeast(1L)

    // A finite sound always releases before it ends. When it is shorter than attack + release the
    // release is shortened rather than skipped, so the tail never hard-cuts mid-attack.
    private val specReleaseStart: Long =
        if (specTotalSamples == Long.MAX_VALUE) Long.MAX_VALUE
        else (specTotalSamples - releaseSamples).coerceAtLeast(minOf(attackSamples, specTotalSamples / 2))

    private var samplePos = 0L
    private var totalSamples = specTotalSamples
    private var releaseStart = specReleaseStart
    private var phase = 0.0
    private var noiseState = 0.0

    /** `true` once every sample has been generated (for infinite specs only after [noteOff]). */
    val isDone: Boolean get() = samplePos >= totalSamples

    /** Reset the playhead (and any [noteOff]) to the beginning. */
    fun reset() {
        samplePos = 0L; phase = 0.0; noiseState = 0.0
        totalSamples = specTotalSamples; releaseStart = specReleaseStart
    }

    /**
     * Start the release phase now: the level ramps from wherever the envelope currently is down to
     * silence over [OGSynthSpec.releaseMs], then the engine is [isDone]. No-op if already releasing.
     */
    override fun noteOff() {
        if (samplePos >= releaseStart) return
        releaseStart = samplePos
        totalSamples = samplePos + releaseSamples
    }

    /**
     * Render the entire sound to a new `FloatArray` on the calling thread. Stateless — does not
     * advance this instance's playhead. For infinite specs ([OGSynthSpec.durationMs] == 0) this
     * returns an empty array.
     */
    fun render(): FloatArray {
        if (specTotalSamples == Long.MAX_VALUE) return FloatArray(0)
        return FloatArray(specTotalSamples.toInt()).also { OGSynth(spec).read(it) }
    }

    /** [render] encoded as a WAV file via [OGWav]. Empty for infinite specs. */
    fun renderWav(): ByteArray = OGWav.encode(render(), sampleRate)

    // ── OGAudioSource ─────────────────────────────────────────────────────────

    /**
     * Write the next chunk of synthesized samples into [out] and return how many were written
     * (`0` once [isDone]). Advances the internal playhead.
     */
    override fun read(out: FloatArray): Int = read(out, 0, out.size)

    /** [read] into `out[offset until offset + length]`; returns how many samples were written. */
    fun read(out: FloatArray, offset: Int, length: Int): Int {
        var written = 0
        for (i in offset until offset + length) {
            if (samplePos >= totalSamples) break
            out[i] = (oscillator(samplePos) * envelope(samplePos) * tremolo(samplePos) * amplitude)
                .coerceIn(-1f, 1f)
            samplePos++
            written++
        }
        return written
    }

    // ── DSP ───────────────────────────────────────────────────────────────────

    private fun msToSamples(ms: Float): Long = (ms * sampleRate / 1000f).toLong()

    private fun oscillator(sample: Long): Float {
        val freq = currentFrequency(sample).toDouble()
        // Phase accumulator (wrapped) — continuous through pitch sweeps, no clicks, no precision drift.
        phase = (phase + TWO_PI * freq / sampleRate) % TWO_PI
        val t = phase / TWO_PI                       // 0..1 position in the cycle
        val dt = (freq / sampleRate).coerceIn(0.0, 0.5)
        return when (spec.waveform) {
            OGWaveform.SINE   -> sin(phase).toFloat()
            OGWaveform.SQUARE -> ((if (t < 0.5) 1.0 else -1.0) + polyBlep(t, dt) - polyBlep((t + 0.5) % 1.0, dt)).toFloat()
            OGWaveform.SAW    -> (2.0 * t - 1.0 - polyBlep(t, dt)).toFloat()
            OGWaveform.NOISE  -> filteredNoise(sample, freq)
        }
    }

    /**
     * PolyBLEP residual (Välimäki & Huovilainen 2007): a 2-sample polynomial correction applied at each
     * discontinuity of a naive waveform, which removes most of the aliasing a hard edge would cause.
     */
    private fun polyBlep(t: Double, dt: Double): Double = when {
        dt <= 0.0 -> 0.0
        t < dt -> { val x = t / dt; x + x - x * x - 1.0 }
        t > 1.0 - dt -> { val x = (t - 1.0) / dt; x * x + x + x + 1.0 }
        else -> 0.0
    }

    /**
     * White noise through a one-pole low-pass at [cutoff] Hz, gain-normalised so the output RMS is
     * the same (1/3) at every cutoff — lowering the frequency darkens the noise without making it quieter.
     */
    private fun filteredNoise(sample: Long, cutoff: Double): Float {
        val fc = cutoff.coerceIn(1.0, sampleRate / 2.0)
        val alpha = 1.0 - exp(-TWO_PI * fc / sampleRate)
        noiseState += alpha * (whiteNoise(sample) - noiseState)
        // One-pole output variance = alpha / (2 − alpha) × input variance; uniform input variance = 1/3.
        val gain = sqrt((2.0 - alpha) / alpha) * NOISE_RMS * sqrt(3.0)
        return (noiseState * gain).toFloat()
    }

    /** Linear pitch sweep from [OGSynthSpec.frequency] → [OGSynthSpec.frequencyEnd] over duration. */
    private fun currentFrequency(sample: Long): Float {
        if (spec.frequencyEnd <= 0f || specTotalSamples == Long.MAX_VALUE || specTotalSamples <= 1L) {
            return spec.frequency
        }
        val t = (sample.toFloat() / (specTotalSamples - 1)).coerceIn(0f, 1f)
        return spec.frequency + (spec.frequencyEnd - spec.frequency) * t
    }

    /** Tremolo: cyclic amplitude modulation at [OGSynthSpec.tremoloRate] Hz. */
    private fun tremolo(sample: Long): Float {
        if (spec.tremoloRate <= 0f || spec.tremoloDepth <= 0f) return 1f
        val t = sample.toDouble() / sampleRate
        val mod = ((1.0 + sin(TWO_PI * spec.tremoloRate * t)) / 2.0).toFloat()  // 0..1
        return 1f - spec.tremoloDepth.coerceIn(0f, 1f) * (1f - mod)
    }

    /** ADSR. Release ramps from the level the envelope actually had when release began. */
    private fun envelope(sample: Long): Float {
        if (sample < releaseStart) return attackDecaySustain(sample)
        val from = attackDecaySustain(releaseStart)
        val length = (totalSamples - releaseStart).coerceAtLeast(1L)
        val t = (sample - releaseStart).toFloat() / length
        return (from * (1f - t)).coerceAtLeast(0f)
    }

    private fun attackDecaySustain(sample: Long): Float = when {
        sample < attackSamples -> sample.toFloat() / attackSamples
        sample < attackSamples + decaySamples -> {
            val t = (sample - attackSamples).toFloat() / decaySamples
            1f - t * (1f - spec.sustain)
        }
        else -> spec.sustain
    }

    private fun whiteNoise(sample: Long): Double {
        var x = (sample * 2654435761L) and 0x7fffffffL
        x = x xor (x shr 13)
        x = (x * 1274126177L) and 0x7fffffffL
        return x.toDouble() / 0x3fffffffL - 1.0
    }

    private companion object {
        const val TWO_PI = 2.0 * PI
        /** Target RMS for NOISE output: peaks of the filtered (≈Gaussian) noise stay near ±1. */
        const val NOISE_RMS = 1.0 / 3.0
    }
}
