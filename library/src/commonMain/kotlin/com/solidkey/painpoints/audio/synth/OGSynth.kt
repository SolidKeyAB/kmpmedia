package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/**
 * Pure-Kotlin DSP engine that generates mono PCM samples from an [OGSynthSpec].
 *
 * Two uses:
 *  1. **Platform audio output** — [OGSynthPlayer] streams this engine to the platform
 *     (Android `AudioTrack`, iOS `AVAudioEngine`); [renderWav] encodes a one-shot via [OGWav].
 *  2. **Audio-reactive pipeline** — [OGSynth] implements [OGAudioSource], so you can pass it
 *     directly to `rememberOGAudioReactive` to close the generate→analyse→visualise loop without
 *     any microphone or hardware.
 *
 * The engine is stateful: successive [read] calls advance the playhead. Call [reset] to replay from
 * the start, or [noteOff] to begin the release phase now (the way to end an infinite spec cleanly).
 * For one-shot rendering prefer [render], which is stateless (creates its own engine).
 *
 * Signal chain per sample: oscillator (optional FM, optional detuned unison) → drive → filter → envelope × tremolo × amplitude
 * → soft limiter. SQUARE and SAW are band-limited with PolyBLEP. NOISE without a [OGSynthSpec.filter]
 * is white noise through a one-pole low-pass whose cutoff is the current frequency (60 Hz = rumble,
 * 5 kHz = hiss); with a filter it is white noise through that filter, level-normalised to the same RMS.
 *
 * @param seedSalt added to [OGSynthSpec.noiseSeed]; [OGSynthScene] passes the layer index so NOISE
 *   layers are independent textures instead of one shared sequence.
 */
class OGSynth(val spec: OGSynthSpec, private val seedSalt: Int = 0) : OGAudioSource, OGReleasable {

    private val sampleRate = spec.sampleRate
    private val amplitude = spec.amplitude.coerceIn(0f, 1f)
    private val noiseSeed = (spec.noiseSeed + seedSalt).toLong()

    private val delaySamples = msToSamples(spec.delayMs.coerceAtLeast(0f))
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

    /** Samples over which sweeps run (then hold the target); 0 = no sweep. */
    private val sweepSamples: Long = when {
        spec.sweepMs > 0f -> msToSamples(spec.sweepMs).coerceAtLeast(1L)
        specTotalSamples == Long.MAX_VALUE || specTotalSamples <= 1L -> 0L
        else -> specTotalSamples - 1
    }

    private val drive = spec.drive.coerceIn(0f, 1f).toDouble()
    private val driveGain = 1.0 + DRIVE_MAX * drive
    private val driveNorm = 1.0 / tanh(driveGain)
    private val fmOn = spec.fmRatio > 0f && spec.waveform == OGWaveform.SINE
    private val filterOn = spec.filter != OGSynthFilter.NONE
    private val filterModulated = spec.cutoffEnd > 0f || (spec.filterLfoRate > 0f && spec.filterLfoDepth > 0f)
    /** Damping k = 1/Q: resonance 0 → Butterworth (Q 0.707), 1 → Q 20. */
    private val damping: Double = spec.resonance.coerceIn(0f, 1f).toDouble().let { r -> sqrt(2.0) * (1.0 - r) + 0.05 * r }

    private var delayLeft = delaySamples
    private var samplePos = 0L
    private var totalSamples = specTotalSamples
    private var releaseStart = specReleaseStart
    private var phase = 0.0
    private var modPhase = 0.0

    /** Unison voice count (1 = the single-oscillator path, unchanged). NOISE has no pitch, so no unison. */
    private val voices: Int = if (spec.waveform == OGWaveform.NOISE) 1 else spec.unison.coerceIn(1, MAX_UNISON)
    /** Per-voice frequency ratio `2^(cents/1200)`, spread evenly across ±[OGSynthSpec.detuneCents]. */
    private val voiceRatio = DoubleArray(voices) { k ->
        if (voices == 1) 1.0 else 2.0.pow(spec.detuneCents * (2.0 * k / (voices - 1) - 1.0) / 1200.0)
    }
    /**
     * Per-voice start phase from a hash of the seed and voice index. Not linear in the index: evenly
     * detuned voices with evenly spaced phases would all realign periodically into a loud pulse.
     */
    private val voiceStart = DoubleArray(voices) { k -> if (voices == 1) 0.0 else TWO_PI * hash01(noiseSeed, k) }
    private val voicePhase = voiceStart.copyOf()
    private val voiceModPhase = DoubleArray(voices)
    /** Equal-power sum: uncorrelated voices add in power, so `1/√N` keeps the loudness of one voice. */
    private val unisonGain = 1.0 / sqrt(voices.toDouble())
    private var noiseState = 0.0
    private var noiseCutoff = -1.0
    private var noiseAlpha = 0.0
    private var noiseGain = 0.0
    // TPT state-variable filter state + coefficients (Zavalishin, "The Art of VA Filter Design").
    private var ic1 = 0.0
    private var ic2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var a3 = 0.0
    private var filterNoiseGain = 1.0

