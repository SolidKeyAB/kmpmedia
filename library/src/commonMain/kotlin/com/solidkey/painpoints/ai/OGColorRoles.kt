package com.solidkey.painpoints.ai

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * **Theme roles** for JSON skins. A colour string in a skin (`OGControlSpec`, `OGSliderSpec`,
 * `OGBalloonSpec`) can name a role such as `"@ink"` or `"@panel"` instead of a hex value. The app
 * supplies the role colours from its own theme, so one skin, written by hand or by a model, follows
 * every theme the app has, including themes switched at runtime.
 *
 * Provide the roles once near the root and every skinned composable below picks them up:
 * ```
 * CompositionLocalProvider(LocalOGColorRoles provides OGColorRoles(
 *     "panel" to theme.panel, "ink" to theme.onPanel, "accent" to theme.accent,
 * )) { App() }
 * ```
 * Role names are case-insensitive and written without the `@`. An unknown role is an error:
 * [color] throws, so a skin never silently draws the wrong colour. Check model-authored JSON with
 * [unknownRoles] before using it, and add [promptHint] to the skin prompt so the model knows the roles.
 * Plain colour strings (`#RRGGBB`, `rgb()`, names) parse exactly as before.
 */
@Immutable
class OGColorRoles(colors: Map<String, Color>) {
    constructor(vararg roles: Pair<String, Color>) : this(roles.toMap())

    /** The roles by lower-case name. */
    val colors: Map<String, Color> = colors.mapKeys { it.key.trim().removePrefix("@").lowercase() }

    /**
     * Resolves a skin colour string: `"@role"` is looked up in [colors] (throwing
     * [IllegalArgumentException] if there is no such role), anything else parses as an SVG colour
     * exactly like the rest of the library (an unparseable colour is transparent; `null` only for a
     * colour with no solid value, such as a gradient `url(...)`).
     */
    fun color(value: String): Color? {
        val name = roleName(value) ?: return value.toSpecColor()
        return colors[name]
            ?: throw IllegalArgumentException("Unknown colour role \"@$name\". Known roles: ${known()}.")
    }

    /** [fill] with every `"@role"` stop replaced by its colour, so the usual brush code can draw it. */
    fun resolve(fill: OGFillSpec): OGFillSpec =
        if (fill.stops.none { roleName(it.color) != null }) fill
        else fill.copy(stops = fill.stops.map { s -> roleName(s.color)?.let { s.copy(color = color(s.color)!!.toHexString()) } ?: s })

    /**
     * The `"@role"` names used anywhere in skin JSON [text] that are not in [colors], in order of first
     * use. Empty means the skin is safe to draw with these roles. Throws like `Json.parseToJsonElement`
     * when [text] is not JSON.
     */
    fun unknownRoles(text: String): List<String> {
        val found = LinkedHashSet<String>()
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> e.values.forEach(::walk)
                is JsonArray -> e.forEach(::walk)
                is JsonPrimitive -> if (e.isString) roleName(e.content)?.let { if (it !in colors) found += it }
            }
        }
        walk(Json.parseToJsonElement(text))
        return found.toList()
    }

    /**
     * One line naming the roles for a model. Add it to the instruction of any skin prompt:
     * `OGSliders.sliderPrompt("a calm volume slider. " + roles.promptHint())`. Empty when there are no roles.
     */
    fun promptHint(): String =
        if (colors.isEmpty()) ""
        else "Prefer theme roles over hex for colours so the skin follows the app's theme. " +
            "A colour may be one of: ${colors.keys.joinToString { "\"@$it\"" }}. Use no other @ names."

    private fun known() = if (colors.isEmpty()) "none" else colors.keys.joinToString { "@$it" }

    override fun equals(other: Any?): Boolean = other is OGColorRoles && other.colors == colors
    override fun hashCode(): Int = colors.hashCode()
    override fun toString(): String = "OGColorRoles(${known()})"

    companion object {
        /** No roles: plain colours work, any `"@role"` is an error. */
        val None: OGColorRoles = OGColorRoles(emptyMap())

        private fun roleName(value: String): String? {
            val v = value.trim()
            return if (v.startsWith("@")) v.substring(1).lowercase() else null
        }
    }
}

/** The [OGColorRoles] the skinned composables resolve `"@role"` colours against. Default: [OGColorRoles.None]. */
val LocalOGColorRoles = staticCompositionLocalOf { OGColorRoles.None }
