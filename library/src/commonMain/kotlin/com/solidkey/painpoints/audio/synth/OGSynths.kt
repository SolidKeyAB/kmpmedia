package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.ai.OGAiVector

/**
 * Codec and preset library for [OGSynthSpec] and [OGSynthScene] — decode JSON packs, pick
 * ready-made [presets] / [scenes], or build prompts that constrain a model to emit valid packs.
 *
 * Mirrors [com.solidkey.painpoints.look.OGLooks] / [com.solidkey.painpoints.audio.reactive.OGAudioReactives]:
 * tolerant of code fences and stray prose, reuses the same lenient [OGAiVector.json] config.
 * No network, no AI SDK.
 */
object OGSynths {

    val json get() = OGAiVector.json

    // ── OGSynthSpec codec ─────────────────────────────────────────────────────

    /** Decode a JSON synth spec pack. Throws on malformed input. */
    fun decodeSpec(text: String): OGSynthSpec =
        json.decodeFromString(OGSynthSpec.serializer(), OGAiVector.extractJson(text))

    /** [decodeSpec] but returns `null` instead of throwing. */
    fun decodeSpecOrNull(text: String): OGSynthSpec? = runCatching { decodeSpec(text) }.getOrNull()

    /** Serialize a synth spec to compact JSON. */
    fun encode(spec: OGSynthSpec): String = json.encodeToString(OGSynthSpec.serializer(), spec)

    // ── OGSynthScene codec ────────────────────────────────────────────────────

    /** Decode a JSON scene pack. Throws on malformed input. */
    fun decodeScene(text: String): OGSynthScene =
        json.decodeFromString(OGSynthScene.serializer(), OGAiVector.extractJson(text))

    /** [decodeScene] but returns `null` instead of throwing. */
    fun decodeSceneOrNull(text: String): OGSynthScene? = runCatching { decodeScene(text) }.getOrNull()

    /** Serialize a scene to compact JSON. */
    fun encode(scene: OGSynthScene): String = json.encodeToString(OGSynthScene.serializer(), scene)

    // ── Single-layer presets ──────────────────────────────────────────────────

    /**
     * Ready-made single-layer specs keyed by name.
     *
     * Basic FX:
     * - **thud** — low noise burst; impacts, OGDebris hits.
     * - **blip** — short sine beep; UI, pickups.
     * - **whoosh** — noise sweep; movement, speed lines.
     * - **ding** — bright sine decay; rewards, coins.
     * - **impact** — square burst; collisions.
     * - **hum** — sustained sine loop; ambience (infinite).
     *
     * Anime / cartoon primitives (use as layers or alone):
     * - **thunder_crack** — noise burst with downward pitch sweep; crack of lightning.
     * - **powerup** — SINE sweep low→high; charging / power-up effect.
     * - **sword_swing** — SAW sweep; blade slash.
     * - **wind_gust** — noise loop with tremolo; gusting wind layer.
     * - **rain_drip** — very short noise blip; individual rain drop (use many in a scene).
     * - **horror_drone** — slow SAW with deep tremolo; tension / horror ambience (infinite).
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
        // ── Anime / cartoon primitives ────────────────────────────────────────
        "thunder_crack" to OGSynthSpec(
            name = "thunder_crack", waveform = OGWaveform.NOISE,
            frequency = 800f, frequencyEnd = 60f,       // dramatic high→low sweep
            amplitude = 0.95f,
            attackMs = 1f, decayMs = 120f, sustain = 0.0f, releaseMs = 200f, durationMs = 450f,
        ),
        "powerup" to OGSynthSpec(
            name = "powerup", waveform = OGWaveform.SINE,
            frequency = 220f, frequencyEnd = 1760f,     // two-octave climb
            amplitude = 0.75f,
            attackMs = 20f, decayMs = 0f, sustain = 1.0f, releaseMs = 100f, durationMs = 800f,
        ),
        "sword_swing" to OGSynthSpec(
            name = "sword_swing", waveform = OGWaveform.SAW,
            frequency = 600f, frequencyEnd = 120f,      // pitch drops as blade passes
            amplitude = 0.65f,
            attackMs = 5f, decayMs = 60f, sustain = 0.0f, releaseMs = 80f, durationMs = 220f,
        ),
        "wind_gust" to OGSynthSpec(
            name = "wind_gust", waveform = OGWaveform.NOISE,
            frequency = 800f, amplitude = 0.45f,
            attackMs = 300f, decayMs = 0f, sustain = 1.0f, releaseMs = 600f, durationMs = 0f,
            tremoloRate = 1.2f, tremoloDepth = 0.6f,   // gusting modulation
        ),
        "rain_drip" to OGSynthSpec(
            name = "rain_drip", waveform = OGWaveform.NOISE,
            frequency = 4000f, amplitude = 0.35f,
            attackMs = 1f, decayMs = 15f, sustain = 0.0f, releaseMs = 10f, durationMs = 35f,
        ),
        "horror_drone" to OGSynthSpec(
            name = "horror_drone", waveform = OGWaveform.SAW,
            frequency = 55f, amplitude = 0.5f,
            attackMs = 800f, decayMs = 0f, sustain = 1.0f, releaseMs = 1200f, durationMs = 0f,
            tremoloRate = 0.3f, tremoloDepth = 0.4f,
        ),
    )

    /** Look up a [presets] entry by name, or `null` if there is none. */
    fun preset(name: String): OGSynthSpec? = presets[name.lowercase()]

