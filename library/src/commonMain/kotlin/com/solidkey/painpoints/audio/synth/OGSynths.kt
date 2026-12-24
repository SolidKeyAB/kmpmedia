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
                // crack — pitch sweep down (tamed: lower start cutoff 800→450 Hz + level 0.9→0.5 = far less "fsss" hiss)
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 450f, frequencyEnd = 60f,
                    amplitude = 0.5f, attackMs = 1f, decayMs = 120f, sustain = 0f, releaseMs = 200f, durationMs = 450f),
                // sub-bass body — sine sagging 70 → 38 Hz under the rumble (0.5→0.72 = more solid low end)
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 70f, frequencyEnd = 38f,
                    amplitude = 0.72f, attackMs = 8f, decayMs = 500f, sustain = 0.35f, releaseMs = 900f, durationMs = 1800f),
                // low growl harmonics at ~110 Hz so the weight still reads on phone speakers (0.12→0.2 = fuller body)
                OGSynthSpec(waveform = OGWaveform.SAW, frequency = 110f, frequencyEnd = 76f,
                    amplitude = 0.2f, attackMs = 20f, decayMs = 400f, sustain = 0.3f, releaseMs = 700f, durationMs = 1500f,
                    tremoloRate = 7f, tremoloDepth = 0.5f),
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
                    amplitude = 0.45f, attackMs = 20f, decayMs = 0f, sustain = 1f, releaseMs = 100f, durationMs = 800f),
                // bright top, de-shrilled: A6 1760→E6 1319 Hz + level 0.25→0.15 so the lingering tone is cheerful, not piercing
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 1319f, amplitude = 0.15f,
                    attackMs = 650f, decayMs = 30f, sustain = 0.8f, releaseMs = 300f, durationMs = 1100f),
                // sub-bass riser under the sweep (55 → 110 Hz) — the "weight" of a big play
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 55f, frequencyEnd = 110f, amplitude = 0.35f,
                    attackMs = 40f, decayMs = 0f, sustain = 1f, releaseMs = 300f, durationMs = 1100f),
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
        // ── WordStorm nature events (synth, replacing the old MP3 clips) ───────
        // Pure-nature V2: no buzzy SAW; swirl/shear motion comes from non-harmonic tremolo rates.
        "tornado" to OGSynthScene(
            name = "tornado",
            layers = listOf(
                // mid swirl gust, rising cutoff 280→1150 Hz
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 280f, frequencyEnd = 1150f,
                    amplitude = 0.42f, attackMs = 380f, decayMs = 420f, sustain = 0.72f, releaseMs = 600f, durationMs = 2800f,
                    tremoloRate = 3.1f, tremoloDepth = 0.55f),
                // low body rumble
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 75f, frequencyEnd = 145f,
                    amplitude = 0.42f, attackMs = 500f, decayMs = 350f, sustain = 0.78f, releaseMs = 700f, durationMs = 2800f,
                    tremoloRate = 0.9f, tremoloDepth = 0.42f),
                // high airy hiss sweeping down
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 2600f, frequencyEnd = 950f,
                    amplitude = 0.22f, attackMs = 320f, decayMs = 700f, sustain = 0.45f, releaseMs = 550f, durationMs = 2800f,
                    tremoloRate = 2.1f, tremoloDepth = 0.45f),
                // hollow SINE whistle (replaces the buzzy SAW) — very quiet, just a swirl tone
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 210f, frequencyEnd = 410f,
                    amplitude = 0.08f, attackMs = 600f, decayMs = 400f, sustain = 0.5f, releaseMs = 650f, durationMs = 2800f,
                    tremoloRate = 3.1f, tremoloDepth = 0.6f),
            ),
        ),
        "flood" to OGSynthScene(
            name = "flood",
            layers = listOf(
                // low water body
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 110f, frequencyEnd = 220f,
                    amplitude = 0.42f, attackMs = 550f, decayMs = 700f, sustain = 0.72f, releaseMs = 950f, durationMs = 5200f,
                    tremoloRate = 0.75f, tremoloDepth = 0.38f),
                // mid rush
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 700f, frequencyEnd = 1450f,
                    amplitude = 0.34f, attackMs = 400f, decayMs = 900f, sustain = 0.65f, releaseMs = 850f, durationMs = 5200f,
                    tremoloRate = 1.85f, tremoloDepth = 0.44f),
                // high spray sweeping down
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 4500f, frequencyEnd = 2200f,
                    amplitude = 0.26f, attackMs = 500f, decayMs = 1300f, sustain = 0.42f, releaseMs = 750f, durationMs = 4900f,
                    tremoloRate = 4.3f, tremoloDepth = 0.42f),
                // crest-hit swell (shorter, peaks ~650 ms then recedes)
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 1900f, frequencyEnd = 480f,
                    amplitude = 0.24f, attackMs = 650f, decayMs = 700f, sustain = 0.18f, releaseMs = 900f, durationMs = 3200f,
                    tremoloRate = 3.2f, tremoloDepth = 0.3f),
            ),
        ),
        "quake" to OGSynthScene(
            name = "quake",
            layers = listOf(
                // deep ground rumble
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 50f, frequencyEnd = 92f,
                    amplitude = 0.46f, attackMs = 240f, decayMs = 1000f, sustain = 0.68f, releaseMs = 1100f, durationMs = 4800f,
                    tremoloRate = 7.2f, tremoloDepth = 0.45f),
                // fast earth-shear shudder 155→75 Hz (replaces the SAW)
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 155f, frequencyEnd = 75f,
                    amplitude = 0.34f, attackMs = 350f, decayMs = 900f, sustain = 0.55f, releaseMs = 1000f, durationMs = 4600f,
                    tremoloRate = 10.5f, tremoloDepth = 0.52f),
                // sub-bass floor sinking 64→34 Hz
                OGSynthSpec(waveform = OGWaveform.SINE, frequency = 64f, frequencyEnd = 34f,
                    amplitude = 0.38f, attackMs = 60f, decayMs = 1200f, sustain = 0.42f, releaseMs = 1100f, durationMs = 4800f,
                    tremoloRate = 5.5f, tremoloDepth = 0.3f),
                // rock-crack that ruptures mid-quake (slow attack 850 ms, not at t=0)
                OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 1100f, frequencyEnd = 160f,
                    amplitude = 0.34f, attackMs = 850f, decayMs = 550f, sustain = 0.15f, releaseMs = 800f, durationMs = 3400f,
                    tremoloRate = 4.8f, tremoloDepth = 0.48f),
            ),
        ),
    )

    /** Look up a [scenes] entry by name, or `null` if there is none. */
    fun scene(name: String): OGSynthScene? = scenes[name.lowercase()]

    // ── OGSynthSong codec ─────────────────────────────────────────────────────

    /** Decode a JSON song pack. Throws on malformed input. */
    fun decodeSong(text: String): OGSynthSong =
        json.decodeFromString(OGSynthSong.serializer(), OGAiVector.extractJson(text))

    /** [decodeSong] but returns `null` instead of throwing. */
    fun decodeSongOrNull(text: String): OGSynthSong? = runCatching { decodeSong(text) }.getOrNull()

    /** Serialize a song to compact JSON. */
    fun encode(song: OGSynthSong): String = json.encodeToString(OGSynthSong.serializer(), song)

    // ── Song presets ──────────────────────────────────────────────────────────

    /**
     * Ready-made multi-track [OGSynthSong] objects — short compositions for common game events.
     *
     * - **victory_fanfare** — C–E–G–C5 on SQUARE; classic game win jingle.
     * - **game_over** — descending G–E–C–A3 on SINE; melancholy defeat.
     * - **item_pickup** — ascending pair of notes on SINE; coin/item collect.
     * - **creepy_theme** — minor descending loop on SAW; horror / tension ambience.
     * - **boss_intro** — low staccato pulse + high shriek on SQUARE; boss appearance.
     */
    val songs: Map<String, OGSynthSong> = linkedMapOf(
        "victory_fanfare" to OGSynthSong(
            name = "victory_fanfare",
            tracks = listOf(
                OGSynthTrack(
                    name = "melody",
                    waveform = OGWaveform.SINE,   // SQUARE→SINE: warm & cheerful instead of the buzzy retro beep
                    amplitude = 0.5f,
                    attackMs = 5f, decayMs = 20f, sustain = 0.8f, releaseMs = 40f,
                    notes = listOf(
                        OGSynthNote(OGSynthNotes.C4, 150f),
                        OGSynthNote(OGSynthNotes.E4, 150f),
                        OGSynthNote(OGSynthNotes.G4, 150f),
                        OGSynthNote(OGSynthNotes.C5, 500f),
                    ),
                ),
                OGSynthTrack(
                    name = "bass",
                    waveform = OGWaveform.SINE,   // SQUARE→SINE: rounded low end under the fanfare, no buzz
                    amplitude = 0.3f,
                    attackMs = 5f, decayMs = 30f, sustain = 0.6f, releaseMs = 60f,
                    notes = listOf(
                        OGSynthNote(OGSynthNotes.C3, 300f),
                        OGSynthNote(0f, 150f),   // rest
                        OGSynthNote(OGSynthNotes.G3, 500f),
                    ),
                ),
                OGSynthTrack(
                    name = "sub",
                    waveform = OGWaveform.SINE,
                    amplitude = 0.35f,
                    attackMs = 5f, decayMs = 80f, sustain = 0.7f, releaseMs = 120f,
                    notes = listOf(
                        OGSynthNote(note = "C2", durationMs = 450f),
                        OGSynthNote(note = "C2", durationMs = 500f),   // re-hit on the final chord
                    ),
                ),
            ),
        ),
        "game_over" to OGSynthSong(
            name = "game_over",
            tracks = listOf(
                OGSynthTrack(
                    name = "melody",
                    waveform = OGWaveform.SINE,
                    amplitude = 0.5f,
                    attackMs = 20f, decayMs = 60f, sustain = 0.6f, releaseMs = 200f,
                    notes = listOf(
                        OGSynthNote(OGSynthNotes.G4, 300f),
                        OGSynthNote(OGSynthNotes.E4, 300f),
                        OGSynthNote(OGSynthNotes.C4, 300f),
                        OGSynthNote(OGSynthNotes.A3, 700f),
                    ),
                ),
                OGSynthTrack(
                    name = "bass",
                    waveform = OGWaveform.SINE,
                    amplitude = 0.4f,
                    attackMs = 15f, decayMs = 120f, sustain = 0.6f, releaseMs = 300f,
                    notes = listOf(
                        OGSynthNote(note = "G2", durationMs = 300f),
                        OGSynthNote(note = "E2", durationMs = 300f),
                        OGSynthNote(note = "C2", durationMs = 300f),
                        OGSynthNote(note = "A1", durationMs = 700f),   // 55 Hz floor on the last, sinking note
                    ),
                ),
            ),
        ),
        "item_pickup" to OGSynthSong(
            name = "item_pickup",
            tracks = listOf(
                OGSynthTrack(
                    name = "pickup",
                    waveform = OGWaveform.SINE,
                    amplitude = 0.55f,
                    attackMs = 5f, decayMs = 15f, sustain = 0.0f, releaseMs = 30f,
                    notes = listOf(
                        OGSynthNote(OGSynthNotes.A4, 80f),
                        OGSynthNote(OGSynthNotes.C5, 120f),
                    ),
                ),
                OGSynthTrack(
                    name = "body",
                    waveform = OGWaveform.SINE,
                    amplitude = 0.3f,
                    attackMs = 2f, decayMs = 90f, sustain = 0f, releaseMs = 60f,
                    notes = listOf(OGSynthNote(note = "A2", durationMs = 200f)),   // short low thump under the chime
                ),
            ),
        ),
        "creepy_theme" to OGSynthSong(
            name = "creepy_theme",
            tracks = listOf(
                OGSynthTrack(
                    name = "melody",
                    waveform = OGWaveform.SAW,
                    amplitude = 0.3f,
                    attackMs = 60f, decayMs = 40f, sustain = 0.5f, releaseMs = 300f,
                    notes = listOf(
                        OGSynthNote(OGSynthNotes.A4, 500f),
                        OGSynthNote(OGSynthNotes.Ab4, 500f),
                        OGSynthNote(OGSynthNotes.G4, 500f),
                        OGSynthNote(OGSynthNotes.Fs4, 800f),
                        OGSynthNote(0f, 200f),
                    ),
                ),
                OGSynthTrack(
                    name = "drone",
                    waveform = OGWaveform.SAW,
                    amplitude = 0.15f,
                    attackMs = 400f, decayMs = 0f, sustain = 1f, releaseMs = 500f,
                    notes = listOf(
                        OGSynthNote(OGSynthNotes.A3, 2500f),
                    ),
                ),
            ),
        ),
        "boss_intro" to OGSynthSong(
            name = "boss_intro",
            tracks = listOf(
                OGSynthTrack(
                    name = "pulse",
                    waveform = OGWaveform.SQUARE,
                    amplitude = 0.5f,
                    attackMs = 2f, decayMs = 60f, sustain = 0f, releaseMs = 40f,
                    notes = listOf(
                        OGSynthNote(OGSynthNotes.A3, 200f),
                        OGSynthNote(0f, 100f),
                        OGSynthNote(OGSynthNotes.A3, 200f),
                        OGSynthNote(0f, 100f),
                        OGSynthNote(OGSynthNotes.A3, 200f),
                    ),
                ),
                OGSynthTrack(
                    name = "shriek",
                    waveform = OGWaveform.SAW,
                    amplitude = 0.35f,
                    attackMs = 50f, decayMs = 80f, sustain = 0.4f, releaseMs = 300f,
                    notes = listOf(
                        OGSynthNote(0f, 700f),  // rest — enters late
                        OGSynthNote(OGSynthNotes.Eb5, 600f),
                    ),
                ),
            ),
        ),
    )

    /** Look up a [songs] entry by name, or `null` if there is none. */
    fun song(name: String): OGSynthSong? = songs[name.lowercase()]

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
          "frequency":     <Hz (440): start pitch; for NOISE the low-pass cutoff (60=rumble, 5000=hiss)>,
          "frequencyEnd":  <Hz (-1): sweep target; -1 = no sweep>,
          "amplitude":     <0..1 (0.8)>,
          "attackMs":      <ms (10): ramp-up time>,
          "decayMs":       <ms (50): peak→sustain time>,
          "sustain":       <0..1 (0.7): hold level after decay>,
          "releaseMs":     <ms (150): tail fade>,
          "durationMs":    <ms (300); 0 = infinite loop>,
          "tremoloRate":   <Hz (0): LFO amplitude modulation rate; 0 = off>,
          "tremoloDepth":  <0..1 (0): LFO depth; 1 = silences on trough>,
          "delayMs":       <ms (0): silence before the sound starts>,
          "sweepCurve":    <"LINEAR"|"EXP" ("LINEAR"): EXP = natural pitch/cutoff sweep>,
          "sweepMs":       <ms (-1): sweep length, then hold the target; -1 = whole duration>,
          "envCurve":      <"LINEAR"|"EXP" ("LINEAR"): EXP = punchy decay, natural fade-out>,
          "filter":        <"NONE"|"LOWPASS"|"HIGHPASS"|"BANDPASS" ("NONE")>,
          "cutoff":        <Hz (1000): filter cutoff / centre>,
          "cutoffEnd":     <Hz (-1): filter sweep target; -1 = none>,
          "resonance":     <0..1 (0): 1 = sharp whistling peak at the cutoff>,
          "filterLfoRate": <Hz (0): cutoff wobble rate (wind howl, wah)>,
          "filterLfoDepth":<0..1 (0): wobble depth; 1 = ±2 octaves>,
          "fmRatio":       <(0): SINE only — modulator = pitch × ratio; 0 = off; 1/2/3 harmonic, 1.4/3.5 bell/metal>,
          "fmIndex":       <(0): FM brightness; 1-5 rich, >8 harsh>,
          "fmIndexEnd":    <(-1): FM brightness at the end (falling = ringing bell); -1 = constant>,
          "drive":         <0..1 (0): soft saturation; adds overtones so bass is heard on phone speakers>,
          "noiseSeed":     <int (0): different NOISE texture>,
          "unison":        <1..7 (1): detuned copies of the oscillator summed into one thick tone; not for NOISE>,
          "detuneCents":   <cents (0): half-width of the unison spread; 5-15 warm chorus, 20-40 supersaw>
        }

        Guidelines:
        - Pitch sweep (frequencyEnd): thunder (high→low), powerup (low→high), sword (mid→low)
        - Tremolo: wind (rate=0.5-2, depth=0.4-0.7), engine (rate=8-20, depth=0.1-0.2)
        - Impacts: NOISE/SQUARE, low freq, attack≤5ms, sustain=0
        - NOISE colour: frequency is a low-pass cutoff — low = dark rumble, high = bright hiss
        - Blips/UI: SINE, mid-high freq, total ≤150ms
        - Ambience: durationMs=0 (loop), slow attack
        - Kick / laser / drop: sweepCurve=EXP with a short sweepMs (e.g. 150→45 Hz over 60 ms, then hold)
        - Plucks, hits and tails sound natural with envCurve=EXP
        - Warm / muffled synth: SAW + LOWPASS (cutoff 600-1500); zap / wah: sweep cutoff→cutoffEnd with resonance 0.5-0.8
        - Whistling wind: NOISE + BANDPASS, resonance 0.6-0.9, filterLfoRate 0.2-1, filterLfoDepth 0.3-0.6
        - With a filter, NOISE colour comes from cutoff (not frequency); HIGHPASS NOISE = spray, hiss, hi-hat
        - Bells / chimes / crystals: SINE + fmRatio 1.4-3.5, fmIndex 3-6 → fmIndexEnd 0, envCurve=EXP
        - Bass that must be heard on phones: drive 0.3-0.6 on the low SINE/SAW layer
        - Warm pad / supersaw: SAW + unison 3-7 + detuneCents 8-25 (+ LOWPASS to soften) instead of stacking layers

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
              "tremoloRate": <Hz>, "tremoloDepth": <0..1>,
              "delayMs": <ms; when this layer starts>,
              "sweepCurve": "LINEAR"|"EXP", "sweepMs": <ms or -1>, "envCurve": "LINEAR"|"EXP",
              "filter": "NONE"|"LOWPASS"|"HIGHPASS"|"BANDPASS", "cutoff": <Hz>, "cutoffEnd": <Hz or -1>,
              "resonance": <0..1>, "filterLfoRate": <Hz>, "filterLfoDepth": <0..1>,
              "fmRatio": <0=off>, "fmIndex": <0..10>, "fmIndexEnd": <or -1>, "drive": <0..1>,
              "unison": <1..7>, "detuneCents": <cents>
            }
          ]
        }
        Every field is optional; omit what you do not need. The per-field meaning is the same as a single sound:
        EXP curves = natural sweeps and fades; filter + resonance + cutoff sweep/wobble = wind, wah, zaps;
        fmRatio/fmIndex on SINE = bells and metal; drive = audible bass on phone speakers.

        For NOISE layers "frequency" is a low-pass cutoff: low values = dark rumble, high = bright hiss.
        A NOISE sweep (frequency → frequencyEnd) darkens or brightens the noise over time.

        Layer mixing strategy:
        - Keep per-layer amplitudes low (0.3-0.5) to avoid clipping when summed
        - Use different waveforms per layer for timbral richness
        - Sub-bass (50-120Hz NOISE) + mid crack (500-2000Hz) is a classic explosion combo
        - Harmonic sines (440+660+880Hz) make magic/mystical chords
        - Multiple NOISE layers at different frequencies (100Hz+1000Hz+5000Hz) = full rain spectrum
          (each layer gets its own independent noise)
        - Tell a story with delayMs: e.g. quake = low rumble at 0 → cracking HIGHPASS noise at 400 →
          rubble bursts at 900; wave = swell at 0 → crash at 600 → hiss drain at 1100
        - Make events distinct by filter: BANDPASS + filterLfo = howling wind / tornado,
          LOWPASS sweep down = flood roar, HIGHPASS = spray / debris, low SINE + drive = ground shake

        Output JSON only, no prose, no fences.

        Task: $instruction
    """.trimIndent()

    /**
     * Build a prompt constraining a model to output a valid [OGSynthSong] JSON pack.
     * Pass the reply to [decodeSong].
     *
     * Asks for note names and beats (not raw Hz / ms) — what models compose reliably — plus one worked example.
     */
    fun songPrompt(instruction: String): String = """
        You output ONLY a JSON object describing a synthesized song for the KMPMedia library.
        A song has 1-4 tracks; each track is one voice (melody, bass, percussion) with a list of notes
        played in sequence. All tracks start together and are mixed.

        Pitch: write "note" as a name — letter A-G, optional # (sharp) or b (flat), octave number
        (e.g. "C4" = middle C, "F#3", "Bb4"). Use "rest" for silence.
        Length: set "bpm" on the song and write each note's "beats" (1 = quarter note, 0.5 = eighth,
        2 = half). Make every track's beats add up to the same total so they end together.

        Schema:
        {
          "name": "<song name>",
          "bpm": <tempo, e.g. 90-160>,
          "tracks": [
            {
              "name": "<voice name, e.g. melody/bass/drums>",
              "waveform": "SINE"|"SQUARE"|"SAW"|"NOISE",
              "amplitude": <0..1; keep ≤0.5 per track to avoid clipping when mixed>,
              "attackMs": <ms (10)>,
              "decayMs": <ms (30)>,
              "sustain": <0..1 (0.7)>,
              "releaseMs": <ms (80)>,
              "notes": [ {"note": "<name or rest>", "beats": <number>, "velocity": <0..1 (1.0)>} ],
              "instrument": <optional: a full sound object (same fields as a single sound: waveform,
                             filter, cutoff, resonance, fmRatio, fmIndex, drive, envCurve, attackMs…);
                             when set it replaces the track's waveform/envelope and each note plays it>
            }
          ]
        }

        Example — a 2-bar victory jingle (each track totals 8 beats):
        {"name":"victory","bpm":140,"tracks":[
          {"name":"melody","waveform":"SQUARE","amplitude":0.4,"attackMs":5,"decayMs":20,"sustain":0.8,"releaseMs":40,
           "notes":[{"note":"C5","beats":1},{"note":"E5","beats":1},{"note":"G5","beats":1},{"note":"C6","beats":3},{"note":"rest","beats":2}]},
          {"name":"bass","waveform":"SQUARE","amplitude":0.25,"attackMs":5,"decayMs":30,"sustain":0.6,"releaseMs":60,
           "notes":[{"note":"C3","beats":2},{"note":"G3","beats":2},{"note":"C3","beats":4}]}
        ]}

        Composition tips:
        - Short staccato notes (attackMs≤5, sustain=0, beats≤0.5) → chiptune / 8-bit feel
        - Longer notes with slow attack → pads, ambient melodies
        - SQUARE = classic 8-bit / game; SINE = clean / ethereal; SAW = string / lead; NOISE = percussion
        - Bass track: one or two octaves below the melody (octave 2-3)
        - Percussion: NOISE; the note sets the noise brightness ("C2" = kick thump, "C7" = hi-hat hiss),
          sustain=0, short decay
        - Richer voices via "instrument": bell lead {"waveform":"SINE","fmRatio":3.5,"fmIndex":4,
          "fmIndexEnd":0,"envCurve":"EXP","decayMs":400,"sustain":0}; warm bass {"waveform":"SAW",
          "filter":"LOWPASS","cutoff":500,"drive":0.3}

        Output JSON only, no prose, no fences.

        Task: $instruction
    """.trimIndent()
}
