package com.solidkey.painpoints.fx

import com.solidkey.painpoints.ai.OGAiVector

/**
 * The **codec + presets** for [OGCloudSpec]: decode a JSON spec, encode one back, build a model prompt,
 * and reach for a ready-made look ([CUMULUS], [BANK], [STORM_CANOPY], [FOG_BANK]). The presets are only
 * data; any combination of the spec's knobs is a valid cloud. Lenient JSON, tolerant extraction, no
 * network, no AI SDK.
 */
object OGClouds {
    val json get() = OGAiVector.json

    fun decodeSpec(text: String): OGCloudSpec =
        json.decodeFromString(OGCloudSpec.serializer(), OGAiVector.extractJson(text))

    fun decodeSpecOrNull(text: String): OGCloudSpec? = runCatching { decodeSpec(text) }.getOrNull()

    fun encode(spec: OGCloudSpec): String = json.encodeToString(OGCloudSpec.serializer(), spec)

    /** Look up a built-in preset by name (case-insensitive), or `null`. */
    fun preset(name: String): OGCloudSpec? = presets[name.lowercase()]

    fun cloudPrompt(instruction: String): String = """
        You output ONLY a JSON object describing a side-view cloud for the KMPMedia library.

        It renders as 1 to 4 stacked silhouettes with lumpy noise edges and a flat base: the back layer is
        tallest and uses color, front layers are shorter and shift toward shadeColor (for a hanging cloud,
        make color the darker tone). anchor "bottom"
        grows up from a base, "top" hangs down from the top (lumps become pouches). envelope 0 is an
        edge-to-edge bank, 1 a single dome. billow and opacity are 0..1; lumps is roughly how many lumps
        across the width; churn is how fast the outline boils (0 = still); drift is widths per second.

        Fields (all optional): name, anchor, envelope, color, shadeColor, layers, billow, lumps, detail,
        churn, drift, opacity, seed.

        Schema: {"name":"<short name>", ...fields...}
        Example: {"name":"cumulus","anchor":"bottom","envelope":1,"color":"#FFFFFF","shadeColor":"#9AA6B5","layers":3,"billow":0.9,"lumps":5}

        Output the JSON only, with no prose and no markdown fences.

        Task: $instruction
    """.trimIndent()

    /** A single fair-weather dome: white top, cool grey underside, slow boil. */
    val CUMULUS = OGCloudSpec(
        name = "cumulus", anchor = OGCloudSpec.ANCHOR_BOTTOM, envelope = 1f,
        color = "#FFFFFF", shadeColor = "#9AA6B5", layers = 3, billow = 0.9f, lumps = 3f,
        detail = 3, churn = 0.06f, seed = 3,
    )

    /** An edge-to-edge bank of low lumps, drifting slowly sideways. */
    val BANK = OGCloudSpec(
        name = "bank", anchor = OGCloudSpec.ANCHOR_BOTTOM, envelope = 0f,
        color = "#F4F6F9", shadeColor = "#A4AEBB", layers = 3, billow = 0.8f, lumps = 9f,
        detail = 3, churn = 0.05f, drift = 0.01f, seed = 7,
    )

    /** A dark canopy hanging from the top edge, darkest at its lowest pouches. */
    val STORM_CANOPY = OGCloudSpec(
        name = "storm-canopy", anchor = OGCloudSpec.ANCHOR_TOP, envelope = 0f,
        color = "#2B313B", shadeColor = "#5B6472", layers = 3, billow = 0.85f, lumps = 7f,
        detail = 3, churn = 0.1f, drift = 0.015f, seed = 13,
    )

    /** A low, smooth, pale bank, part see-through. */
    val FOG_BANK = OGCloudSpec(
        name = "fog-bank", anchor = OGCloudSpec.ANCHOR_BOTTOM, envelope = 0f,
        color = "#EEF1F5", shadeColor = "#C9D0D9", layers = 2, billow = 0.45f, lumps = 4f,
        detail = 2, churn = 0.03f, drift = 0.008f, opacity = 0.75f, seed = 21,
    )

    /** All built-in presets, keyed by lowercase name. */
    val presets: Map<String, OGCloudSpec> =
        listOf(CUMULUS, BANK, STORM_CANOPY, FOG_BANK).associateBy { it.name!! }
}
