package com.solidkey.painpoints.audio.synth

import kotlinx.serialization.Serializable

/**
 * Data-defined specification for a single synthesized layer. Like every other KMPMedia pack it is a
 * plain `@Serializable` value you can tweak, `copy()`, ship as JSON, or have a model author via
 * [OGSynths.synthPrompt].
 *
 * The ADSR envelope controls amplitude over time:
 *  - **attack** — ramp from 0 → 1 over [attackMs].
 *  - **decay** — ramp from 1 → [sustain] over [decayMs].
 *  - **sustain** — hold at [sustain] until the release phase begins.
 *  - **release** — ramp from the current level → 0 over the final [releaseMs] of [durationMs]
 *    (shortened if the sound is too short to fit it; triggered early by [OGSynth.noteOff]).
 *
 * **Pitch sweep**: set [frequencyEnd] > 0 to sweep the oscillator frequency from
 * [frequency] → [frequencyEnd] over the full duration (or [sweepMs]), linearly or with [sweepCurve]. Useful for thunder rolls (sweep down),
 * power-ups (sweep up), sword swings, and magic effects.
 *
 * **Tremolo / LFO**: set [tremoloRate] > 0 and [tremoloDepth] > 0 to add cyclic amplitude
 * modulation at that rate (Hz). Depth 0..1 — at 1.0 the signal reaches silence on the trough.
 * Good for wind gusts, sirens, engine rumble, and horror drones.
 *
 * For multi-layer sounds (rain, explosion, magic chord …) combine specs in an [OGSynthScene].
 *
 * Set [durationMs] to `0f` for an infinite loop (useful when fed to [OGSynth] as an [OGAudioSource]).
 *
 * @property waveform oscillator shape (sine / square / saw / noise).
 * @property frequency pitch in Hz at the start (or throughout if no sweep). For [OGWaveform.NOISE]
 *   it is the low-pass cutoff: low values give rumble, high values give hiss.
 * @property frequencyEnd target frequency in Hz for the pitch sweep; ≤ 0 means no sweep.
 * @property amplitude peak amplitude before the envelope, clamped to [0, 1] by [OGSynth].
 * @property attackMs attack ramp length in milliseconds.
 * @property decayMs decay ramp length in milliseconds.
 * @property sustain sustain level 0..1.
 * @property releaseMs release ramp length in milliseconds (taken from the tail of [durationMs]).
 * @property durationMs total sound length in milliseconds; 0 = infinite.
 * @property tremoloRate LFO amplitude-modulation rate in Hz; 0 = off.
 * @property tremoloDepth how deep the tremolo cuts (0 = none, 1 = silences on the trough).
 * @property sampleRate PCM sample rate in Hz (match the downstream consumer's expectation).
 *
 * **Optional sound-design fields** — every default reproduces the original sound exactly:
 * @property delayMs silence before this layer starts (stagger layers in an [OGSynthScene]).
 * @property sweepCurve shape of the pitch / cutoff sweep; [OGSynthCurve.EXP] moves evenly in octaves.
 * @property sweepMs length of the sweep in ms, after which the target is held; ≤ 0 = the whole duration.
 * @property envCurve shape of the decay and release ramps; [OGSynthCurve.EXP] = natural pluck / tail.
 * @property filter resonant 2-pole filter applied to the oscillator ([OGSynthFilter.NONE] = off). For
 *   NOISE it replaces the built-in colour filter, so [cutoff] (not [frequency]) sets the colour.
 * @property cutoff filter cutoff / centre frequency in Hz.
 * @property cutoffEnd cutoff sweep target in Hz (follows [sweepCurve] / [sweepMs]); ≤ 0 = no sweep.
 * @property resonance 0..1 — 0 = gentle, 1 = sharp whistling peak at the cutoff.
 * @property filterLfoRate rate in Hz of a cutoff wobble (howling wind, wah); 0 = off.
 * @property filterLfoDepth 0..1 — how far the wobble moves the cutoff (1 = ±2 octaves).
 * @property fmRatio FM modulator frequency as a multiple of the pitch (SINE only); 0 = off. Integer
 *   ratios (1, 2, 3) sound harmonic; non-integer ones (1.4, 3.5) sound like bells and metal.
 * @property fmIndex FM brightness (0 = pure sine, 1–5 = rich, > 8 = harsh).
 * @property fmIndexEnd FM brightness at the end of the sound (a falling index = a ringing bell); < 0 = constant.
 * @property drive 0..1 soft saturation — adds overtones, so even a sub-bass is heard on phone speakers.
 * @property noiseSeed picks a different NOISE sequence; layers of one scene are already decorrelated.
 * @property unison number of detuned copies of the oscillator, summed (1 = off, clamped `1..7`). Thickens a
 *   tone into a warm pad / supersaw without duplicating layers or tracks. Ignored for NOISE.
 * @property detuneCents total half-width of the unison spread in cents: the copies sit evenly from
 *   `−detuneCents` to `+detuneCents` (5–15 = warm chorus, 20–40 = wide supersaw). Each copy starts at
 *   its own deterministic phase; the sum is scaled by `1/√unison` so loudness matches a single voice.
 */
@Serializable
data class OGSynthSpec(
    val name: String? = null,
    val waveform: OGWaveform = OGWaveform.SINE,
    val frequency: Float = 440f,
    val frequencyEnd: Float = -1f,
    val amplitude: Float = 0.8f,
    val attackMs: Float = 10f,
    val decayMs: Float = 50f,
    val sustain: Float = 0.7f,
    val releaseMs: Float = 150f,
    val durationMs: Float = 300f,
    val tremoloRate: Float = 0f,
    val tremoloDepth: Float = 0f,
    val sampleRate: Int = 44100,
    val delayMs: Float = 0f,
    val sweepCurve: OGSynthCurve = OGSynthCurve.LINEAR,
    val sweepMs: Float = -1f,
    val envCurve: OGSynthCurve = OGSynthCurve.LINEAR,
    val filter: OGSynthFilter = OGSynthFilter.NONE,
    val cutoff: Float = 1000f,
    val cutoffEnd: Float = -1f,
    val resonance: Float = 0f,
    val filterLfoRate: Float = 0f,
    val filterLfoDepth: Float = 0f,
    val fmRatio: Float = 0f,
    val fmIndex: Float = 0f,
    val fmIndexEnd: Float = -1f,
    val drive: Float = 0f,
    val noiseSeed: Int = 0,
    val unison: Int = 1,
    val detuneCents: Float = 0f,
)

/** This spec re-targeted to [rate] Hz (it is procedural, so nothing is resampled). */
internal fun OGSynthSpec.atSampleRate(rate: Int): OGSynthSpec = if (sampleRate == rate) this else copy(sampleRate = rate)

/**
 * This spec transposed by [ratio]: pitch, pitch-sweep target and filter cutoffs all scale together,
 * so the timbre moves with the note (FM ratios are already relative). `1` returns it unchanged.
 */
internal fun OGSynthSpec.pitched(ratio: Float): OGSynthSpec = if (ratio == 1f) this else copy(
    frequency = frequency * ratio,
    frequencyEnd = if (frequencyEnd > 0f) frequencyEnd * ratio else frequencyEnd,
    cutoff = cutoff * ratio,
    cutoffEnd = if (cutoffEnd > 0f) cutoffEnd * ratio else cutoffEnd,
)
