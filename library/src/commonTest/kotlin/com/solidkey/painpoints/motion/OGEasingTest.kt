package com.solidkey.painpoints.motion

import com.solidkey.painpoints.compositor.OGKeyframe
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OGEasingTest {

    @Test
    fun cubicBezierMatchesCssReferenceValues() {
        val linearBezier = OGEasing.cubicBezier(0f, 0f, 1f, 1f)
        for (i in 0..10) assertEquals(i / 10f, linearBezier.ease(i / 10f), 1e-4f)
        // CSS `ease` = cubic-bezier(.25,.1,.25,1); at x=0.5 it is ~0.8024 (WebKit UnitBezier reference).
        assertEquals(0.8024f, OGEasing.parse("ease").ease(0.5f), 1e-3f)
        val material = OGEasing.cubicBezier(0.4f, 0f, 0.2f, 1f)
        assertEquals(0f, material.ease(0f))
        assertEquals(1f, material.ease(1f))
        var prev = 0f
        for (i in 1..100) {
            val v = material.ease(i / 100f)
            assertTrue(v >= prev - 1e-5f, "monotonic at ${i / 100f}")
            prev = v
        }
        assertTrue(OGEasing.cubicBezier(0.3f, 1.6f, 0.6f, 1f).ease(0.6f) > 1f, "y beyond 1 overshoots")
    }

    @Test
    fun stepsHoldThenJump() {
        val end = OGEasing.steps(4)
        assertEquals(0f, end.ease(0f))
        assertEquals(0f, end.ease(0.24f))
        assertEquals(0.25f, end.ease(0.25f))
        assertEquals(0.75f, end.ease(0.99f))
        assertEquals(1f, end.ease(1f))
        val start = OGEasing.steps(4, jumpStart = true)
        assertEquals(0.25f, start.ease(0f))
        assertEquals(1f, start.ease(0.8f))
        assertEquals(1f, start.ease(1f))
    }

    @Test
    fun linearInterpolatesEvenlySpacedPoints() {
        val bounce = OGEasing.linear(0f, 1.2f, 0.9f, 1f)
        assertEquals(0f, bounce.ease(0f))
        assertEquals(1.2f, bounce.ease(1f / 3f), 1e-5f)
        assertEquals(1.05f, bounce.ease(0.5f), 1e-5f)
        assertEquals(1f, bounce.ease(1f))
    }

    @Test
    fun customCurveRunsOnClampedInput() {
        val sq = OGEasing.of { it * it }
        assertEquals(0.25f, sq.ease(0.5f))
        assertEquals(1f, sq.ease(3f))
    }

    @Test
    fun parseReadsNamesLenientlyAndCurvesBySyntax() {
        assertSame(OGEasing.EASE_OUT, OGEasing.parse(" ease-out "))
        assertSame(OGEasing.ANTICIPATE_OVERSHOOT, OGEasing.parse("anticipate_overshoot"))
        assertEquals(OGEasing.cubicBezier(0.4f, 0f, 0.2f, 1f), OGEasing.parse("cubic-bezier(0.4, 0, 0.2, 1)"))
        assertEquals(OGEasing.steps(3, jumpStart = true), OGEasing.parse("steps(3, start)"))
        assertEquals(OGEasing.steps(1), OGEasing.parse("step-end"))
        assertEquals(OGEasing.linear(0f, 1.1f, 1f), OGEasing.parse("linear(0,1.1,1)"))
        assertNotEquals(OGEasing.linear(0f, 1f), OGEasing.linear(0f, 0.5f))
    }

    @Test
    fun parseRejectsUnknownAndMalformedInput() {
        for (bad in listOf("bouncy", "", "cubic-bezier(1.5,0,0.2,1)", "cubic-bezier(0.4,0,0.2)", "steps(0)",
            "steps(2.5)", "steps(2,middle)", "linear(1)", "linear(0,x)", "wobble(1)", "steps(4")) {
            assertFailsWith<IllegalArgumentException>(bad) { OGEasing.parse(bad) }
        }
    }

    @Test
    fun textFormRoundTripsForEveryEncodableCurve() {
        val curves = OGEasing.entries + listOf(
            OGEasing.cubicBezier(0.4f, 0f, 0.2f, 1f),
            OGEasing.cubicBezier(0.3f, 1.6f, 0.6f, 1f),
            OGEasing.steps(4),
            OGEasing.steps(2, jumpStart = true),
            OGEasing.linear(0f, 1.25f, 0.9f, 1f),
        )
        for (c in curves) assertEquals(c, OGEasing.parse(c.toString()), "round trip of $c")
    }

    @Test
    fun keyframeJsonKeepsOldWireFormAndAcceptsCustomCurves() {
        // Named curves encode exactly as the old enum did.
        assertEquals(
            """{"timeMs":0,"value":1.0,"easing":"EASE_OUT"}""",
            Json.encodeToString(OGKeyframe.serializer(), OGKeyframe(0, 1f, OGEasing.EASE_OUT)),
        )
        val kf = Json.decodeFromString(OGKeyframe.serializer(), """{"timeMs":0,"value":1,"easing":"cubic-bezier(0.4,0,0.2,1)"}""")
        assertEquals(OGEasing.cubicBezier(0.4f, 0f, 0.2f, 1f), kf.easing)
        val back = Json.decodeFromString(OGKeyframe.serializer(), Json.encodeToString(OGKeyframe.serializer(), kf))
        assertEquals(kf, back)
    }

    @Test
    fun keyframeJsonRejectsUnknownEasing() {
        assertFailsWith<SerializationException> {
            Json.decodeFromString(OGKeyframe.serializer(), """{"timeMs":0,"value":1,"easing":"bouncy"}""")
        }
    }

    @Test
    fun customCurveCannotBeEncoded() {
        assertFailsWith<SerializationException> {
            Json.encodeToString(OGKeyframe.serializer(), OGKeyframe(0, 1f, OGEasing.of { it }))
        }
    }

    @Test
    fun stringSpecsAcceptCurvesAndRejectUnknownNamesAtDecode() {
        assertEquals(OGEasing.steps(4), OGDynamics.decodeSpec("""{"easing":"steps(4)"}""").easingMode())
        assertEquals(0.25f, OGMotions.decodeStaggerSpec("""{"stagger":0,"easing":"steps(4)"}""").progressFor(0, 3, 0.3f))
        assertFailsWith<IllegalArgumentException> { OGDynamics.decodeSpec("""{"easing":"bouncy"}""") }
        assertFailsWith<IllegalArgumentException> { OGStaggerSpec(easing = "bouncy") }
    }
}
