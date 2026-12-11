package com.solidkey.painpoints.audio.synth

/**
 * A deterministic, **network-free** [OGSynthSoundAuthor] that turns a plain-English description
 * into a playable [OGSynthScene] — with no language model, no key, and no call. It scans the
 * instruction for event keywords (rain, thunder, fire, hurricane…) and returns the closest
 * built-in [OGSynths.scenes] preset. Unknown descriptions fall back to a soft ambient noise
 * scene so the loop always produces audio.
 *
 * This is the **honest floor** of KMPMedia's describe→sound loop: it works offline, in tests,
 * and whenever no model is configured. A real model — wired via [OGSynthAuthoring.modelAuthor]
 * — produces richer, model-authored scenes through the exact same [OGSynthScene] format. Pair
 * the two with [OGSynthAuthoring.resilient] (model first, this as the safety net).
 */
public class OGOfflineSynthAuthor : OGSynthSoundAuthor {

    override suspend fun author(instruction: String): OGSynthScene = direct(instruction)

    /** The pure, synchronous core (no coroutines) — the same result [author] returns. Handy for
     *  tests and non-suspend call sites. */
    public fun direct(instruction: String): OGSynthScene {
        val t = instruction.lowercase()
        val name = when {
            t.hasAny("explosion", "explode", "blast", "detonate", "bomb", "kaboom") -> "explosion"
            t.hasAny("glass", "shatter", "smash", "crash", "break") -> "glass_shatter"
            t.hasAny("powerup", "power up", "power-up", "charge", "level up", "upgrade", "boost") -> "powerup_full"
            t.hasAny("hurricane", "typhoon", "cyclone", "gale", "squall") -> "hurricane"
            t.hasAny("thunder", "lightning", "thunderclap", "tempest") -> "thunder"
            t.hasAny("fire", "flame", "blaze", "lava", "ember", "inferno", "wildfire") -> "fire"
            t.hasAny("magic", "spell", "enchant", "mystical", "arcane", "fantasy", "wizard") -> "magic"
            t.hasAny("rain", "drizzle", "shower", "downpour", "precipitation") -> "rain"
            t.hasAny("wind", "breeze", "gust", "storm") -> "hurricane"
            t.hasAny("sword", "slash", "swipe", "slice", "blade", "katana") ->
                return singleLayer(OGSynths.preset("sword_swing")!!, "sword_swing")
            t.hasAny("crack", "snap", "break") ->
                return singleLayer(OGSynths.preset("thunder_crack")!!, "crack")
            t.hasAny("horror", "drone", "eerie", "creepy", "haunted") ->
                return singleLayer(OGSynths.preset("horror_drone")!!, "horror_drone")
            else -> null
        }
        return name?.let { OGSynths.scene(it)!! } ?: fallbackScene(instruction)
    }

    private fun singleLayer(spec: OGSynthSpec, sceneName: String): OGSynthScene =
        OGSynthScene(name = sceneName, layers = listOf(spec))

    /** Soft ambient noise — the absolute floor when nothing else matches. */
    private fun fallbackScene(instruction: String): OGSynthScene = OGSynthScene(
        name = instruction.take(32).trim(),
        layers = listOf(
            OGSynthSpec(
                waveform = OGWaveform.NOISE,
                frequency = 400f,
                amplitude = 0.3f,
                attackMs = 400f, decayMs = 0f, sustain = 1f, releaseMs = 600f,
                durationMs = 0f,
                tremoloRate = 0.5f, tremoloDepth = 0.2f,
            ),
        ),
    )

    private fun String.hasAny(vararg needles: String): Boolean = needles.any { this.contains(it) }
}
