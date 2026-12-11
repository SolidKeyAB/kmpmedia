package com.solidkey.painpoints.audio.synth

/**
 * A deterministic, **network-free** director that maps a plain-English description to either a
 * playable [OGSynthScene] (atmosphere / FX) or an [OGSynthSong] (melodic sequence) — no language
 * model, no key, no network call.
 *
 * Implements [OGSynthSoundAuthor] so it can be passed as the safety-net fallback to
 * [OGSynthAuthoring.resilient]. For songs, call [directSong] directly or wrap with
 * [OGSynthAuthoring.resilientSong] using [asSongAuthor].
 *
 * This is the **honest floor**: the loop always produces audio, even offline. A real model
 * wired via [OGSynthAuthoring.modelAuthor] / [OGSynthAuthoring.songModelAuthor] produces richer
 * results through the exact same format. Pair the two with [OGSynthAuthoring.resilient] /
 * [OGSynthAuthoring.resilientSong] (model first, this as the net).
 */
public class OGOfflineSynthAuthor : OGSynthSoundAuthor {

    override suspend fun author(instruction: String): OGSynthScene = direct(instruction)

    /**
     * Return this author as an [OGSynthSongAuthor] backed by [directSong].
     * Use as the fallback in [OGSynthAuthoring.resilientSong].
     */
    public fun asSongAuthor(): OGSynthSongAuthor = OGSynthSongAuthor { directSong(it) }

    // ── Scene / FX ────────────────────────────────────────────────────────────

    /** Pure synchronous core — same result as [author]. Handy for tests and non-suspend call sites. */
    public fun direct(instruction: String): OGSynthScene {
        val t = instruction.lowercase()
        val name = when {
            t.hasAny("explosion", "explode", "blast", "detonate", "bomb", "kaboom") -> "explosion"
            t.hasAny("glass", "shatter", "smash", "crash") -> "glass_shatter"
            t.hasAny("powerup", "power up", "power-up", "charge", "level up", "upgrade", "boost") -> "powerup_full"
            t.hasAny("hurricane", "typhoon", "cyclone", "gale", "squall") -> "hurricane"
            t.hasAny("thunder", "lightning", "thunderclap", "tempest") -> "thunder"
            t.hasAny("fire", "flame", "blaze", "lava", "ember", "inferno", "wildfire") -> "fire"
            t.hasAny("magic", "spell", "enchant", "mystical", "arcane", "fantasy", "wizard") -> "magic"
            t.hasAny("rain", "drizzle", "shower", "downpour", "precipitation") -> "rain"
            t.hasAny("wind", "breeze", "gust", "storm") -> "hurricane"
            t.hasAny("sword", "slash", "swipe", "slice", "blade", "katana") ->
                return singleLayer(OGSynths.preset("sword_swing")!!, "sword_swing")
            t.hasAny("crack", "snap") ->
                return singleLayer(OGSynths.preset("thunder_crack")!!, "crack")
            t.hasAny("horror", "drone", "eerie", "haunted") ->
                return singleLayer(OGSynths.preset("horror_drone")!!, "horror_drone")
            else -> null
        }
        return name?.let { OGSynths.scene(it)!! } ?: fallbackScene(instruction)
    }

    private fun singleLayer(spec: OGSynthSpec, sceneName: String): OGSynthScene =
        OGSynthScene(name = sceneName, layers = listOf(spec))

    private fun fallbackScene(instruction: String): OGSynthScene = OGSynthScene(
        name = instruction.take(32).trim(),
        layers = listOf(
            OGSynthSpec(
                waveform = OGWaveform.NOISE,
                frequency = 400f, amplitude = 0.3f,
                attackMs = 400f, decayMs = 0f, sustain = 1f, releaseMs = 600f, durationMs = 0f,
                tremoloRate = 0.5f, tremoloDepth = 0.2f,
            ),
        ),
    )

    // ── Song / melodic sequence ───────────────────────────────────────────────

    /**
     * Map [instruction] to the nearest built-in [OGSynths.songs] preset by keyword matching.
     * Unknown descriptions fall back to a simple two-note pickup motif so the loop always
     * produces something musical.
     */
    public fun directSong(instruction: String): OGSynthSong {
        val t = instruction.lowercase()
        val name = when {
            t.hasAny("victory", "win", "fanfare", "triumph", "success", "complete") -> "victory_fanfare"
            t.hasAny("game over", "defeat", "lose", "lost", "fail", "death", "dead") -> "game_over"
            t.hasAny("pickup", "item", "coin", "collect", "grab") -> "item_pickup"
            t.hasAny("boss", "villain", "enemy", "danger", "threat") -> "boss_intro"
            t.hasAny("creepy", "horror", "scary", "eerie", "dark", "haunted", "mystery") -> "creepy_theme"
            else -> null
        }
        return name?.let { OGSynths.song(it)!! } ?: fallbackSong(instruction)
    }

    private fun fallbackSong(instruction: String): OGSynthSong = OGSynthSong(
        name = instruction.take(32).trim(),
        tracks = listOf(
            OGSynthTrack(
                waveform = OGWaveform.SINE,
                amplitude = 0.5f,
                attackMs = 10f, decayMs = 20f, sustain = 0.6f, releaseMs = 60f,
                notes = listOf(
                    OGSynthNote(OGSynthNotes.A4, 150f),
                    OGSynthNote(OGSynthNotes.C5, 250f),
                ),
            ),
        ),
    )

    private fun String.hasAny(vararg needles: String): Boolean = needles.any { this.contains(it) }
}
