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

/** Resonant 2-pole filter mode for [OGSynthSpec.filter]. [NONE] = no filter (the original sound). */
@Serializable
enum class OGSynthFilter {
    NONE,
    /** Keeps the lows: warm saws, muffled rumble, sub drops. */
    LOWPASS,
    /** Keeps the highs: hi-hats, spray, thin radio voices. */
    HIGHPASS,
    /** Keeps a band around the cutoff: whistling wind, wah, vowel-like tones. */
    BANDPASS,
}

/** Shape of a sweep or envelope ramp. */
@Serializable
enum class OGSynthCurve {
    /** Straight line (the original behaviour). */
    LINEAR,
    /** Exponential: pitch moves evenly in musical intervals; fades drop fast then tail off naturally. */
    EXP,
}
