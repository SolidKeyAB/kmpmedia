package com.solidkey.painpoints.fx

import com.solidkey.painpoints.ai.OGAiVector

/**
 * Codec + presets for [OGDebrisSpec]. Decode a JSON pack, encode one back, build a model prompt,
 * and reach for a ready-made burst ([ROCK_EARTH], [ROCK_SPACE], [GLASS], [MOON], [LAVA]).
 *
 * The standout parameter across presets is **[OGDebrisSpec.gravity]**:
 * - [ROCK_SPACE] sets `gravity = 0` → straight-line trajectories in zero-g.
 * - [MOON] sets `gravity = 162` → slow, graceful arcs.
 * - [ROCK_EARTH] uses `gravity = 980` → fast downward arcs, familiar Earth feel.
 */
object OGDebris {
    val json get() = OGAiVector.json

    fun decodeSpec(text: String): OGDebrisSpec =
        json.decodeFromString(OGDebrisSpec.serializer(), OGAiVector.extractJson(text))

    fun decodeSpecOrNull(text: String): OGDebrisSpec? = runCatching { decodeSpec(text) }.getOrNull()

    fun encode(spec: OGDebrisSpec): String = json.encodeToString(OGDebrisSpec.serializer(), spec)

    fun preset(name: String): OGDebrisSpec? = presets[name.lowercase()]

    fun debrisPrompt(instruction: String): String = """
        You output ONLY a JSON object describing a debris burst for the KMPMedia library.

        Fragments are ejected from an impact point and travel under configurable gravity:
        gravity=0 → straight-line zero-g (space); gravity=980 → Earth arc; gravity=162 → Moon arc.
        impactAngleDeg points the ejection cone (270=up, 90=down, 0=right).
        spread is the full cone width in degrees (360=omnidirectional).
        fragmentShape: ROCK | SHARD | SPLINTER | CIRCLE.
        speed is the ejection speed as a fraction of view minSide per second.
        fragmentSize is the max fragment radius as a fraction of view minSide.

        Fields (all optional): name, fragmentColor, dustColor, fragmentCount, dustCount,
        gravity, speed, spread, impactAngleDeg, fragmentSize, fragmentShape, duration, seed.

        Schema: {"name":"<short name>", ...fields...}
        Example: {"name":"rock_space","fragmentColor":"#8D6E63","dustColor":"#BCAAA4","gravity":0,"speed":0.5,"spread":360,"fragmentShape":"ROCK"}

        Output the JSON only, with no prose and no markdown fences.

        Task: $instruction
    """.trimIndent()

    /** Grey rock chunks flying upward in Earth gravity — classic collision splash. */
    val ROCK_EARTH = OGDebrisSpec(
        name = "rock_earth",
        fragmentColor = "#8D6E63", dustColor = "#BCAAA4",
        fragmentCount = 14, dustCount = 7,
        gravity = 980f, speed = 0.48f,
        spread = 150f, impactAngleDeg = 270f,
        fragmentSize = 0.030f, fragmentShape = OGDebrisShape.ROCK,
        duration = 1.3f,
    )

    /** Zero-gravity rock burst — fragments travel in straight lines outward. Perfect for space. */
    val ROCK_SPACE = OGDebrisSpec(
        name = "rock_space",
        fragmentColor = "#78909C", dustColor = "#90A4AE",
        fragmentCount = 16, dustCount = 8,
        gravity = 0f, speed = 0.42f,
        spread = 360f, impactAngleDeg = 270f,
        fragmentSize = 0.026f, fragmentShape = OGDebrisShape.ROCK,
        duration = 1.5f,
    )

    /** Glass shards — thin bright splinters scatter under Earth gravity. */
    val GLASS = OGDebrisSpec(
        name = "glass",
        fragmentColor = "#E0F7FA", dustColor = "#B2EBF2",
        fragmentCount = 18, dustCount = 5,
        gravity = 980f, speed = 0.55f,
        spread = 160f, impactAngleDeg = 270f,
        fragmentSize = 0.022f, fragmentShape = OGDebrisShape.SHARD,
        duration = 1.1f,
    )

    /** Moon-gravity debris — slow graceful arcs, rocks hang in the air. */
    val MOON = OGDebrisSpec(
        name = "moon",
        fragmentColor = "#BDBDBD", dustColor = "#E0E0E0",
        fragmentCount = 12, dustCount = 10,
        gravity = 162f, speed = 0.38f,
        spread = 180f, impactAngleDeg = 270f,
        fragmentSize = 0.032f, fragmentShape = OGDebrisShape.ROCK,
        duration = 2.0f,
    )

    /** Lava impact — orange splinters fly outward with mild downward arc. */
    val LAVA = OGDebrisSpec(
        name = "lava",
        fragmentColor = "#FF6D00", dustColor = "#FF9100",
        fragmentCount = 10, dustCount = 8,
        gravity = 600f, speed = 0.50f,
        spread = 140f, impactAngleDeg = 270f,
        fragmentSize = 0.028f, fragmentShape = OGDebrisShape.SPLINTER,
        duration = 1.4f,
    )

    /**
     * Water droplet hitting soil — muddy brown drops crown upward, arc back down under full gravity.
     * Pairs with [OGShockwave.SPLASH] or [OGRipple] for the surface ring.
     */
    val WATER_SOIL = OGDebrisSpec(
        name = "water_soil",
        fragmentColor = "#795548", dustColor = "#A1887F",
        fragmentCount = 14, dustCount = 10,
        gravity = 980f, speed = 0.42f,
        spread = 130f, impactAngleDeg = 270f,
        fragmentSize = 0.018f, fragmentShape = OGDebrisShape.CIRCLE,
        duration = 1.0f,
    )

    /**
     * Water droplet hitting solid ground (concrete / rock) — clean blue-white drops spray upward,
     * fall back down fast. Pairs with [OGShockwave.SPLASH] for the surface ring.
     */
    val WATER_CONCRETE = OGDebrisSpec(
        name = "water_concrete",
        fragmentColor = "#4FC3F7", dustColor = "#E1F5FE",
        fragmentCount = 16, dustCount = 8,
        gravity = 980f, speed = 0.50f,
        spread = 120f, impactAngleDeg = 270f,
        fragmentSize = 0.015f, fragmentShape = OGDebrisShape.CIRCLE,
        duration = 0.9f,
    )

    val presets: Map<String, OGDebrisSpec> =
        listOf(ROCK_EARTH, ROCK_SPACE, GLASS, MOON, LAVA, WATER_SOIL, WATER_CONCRETE)
            .associateBy { it.name!! }
}
