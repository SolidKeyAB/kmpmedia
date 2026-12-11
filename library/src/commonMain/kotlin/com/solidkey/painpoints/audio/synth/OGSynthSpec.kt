package com.solidkey.painpoints.audio.synth

import kotlinx.serialization.Serializable

/**
 * Data-defined specification for a synthesized sound. Like every other KMPMedia pack it is a plain
 * `@Serializable` value you can tweak, `copy()`, ship as JSON, or have a model author via
 * [OGSynths.synthPrompt].
 *
 * The ADSR envelope controls amplitude over time:
 *  - **attack** — ramp from 0 → 1 over [attackMs].
 *  - **decay** — ramp from 1 → [sustain] over [decayMs].
 *  - **sustain** — hold at [sustain] until the release phase begins.
 *  - **release** — ramp from [sustain] → 0 over the final [releaseMs] of [durationMs].
 *
 * Set [durationMs] to `0f` for an infinite loop (useful when fed to [OGSynth] as an [OGAudioSource]).
 *
 * @property waveform oscillator shape (sine / square / saw / noise).
 * @property frequency fundamental frequency in Hz.
 * @property amplitude peak amplitude before the envelope, clamped to [0, 1].
 * @property attackMs attack ramp length in milliseconds.
 * @property decayMs decay ramp length in milliseconds.
 * @property sustain sustain level 0..1.
 * @property releaseMs release ramp length in milliseconds (taken from the tail of [durationMs]).
 * @property durationMs total sound length in milliseconds; 0 = infinite.
 * @property sampleRate PCM sample rate in Hz (match the downstream consumer's expectation).
 */
@Serializable
data class OGSynthSpec(
    val name: String? = null,
    val waveform: OGWaveform = OGWaveform.SINE,
    val frequency: Float = 440f,
    val amplitude: Float = 0.8f,
    val attackMs: Float = 10f,
    val decayMs: Float = 50f,
    val sustain: Float = 0.7f,
    val releaseMs: Float = 150f,
    val durationMs: Float = 300f,
    val sampleRate: Int = 44100,
)
