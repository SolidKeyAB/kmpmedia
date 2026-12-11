package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.ai.OGAiVector

/**
 * Codec and preset library for [OGSynthSpec] — decode a JSON `.synth` pack (designer- or
 * model-authored) into a spec, encode one back, pick a ready-made [preset], or build a
 * [synthPrompt] that constrains a model to emit a valid pack.
 *
 * Mirrors [com.solidkey.painpoints.look.OGLooks] / [com.solidkey.painpoints.audio.reactive.OGAudioReactives]:
 * tolerant of code fences and stray prose, reuses the same lenient [OGAiVector.json] config.
 * No network, no AI SDK.
 */
object OGSynths {

    val json get() = OGAiVector.json

    /** Decode a JSON synth pack into its [OGSynthSpec]. Throws on malformed input. */
    fun decodeSpec(text: String): OGSynthSpec =
        json.decodeFromString(OGSynthSpec.serializer(), OGAiVector.extractJson(text))

    /** [decodeSpec] but returns `null` instead of throwing on malformed input. */
    fun decodeSpecOrNull(text: String): OGSynthSpec? = runCatching { decodeSpec(text) }.getOrNull()

    /** Serialize a synth spec to compact JSON (defaults omitted by the lenient config). */
    fun encode(spec: OGSynthSpec): String = json.encodeToString(OGSynthSpec.serializer(), spec)

    /**
     * Ready-made specs keyed by name. Each is a plain [OGSynthSpec] you can tweak or `copy()`.
     *
     * - **thud** — low-frequency noise burst; pairs with impacts (OGDebris, OGShockwave).
     * - **blip** — short sine beep; UI confirmations, pickups.
     * - **whoosh** — sweeping noise; movement, speed lines, OGSpeedLines.
     * - **ding** — bright sine with long decay; success, rewards, coins.
     * - **impact** — broadband square burst; collisions, explosions.
     * - **hum** — sustained sine loop; ambience, engine rumble (set [OGSynthSpec.durationMs] = 0).
     */
    val presets: Map<String, OGSynthSpec> = linkedMapOf(
        "thud" to OGSynthSpec(
            name = "thud", waveform = OGWaveform.NOISE,
            frequency = 60f, amplitude = 0.9f,
            attackMs = 2f, decayMs = 80f, sustain = 0.0f, releaseMs = 60f, durationMs = 180f,
        ),
        "blip" to OGSynthSpec(
            name = "blip", waveform = OGWaveform.SINE,
            frequency = 880f, amplitude = 0.6f,
            attackMs = 5f, decayMs = 30f, sustain = 0.0f, releaseMs = 40f, durationMs = 100f,
        ),
        "whoosh" to OGSynthSpec(
            name = "whoosh", waveform = OGWaveform.NOISE,
            frequency = 1800f, amplitude = 0.5f,
            attackMs = 60f, decayMs = 80f, sustain = 0.3f, releaseMs = 200f, durationMs = 450f,
        ),
        "ding" to OGSynthSpec(
            name = "ding", waveform = OGWaveform.SINE,
            frequency = 1320f, amplitude = 0.7f,
            attackMs = 3f, decayMs = 40f, sustain = 0.4f, releaseMs = 350f, durationMs = 550f,
        ),
        "impact" to OGSynthSpec(
            name = "impact", waveform = OGWaveform.SQUARE,
            frequency = 120f, amplitude = 0.85f,
            attackMs = 1f, decayMs = 60f, sustain = 0.0f, releaseMs = 80f, durationMs = 160f,
        ),
        "hum" to OGSynthSpec(
            name = "hum", waveform = OGWaveform.SINE,
            frequency = 220f, amplitude = 0.4f,
            attackMs = 200f, decayMs = 0f, sustain = 1.0f, releaseMs = 300f, durationMs = 0f,
        ),
    )

    /** Look up a [presets] entry by name, or `null` if there is none. */
    fun preset(name: String): OGSynthSpec? = presets[name.lowercase()]

    /**
     * Build a ready-to-send instruction constraining a model to output exactly the synth-pack JSON
     * [decodeSpec] expects. Wire the returned string into your model; pass the reply to [decodeSpec].
     *
     * @param instruction the natural-language ask, e.g. "a punchy impact sound for a collision".
     */
    fun synthPrompt(instruction: String): String = """
        You output ONLY a JSON object describing a synthesized sound for the KMPMedia library.
        Every field is optional; omit a field to keep its default.

        Schema (defaults in parentheses):
        {
          "name":       "<short label>",
          "waveform":   <"SINE"|"SQUARE"|"SAW"|"NOISE" ("SINE")>,
          "frequency":  <Hz (440)>,
          "amplitude":  <0..1 (0.8)>,
          "attackMs":   <ms (10): ramp-up time>,
          "decayMs":    <ms (50): peak→sustain time>,
          "sustain":    <0..1 (0.7): hold level after decay>,
          "releaseMs":  <ms (150): tail fade at the end>,
          "durationMs": <ms (300); 0 = infinite loop>,
          "sampleRate": <Hz (44100)>
        }

        Guidelines:
        - Impacts / hits: NOISE or SQUARE, low frequency (60–150 Hz), short attack (1–5 ms), zero sustain
        - Blips / UI: SINE, mid-high frequency (600–1200 Hz), very short (80–150 ms total)
        - Whooshes: NOISE, mid frequency (1000–3000 Hz), slow attack + release, moderate sustain
        - Ambience / hum: SINE or SAW, durationMs = 0 (loop), slow attack

        Output the JSON only, with no prose and no markdown fences.

        Task: $instruction
    """.trimIndent()
}
