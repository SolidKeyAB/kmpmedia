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
 * **Pitch sweep**: set [frequencyEnd] > 0 to sweep the oscillator frequency linearly from
 * [frequency] → [frequencyEnd] over the full duration. Useful for thunder rolls (sweep down),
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
)
