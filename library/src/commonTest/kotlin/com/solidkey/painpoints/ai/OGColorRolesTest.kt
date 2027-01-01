package com.solidkey.painpoints.ai

import androidx.compose.ui.graphics.Color
import com.solidkey.painpoints.control.OGSliders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OGColorRolesTest {

    private val ink = Color(0xFF463F57)
    private val panel = Color(0xFFFFFFFF)
    private val roles = OGColorRoles("Ink" to ink, "@panel" to panel)

    @Test
    fun role_resolvesCaseInsensitively_andPlainColoursParseAsBefore() {
        assertEquals(ink, roles.color("@ink"))
        assertEquals(ink, roles.color(" @INK "))
        assertEquals(panel, roles.color("@panel"))
        assertEquals(Color(0xFF3B2A1A), roles.color("#3B2A1A"))
        assertEquals(Color.Transparent, roles.color("not-a-colour"))
    }

    @Test
    fun unknownRole_isAnError_namingTheRoleAndTheKnownOnes() {
        val e = assertFailsWith<IllegalArgumentException> { roles.color("@accent") }
        assertTrue(e.message!!.contains("@accent"))
        assertTrue(e.message!!.contains("@ink"))
        assertFailsWith<IllegalArgumentException> { OGColorRoles.None.color("@ink") }
    }

    @Test
    fun fillStops_resolveRoles_andAFillWithoutRolesIsReturnedAsIs() {
        val plain = OGFillSpec(stops = listOf(OGStopSpec(0f, "#000000"), OGStopSpec(1f, "#FFFFFF")))
        assertSame(plain, roles.resolve(plain))
        val themed = roles.resolve(OGFillSpec(stops = listOf(OGStopSpec(0f, "@ink"), OGStopSpec(1f, "#FFFFFF"))))
        assertEquals(ink, themed.stops[0].color.toSpecColor())
        assertEquals("#FFFFFF", themed.stops[1].color)
    }

    @Test
    fun unknownRoles_listsEveryUnknownNameInAnySkinJson_once() {
        val json = """{"track":{"color":"@panel","fillColor":"@accent"},"thumb":{"color":"@accent"},
            "ink":{"color":"@ink"},"fill":{"stops":[[0,"@glow"],[1,"#FFF"]]}}"""
        assertEquals(listOf("accent", "glow"), roles.unknownRoles(json))
        assertEquals(emptyList(), roles.unknownRoles("""{"ink":{"color":"@ink"}}"""))
    }

    @Test
    fun promptHint_namesTheRoles_andIsEmptyWithoutRoles() {
        val prompt = OGSliders.sliderPrompt("a calm slider. " + roles.promptHint())
        assertTrue(prompt.contains("\"@ink\"") && prompt.contains("\"@panel\""))
        assertEquals("", OGColorRoles.None.promptHint())
    }

    @Test
    fun equality_isByColours_soCompositionKeysStayStable() {
        assertEquals(OGColorRoles("ink" to ink), OGColorRoles(mapOf("@INK" to ink)))
    }
}