    /** `true` once every sample has been generated (for infinite specs only after [noteOff]). */
    val isDone: Boolean get() = delayLeft == 0L && samplePos >= totalSamples

    /** Reset the playhead (and any [noteOff]) to the beginning. */
    fun reset() {
        delayLeft = delaySamples
        samplePos = 0L; phase = 0.0; modPhase = 0.0; noiseState = 0.0; ic1 = 0.0; ic2 = 0.0
        voiceStart.copyInto(voicePhase); voiceModPhase.fill(0.0)
        totalSamples = specTotalSamples; releaseStart = specReleaseStart
    }

    /**
     * Start the release phase now: the level ramps from wherever the envelope currently is down to
     * silence over [OGSynthSpec.releaseMs], then the engine is [isDone]. A layer still waiting out its
     * [OGSynthSpec.delayMs] ends silently. No-op if already releasing.
     */
    override fun noteOff() {
        if (delayLeft > 0L) { delayLeft = 0L; totalSamples = samplePos; return }
        if (samplePos >= releaseStart) return
        releaseStart = samplePos
        totalSamples = samplePos + releaseSamples
    }

    /**
     * Render the entire sound (including its [OGSynthSpec.delayMs]) to a new `FloatArray` on the
     * calling thread. Stateless — does not advance this instance's playhead. For infinite specs
     * ([OGSynthSpec.durationMs] == 0) this returns an empty array.
     */
    fun render(): FloatArray {
        if (specTotalSamples == Long.MAX_VALUE) return FloatArray(0)
        return FloatArray((delaySamples + specTotalSamples).toInt()).also { OGSynth(spec, seedSalt).read(it) }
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
            if (delayLeft > 0L) {
                out[i] = 0f; delayLeft--; written++; continue
            }
            if (samplePos >= totalSamples) break
            val sample = samplePos
            val progress = sweepProgress(sample)
            var x = oscillator(sample, progress)
            if (drive > 0.0) x = tanh(driveGain * x) * driveNorm
            if (filterOn) x = filter(x, sample, progress)
            out[i] = ogSoftClip((x * envelope(sample) * tremolo(sample) * amplitude).toFloat())
            samplePos++
            written++
        }
        return written
    }

    // ── DSP ───────────────────────────────────────────────────────────────────

    private fun msToSamples(ms: Float): Long = (ms * sampleRate / 1000f).toLong()

    /** 0..1 position along the sweep, or -1 when there is no sweep time. */
    private fun sweepProgress(sample: Long): Double =
        if (sweepSamples <= 0L) -1.0 else (sample.toDouble() / sweepSamples).coerceIn(0.0, 1.0)

    /** Value moving from [from] to [to] (≤ 0 = no target) at sweep [progress], shaped by [OGSynthSpec.sweepCurve]. */
    private fun sweep(from: Double, to: Double, progress: Double): Double = when {
        to <= 0.0 || progress < 0.0 -> from
        spec.sweepCurve == OGSynthCurve.EXP && from > 0.0 -> from * (to / from).pow(progress)
        else -> from + (to - from) * progress
    }

    private fun oscillator(sample: Long, progress: Double): Double {
        val freq = sweep(spec.frequency.toDouble(), spec.frequencyEnd.toDouble(), progress)
        if (spec.waveform == OGWaveform.NOISE) {
            return if (filterOn) whiteNoise(sample) * filterNoiseGain else filteredNoise(sample, freq)
        }
        if (voices == 1) {
            // Phase accumulator (wrapped) — continuous through pitch sweeps, no clicks, no precision drift.
            phase = (phase + TWO_PI * freq / sampleRate) % TWO_PI
            if (fmOn) modPhase = (modPhase + TWO_PI * freq * spec.fmRatio / sampleRate) % TWO_PI
            return wave(phase, modPhase, freq, progress)
        }
        var sum = 0.0
        for (k in 0 until voices) {
            val f = freq * voiceRatio[k]
            voicePhase[k] = (voicePhase[k] + TWO_PI * f / sampleRate) % TWO_PI
            if (fmOn) voiceModPhase[k] = (voiceModPhase[k] + TWO_PI * f * spec.fmRatio / sampleRate) % TWO_PI
            sum += wave(voicePhase[k], voiceModPhase[k], f, progress)
        }
        return sum * unisonGain
    }

    /** One band-limited oscillator sample at [phase] (radians) and [freq] Hz; [modPhase] drives FM. */
    private fun wave(phase: Double, modPhase: Double, freq: Double, progress: Double): Double {
        val t = phase / TWO_PI                       // 0..1 position in the cycle
        val dt = (freq / sampleRate).coerceIn(0.0, 0.5)
        return when (spec.waveform) {
            OGWaveform.SINE   -> if (fmOn) fm(phase, modPhase, progress) else sin(phase)
            OGWaveform.SQUARE -> (if (t < 0.5) 1.0 else -1.0) + polyBlep(t, dt) - polyBlep((t + 0.5) % 1.0, dt)
            OGWaveform.SAW    -> 2.0 * t - 1.0 - polyBlep(t, dt)
            OGWaveform.NOISE  -> 0.0 // handled in [oscillator]
        }
    }

    /** 2-operator phase modulation: a sine modulator at `freq × fmRatio` ([modPhase]) bends the carrier's phase. */
    private fun fm(phase: Double, modPhase: Double, progress: Double): Double {
        val index = if (spec.fmIndexEnd >= 0f && progress >= 0.0) {
            spec.fmIndex + (spec.fmIndexEnd - spec.fmIndex) * progress
        } else spec.fmIndex.toDouble()
        return sin(phase + index * sin(modPhase))
    }

    /** Deterministic hash of ([seed], [k]) to `[0, 1)` (no RNG object, same on every platform). */
    private fun hash01(seed: Long, k: Int): Double {
        var x = ((seed * NOISE_SEED_STRIDE + k * 0x9E3779B1L + 0x632BE5ABL) * 2654435761L) and 0x7fffffffL
        x = x xor (x shr 15)
        x = (x * 1274126177L) and 0x7fffffffL
        x = x xor (x shr 13)
        return x.toDouble() / 0x80000000L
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
     * Coefficients are recomputed only when the cutoff changes.
     */
    private fun filteredNoise(sample: Long, cutoff: Double): Double {
        if (cutoff != noiseCutoff) {
            noiseCutoff = cutoff
            val fc = cutoff.coerceIn(1.0, sampleRate / 2.0)
            noiseAlpha = 1.0 - exp(-TWO_PI * fc / sampleRate)
            // One-pole output variance = alpha / (2 − alpha) × input variance; uniform input variance = 1/3.
            noiseGain = sqrt((2.0 - noiseAlpha) / noiseAlpha) * NOISE_RMS * sqrt(3.0)
        }
        noiseState += noiseAlpha * (whiteNoise(sample) - noiseState)
        return noiseState * noiseGain
    }

    /** Resonant TPT state-variable filter; coefficients refresh every [FILTER_UPDATE] samples when modulated. */
    private fun filter(x: Double, sample: Long, progress: Double): Double {
        if (sample == 0L || (filterModulated && sample % FILTER_UPDATE == 0L)) updateFilter(sample, progress)
        val v3 = x - ic2
        val v1 = a1 * ic1 + a2 * v3
        val v2 = ic2 + a2 * ic1 + a3 * v3
        ic1 = 2.0 * v1 - ic1
        ic2 = 2.0 * v2 - ic2
        return when (spec.filter) {
            OGSynthFilter.LOWPASS -> v2
            OGSynthFilter.HIGHPASS -> x - damping * v1 - v2
            OGSynthFilter.BANDPASS -> damping * v1          // unity gain at the centre frequency
            OGSynthFilter.NONE -> x
        }
    }

    private fun updateFilter(sample: Long, progress: Double) {
        var fc = sweep(spec.cutoff.toDouble(), spec.cutoffEnd.toDouble(), progress)
        if (spec.filterLfoRate > 0f && spec.filterLfoDepth > 0f) {
            val lfo = sin(TWO_PI * spec.filterLfoRate * sample / sampleRate)
            fc *= 2.0.pow(2.0 * spec.filterLfoDepth.coerceIn(0f, 1f) * lfo)
        }
        val nyquist = sampleRate / 2.0
        fc = fc.coerceIn(MIN_CUTOFF, nyquist * 0.9)
        val g = tan(PI * fc / sampleRate)
        a1 = 1.0 / (1.0 + g * (g + damping))
        a2 = g * a1
        a3 = g * a2
        if (spec.waveform == OGWaveform.NOISE) {
            // Equivalent noise bandwidth of each 2-pole response, so filtered noise keeps RMS ≈ 1/3.
            val enbw = when (spec.filter) {
                OGSynthFilter.LOWPASS -> PI * fc / (2.0 * damping)
                OGSynthFilter.BANDPASS -> PI * fc * damping / 2.0
                OGSynthFilter.HIGHPASS -> (nyquist - fc) + fc * (PI / (2.0 * damping) - 1.0).coerceAtLeast(0.0)
                OGSynthFilter.NONE -> nyquist
            }.coerceAtLeast(1.0)
            filterNoiseGain = (sqrt(nyquist / enbw) * NOISE_RMS * sqrt(3.0)).coerceAtMost(MAX_NOISE_GAIN)
        }
    }

    /** Tremolo: cyclic amplitude modulation at [OGSynthSpec.tremoloRate] Hz. */
    private fun tremolo(sample: Long): Double {
        if (spec.tremoloRate <= 0f || spec.tremoloDepth <= 0f) return 1.0
        val t = sample.toDouble() / sampleRate
        val mod = (1.0 + sin(TWO_PI * spec.tremoloRate * t)) / 2.0  // 0..1
        return 1.0 - spec.tremoloDepth.coerceIn(0f, 1f) * (1.0 - mod)
    }

    /** ADSR. Release ramps from the level the envelope actually had when release began. */
    private fun envelope(sample: Long): Double {
        if (sample < releaseStart) return attackDecaySustain(sample)
        val from = attackDecaySustain(releaseStart)
        val length = (totalSamples - releaseStart).coerceAtLeast(1L)
        val t = (sample - releaseStart).toDouble() / length
        return (from * fall(t)).coerceAtLeast(0.0)
    }

    private fun attackDecaySustain(sample: Long): Double = when {
        sample < attackSamples -> sample.toDouble() / attackSamples
        sample < attackSamples + decaySamples -> {
            val t = (sample - attackSamples).toDouble() / decaySamples
            spec.sustain + (1.0 - spec.sustain) * fall(t)
        }
        else -> spec.sustain.toDouble()
    }

    /** Falling ramp 1 → 0 over t = 0..1: a straight line, or an exponential that still lands exactly on 0. */
    private fun fall(t: Double): Double =
        if (spec.envCurve == OGSynthCurve.EXP) (exp(-EXP_K * t) - EXP_END) / (1.0 - EXP_END) else 1.0 - t

    private fun whiteNoise(sample: Long): Double {
        var x = ((sample + noiseSeed * NOISE_SEED_STRIDE) * 2654435761L) and 0x7fffffffL
        x = x xor (x shr 13)
        x = (x * 1274126177L) and 0x7fffffffL
        return x.toDouble() / 0x3fffffffL - 1.0
    }

    private companion object {
        const val TWO_PI = 2.0 * PI
        /** Target RMS for NOISE output: peaks of the filtered (≈Gaussian) noise stay near ±1. */
        const val NOISE_RMS = 1.0 / 3.0
        const val MAX_NOISE_GAIN = 60.0
        const val DRIVE_MAX = 9.0
        const val MIN_CUTOFF = 20.0
        const val FILTER_UPDATE = 16L
        const val EXP_K = 5.0
        val EXP_END = exp(-EXP_K)
        /** Seeds jump far apart in the hash input so their sequences never overlap in practice. */
        const val NOISE_SEED_STRIDE = 1_000_003_573L
        /** Unison voice cap: CPU per sounding note scales with the voice count. */
        const val MAX_UNISON = 7
    }
}
