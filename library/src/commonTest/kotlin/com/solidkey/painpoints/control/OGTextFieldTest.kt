package com.solidkey.painpoints.control

import androidx.compose.ui.graphics.Color
import com.solidkey.painpoints.ai.OGColorRoles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OGTextFieldTest {
    private val roles = OGColorRoles(
        "panel" to Color.White, "ink" to Color(0xFF463F57), "muted" to Color(0xFF938BA6), "accent" to Color(0xFF9B7BDB),
    )

    @Test
    fun presets_roundTripAsJson() {
        for ((name, spec) in OGTextFields.presets) assertEquals(spec, OGTextFields.decodeSpec(OGTextFields.encode(spec)), name)
        assertEquals(OGTextFieldSpec(), OGTextFields.decodeSpec("{}"))
        assertNull(OGTextFields.decodeSpecOrNull("nope"))
        assertTrue(OGTextFields.fieldPrompt("a parchment input").endsWith("Task: a parchment input"))
    }

    @Test
    fun promptExamples_decode() {
        val a = OGTextFields.decodeSpec("""{"cornerRadius":20,"wobble":0,"fontSize":15}""")
        assertEquals(20f, a.frame().cornerRadius)
        assertEquals(15f, a.fontSize)
        val b = OGTextFields.decodeSpec("""Here: {"fill":"#2B2340","rimColor":"#F4E9C8","textColor":"#F4E9C8","caretColor":"#FFD54F"}""")
        assertEquals("#FFD54F", b.caretColor)
        assertEquals("#2B2340", b.frame().fill)
    }

    @Test
    fun frame_isAlwaysATaillessPanel_andTakesTheFocusedRim() {
        val spec = OGTextFieldSpec(rimColor = "#111111", focusedRimColor = "#222222")
        assertNull(spec.frame().tail)
        assertEquals("#111111", spec.frame().rimColor)
        assertEquals("#222222", spec.frame(focused = true).rimColor)
        assertEquals("#111111", OGTextFieldSpec(rimColor = "#111111").frame(focused = true).rimColor)
    }

    @Test
    fun colours_defaultCaretToText_andSelectionToATranslucentCaret() {
        val c = OGTextFieldColors(OGTextFieldSpec(), OGColorRoles.None)
        assertEquals(Color(0xFF3B2A1A), c.text)
        assertEquals(c.text, c.caret)
        assertEquals(0.35f, c.selection.alpha, 1e-3f)
    }

    @Test
    fun rolesPreset_resolvesFromTheAppTheme_andUnknownRolesAreCaught() {
        val spec = OGTextFields.preset("roles")!!
        val c = OGTextFieldColors(spec, roles)
        assertEquals(Color(0xFF463F57), c.text)
        assertEquals(Color(0xFF938BA6), c.placeholder)
        assertEquals(Color(0xFF9B7BDB), c.caret)
        assertEquals(emptyList(), roles.unknownRoles(OGTextFields.encode(spec)))
        assertEquals(listOf("panel", "ink", "accent", "muted"), OGColorRoles.None.unknownRoles(OGTextFields.encode(spec)))
        assertFailsWith<IllegalArgumentException> { OGTextFieldColors(spec, OGColorRoles.None) }
    }
}
