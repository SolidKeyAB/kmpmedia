package com.solidkey.painpoints.fx

import com.solidkey.painpoints.ai.OGAiVector

/**
 * Codec + presets for [OGTapRippleSpec].
 *
 * Presets:
 * - [FINGER]    — soft white concentric pulse; universal demo-mode fingerprint indicator
 * - [NEON]      — bright cyan single ring; game UI / keyboard highlight
 * - [GHOST]     — near-invisible single ring; subtle guided-interaction hint
 */
object OGTapRipple {
    val json get() = OGAiVector.json

    fun decodeSpec(text: String): OGTapRippleSpec =
        json.decodeFromString(OGTapRippleSpec.serializer(), OGAiVector.extractJson(text))

    fun decodeSpecOrNull(text: String): OGTapRippleSpec? =
        runCatching { decodeSpec(text) }.getOrNull()

    fun encode(spec: OGTapRippleSpec): String =
        json.encodeToString(OGTapRippleSpec.serializer(), spec)

    fun preset(name: String): OGTapRippleSpec? = presets[name.lowercase()]

    fun tapRipplePrompt(instruction: String): String = """
        You output ONLY a JSON object describing a tap-indicator overlay for the KMPMedia library.
        Each tap spawns concentric expanding rings that fade out from the press point.

        color: hex ring stroke colour.
        dotColor: hex centre-dot fill colour.
        ringCount: 1–4 concentric rings per tap.
        ringStagger: time fraction between ring starts (0 = all at once, 0.3 = well-staggered).
        maxRadius: how far rings expand, fraction of min(W,H).
        decayLambda: fade speed (higher = faster fade; 1=slow, 5=snappy).
        lineWidth: ring stroke width, fraction of min(W,H).
        dotRadius: centre dot radius, fraction of min(W,H). 0 = no dot.
        peakAlpha: 0..1 maximum ring opacity.

        Fields (all optional): name, color, dotColor, ringCount, ringStagger, maxRadius,
        decayLambda, lineWidth, dotRadius, peakAlpha.

        Output ONLY the JSON object.

        $instruction
    """.trimIndent()

    // ── Presets ──────────────────────────────────────────────────────────────────────────────────

    /** Soft white concentric pulse — the universal demo-mode fingerprint indicator. */
    val FINGER = OGTapRippleSpec(
        name = "finger",
        color = "#FFFFFF", dotColor = "#FFFFFF",
        ringCount = 2, ringStagger = 0.22f,
        maxRadius = 0.22f, decayLambda = 2.4f,
        lineWidth = 0.010f, dotRadius = 0.022f, peakAlpha = 0.80f,
    )

    /** Bright cyan single ring — sharp game UI / keyboard highlight. */
    val NEON = OGTapRippleSpec(
        name = "neon",
        color = "#00E5FF", dotColor = "#00E5FF",
        ringCount = 1, ringStagger = 0f,
        maxRadius = 0.18f, decayLambda = 3.5f,
        lineWidth = 0.016f, dotRadius = 0.018f, peakAlpha = 1.0f,
    )

    /** Near-invisible single ring — subtle guided-interaction hint. */
    val GHOST = OGTapRippleSpec(
        name = "ghost",
        color = "#FFFFFF", dotColor = "#FFFFFF",
        ringCount = 1, ringStagger = 0f,
        maxRadius = 0.26f, decayLambda = 1.8f,
        lineWidth = 0.007f, dotRadius = 0f, peakAlpha = 0.28f,
    )

    val presets: Map<String, OGTapRippleSpec> = listOf(FINGER, NEON, GHOST).associateBy { it.name!! }
}
