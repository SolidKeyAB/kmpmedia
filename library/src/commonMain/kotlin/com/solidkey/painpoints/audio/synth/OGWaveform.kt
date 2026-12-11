package com.solidkey.painpoints.audio.synth

import kotlinx.serialization.Serializable

/** The oscillator shape used by [OGSynthSpec]. */
@Serializable
enum class OGWaveform {
    /** Smooth sinusoidal tone. */
    SINE,
    /** Hard-clipped square wave — buzzy, retro. */
    SQUARE,
    /** Rising sawtooth — bright, buzzy. */
    SAW,
    /** Low-pass-filtered noise (cutoff = the spec's frequency) — impacts, rumble, hiss, percussion. */
    NOISE,
}