    // ── Multi-layer scene presets ─────────────────────────────────────────────

    /**
     * Ready-made multi-layer [OGSynthScene] objects for complex anime / cartoon events.
     *
     * - **rain** — continuous noise texture + brighter high-freq layer; loop for steady rain.
     * - **thunder** — distant rumble (low noise loop) + crack (pitch-sweep burst) layered.
     * - **fire** — mid noise body + low roar; loop for a crackling fire ambience.
     * - **hurricane** — heavy gusting noise + low rolling rumble; loop.
     * - **explosion** — sub-bass thud + broadband crack + mid debris noise.
     * - **magic** — three harmonically-related sines; mystical spell chord.
     * - **powerup_full** — rising sine sweep + bright high tone; complete power-up event.
     * - **glass_shatter** — high noise burst + mid-high frequency crack combo.
     */
    val scenes: Map<String, OGSynthScene> = linkedMapOf(
        "rain" to OGSynthScene(
            name = "rain",
            layers = listOf(
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 3000f, amplitude = 0.3f,
                    attackMs = 500f, decayMs = 0f, sustain = 1f, releaseMs = 800f, durationMs = 0f,
                    tremoloRate = 0.5f, tremoloDepth = 0.2f),
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 7000f, amplitude = 0.15f,
                    attackMs = 300f, decayMs = 0f, sustain = 1f, releaseMs = 500f, durationMs = 0f),
            ),
        ),
        "thunder" to OGSynthScene(
            name = "thunder",
            layers = listOf(
                // low rolling rumble
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 80f, amplitude = 0.6f,
                    attackMs = 50f, decayMs = 400f, sustain = 0.3f, releaseMs = 800f, durationMs = 1800f,
                    tremoloRate = 2f, tremoloDepth = 0.3f),
                // crack — pitch sweep down
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 800f, frequencyEnd = 60f,
                    amplitude = 0.9f, attackMs = 1f, decayMs = 120f, sustain = 0f, releaseMs = 200f, durationMs = 450f),
            ),
        ),
        "fire" to OGSynthScene(
            name = "fire",
            layers = listOf(
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 400f, amplitude = 0.4f,
                    attackMs = 400f, decayMs = 0f, sustain = 1f, releaseMs = 600f, durationMs = 0f,
                    tremoloRate = 3f, tremoloDepth = 0.4f),
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 100f, amplitude = 0.25f,
                    attackMs = 600f, decayMs = 0f, sustain = 1f, releaseMs = 1000f, durationMs = 0f,
                    tremoloRate = 1.5f, tremoloDepth = 0.5f),
            ),
        ),
        "hurricane" to OGSynthScene(
            name = "hurricane",
            layers = listOf(
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 600f, amplitude = 0.5f,
                    attackMs = 800f, decayMs = 0f, sustain = 1f, releaseMs = 1200f, durationMs = 0f,
                    tremoloRate = 0.8f, tremoloDepth = 0.5f),
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 120f, amplitude = 0.35f,
                    attackMs = 1000f, decayMs = 0f, sustain = 1f, releaseMs = 1500f, durationMs = 0f,
                    tremoloRate = 0.4f, tremoloDepth = 0.4f),
            ),
        ),
        "explosion" to OGSynthScene(
            name = "explosion",
            layers = listOf(
                // sub-bass thud
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 50f, amplitude = 0.8f,
                    attackMs = 1f, decayMs = 200f, sustain = 0f, releaseMs = 300f, durationMs = 600f),
                // broadband crack
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 2000f, frequencyEnd = 200f,
                    amplitude = 0.7f, attackMs = 1f, decayMs = 80f, sustain = 0f, releaseMs = 150f, durationMs = 350f),
                // mid debris hiss
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 500f, amplitude = 0.4f,
                    attackMs = 30f, decayMs = 100f, sustain = 0.2f, releaseMs = 400f, durationMs = 700f),
            ),
        ),
        "magic" to OGSynthScene(
            name = "magic",
            layers = listOf(
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 440f, amplitude = 0.4f,
                    attackMs = 30f, decayMs = 60f, sustain = 0.6f, releaseMs = 400f, durationMs = 800f),
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 660f, amplitude = 0.3f,
                    attackMs = 50f, decayMs = 60f, sustain = 0.5f, releaseMs = 500f, durationMs = 900f),
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 880f, amplitude = 0.2f,
                    attackMs = 80f, decayMs = 60f, sustain = 0.4f, releaseMs = 600f, durationMs = 1000f,
                    tremoloRate = 5f, tremoloDepth = 0.15f),  // slight shimmer on the top voice
            ),
        ),
        "powerup_full" to OGSynthScene(
            name = "powerup_full",
            layers = listOf(
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 220f, frequencyEnd = 1760f,
                    amplitude = 0.6f, attackMs = 20f, decayMs = 0f, sustain = 1f, releaseMs = 100f, durationMs = 800f),
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 1760f, amplitude = 0.3f,
                    attackMs = 650f, decayMs = 30f, sustain = 0.8f, releaseMs = 300f, durationMs = 1100f),
            ),
        ),
        "glass_shatter" to OGSynthScene(
            name = "glass_shatter",
            layers = listOf(
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 6000f, frequencyEnd = 1000f,
                    amplitude = 0.7f, attackMs = 1f, decayMs = 40f, sustain = 0f, releaseMs = 100f, durationMs = 200f),
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 3000f, amplitude = 0.5f,
                    attackMs = 5f, decayMs = 60f, sustain = 0.1f, releaseMs = 180f, durationMs = 300f),
            ),
        ),
    )

    /** Look up a [scenes] entry by name, or `null` if there is none. */
    fun scene(name: String): OGSynthScene? = scenes[name.lowercase()]

    // ── Prompts ───────────────────────────────────────────────────────────────

    /**
     * Build a prompt constraining a model to output a valid [OGSynthSpec] JSON pack.
     * Pass the reply to [decodeSpec].
     */
    fun synthPrompt(instruction: String): String = """
        You output ONLY a JSON object describing a synthesized sound layer for the KMPMedia library.
        Every field is optional; omit a field to keep its default.

        Schema (defaults in parentheses):
        {
          "name":          "<short label>",
          "waveform":      <"SINE"|"SQUARE"|"SAW"|"NOISE" ("SINE")>,
          "frequency":     <Hz (440): start pitch>,
          "frequencyEnd":  <Hz (-1): sweep target; -1 = no sweep>,
          "amplitude":     <0..1 (0.8)>,
          "attackMs":      <ms (10): ramp-up time>,
          "decayMs":       <ms (50): peak→sustain time>,
          "sustain":       <0..1 (0.7): hold level after decay>,
          "releaseMs":     <ms (150): tail fade>,
          "durationMs":    <ms (300); 0 = infinite loop>,
          "tremoloRate":   <Hz (0): LFO amplitude modulation rate; 0 = off>,
          "tremoloDepth":  <0..1 (0): LFO depth; 1 = silences on trough>
        }

        Guidelines:
        - Pitch sweep (frequencyEnd): thunder (high→low), powerup (low→high), sword (mid→low)
        - Tremolo: wind (rate=0.5-2, depth=0.4-0.7), engine (rate=8-20, depth=0.1-0.2)
        - Impacts: NOISE/SQUARE, low freq, attack≤5ms, sustain=0
        - Blips/UI: SINE, mid-high freq, total ≤150ms
        - Ambience: durationMs=0 (loop), slow attack

        Output JSON only, no prose, no fences.

        Task: $instruction
    """.trimIndent()

    /**
     * Build a prompt constraining a model to output a valid [OGSynthScene] JSON pack.
     * Pass the reply to [decodeScene].
     */
    fun scenePrompt(instruction: String): String = """
        You output ONLY a JSON object describing a multi-layer synthesized sound scene for the
        KMPMedia library. Each layer is an OGSynthSpec. Use 1-4 layers; more is rarely needed.

        Schema:
        {
          "name": "<event name>",
          "layers": [
            {
              "waveform": "SINE"|"SQUARE"|"SAW"|"NOISE",
              "frequency": <Hz>, "frequencyEnd": <Hz or -1>,
              "amplitude": <0..1>, "attackMs": <ms>, "decayMs": <ms>,
              "sustain": <0..1>, "releaseMs": <ms>, "durationMs": <ms; 0=loop>,
              "tremoloRate": <Hz>, "tremoloDepth": <0..1>
            }
          ]
        }

        Layer mixing strategy:
        - Keep per-layer amplitudes low (0.3-0.5) to avoid clipping when summed
        - Use different waveforms per layer for timbral richness
        - Sub-bass (50-120Hz NOISE) + mid crack (500-2000Hz) is a classic explosion combo
        - Harmonic sines (440+660+880Hz) make magic/mystical chords
        - Multiple NOISE layers at different frequencies (100Hz+1000Hz+5000Hz) = full rain spectrum

        Output JSON only, no prose, no fences.

        Task: $instruction
    """.trimIndent()
}
