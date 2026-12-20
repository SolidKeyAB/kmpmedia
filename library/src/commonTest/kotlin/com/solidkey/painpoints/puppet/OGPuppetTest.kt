package com.solidkey.painpoints.puppet

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Covers the puppet codec ([OGPuppet]) and the pure, deterministic pose math ([OGPuppetRig]). */
class OGPuppetTest {

    private val sample = OGPuppetSpec(
        base = "chipmunk_body",
        aspect = 0.7f,
        grounded = true,
        parts = listOf(
            OGPuppetPart("chipmunk_arm_r", pivotX = 0.25f, pivotY = 0.48f, swingDeg = 4f, speed = 0.7f, phase = 2.6f),
            OGPuppetPart("chipmunk_head", pivotX = 0.56f, pivotY = 0.42f, swingDeg = 2f, head = true),
            OGPuppetPart("chipmunk_eye_l", pivotX = 0.73f, pivotY = 0.22f, gaze = 0.028f),
        ),
    )

    @Test
    fun codec_roundTrips() {
        val json = OGPuppet.encode(sample)
        val back = OGPuppet.decode(json)
        assertEquals(sample, back)
    }

    @Test
    fun decode_toleratesProseAndFences() {
        val wrapped = "sure! here it is:\n```json\n" + OGPuppet.encode(sample) + "\n```\n"
        assertEquals(sample, OGPuppet.decode(wrapped))
    }

    @Test
    fun decodeOrNull_isNullOnGarbage() {
        assertNull(OGPuppet.decodeOrNull("not json at all"))
    }

    @Test
    fun headPart_isTheOneFlaggedHead() {
        assertEquals("chipmunk_head", sample.headPart?.res)
        assertNull(sample.copy(parts = sample.parts.filter { !it.head }).headPart)
    }

    @Test
    fun effectiveLook_usesHostValueWhenGiven_elseIdleGlance() {
        assertEquals(0.5f, OGPuppetRig.effectiveLook(0.5f, 1.23f))
        assertEquals(1f, OGPuppetRig.effectiveLook(2f, 0f)) // clamped
        // null → a bounded idle glance within ±0.6
        assertTrue(abs(OGPuppetRig.effectiveLook(null, 3.3f)) <= 0.6001f)
    }

    @Test
    fun groundedFigure_neverFloats_andBendsTowardLook() {
        assertEquals(0f, OGPuppetRig.figureFloat(sample, 2f)) // grounded: no vertical hover
        // Bending more toward a hard-right look than at centre.
        val atCentre = OGPuppetRig.figureRotation(sample, 0f, 0f)
        val atRight = OGPuppetRig.figureRotation(sample, 0f, 1f)
        assertTrue(atRight > atCentre)
    }

    @Test
    fun flyingFigure_floatsAndStaysBounded() {
        val flyer = sample.copy(grounded = false, hoverAmp = 0.05f)
        var maxAbs = 0f
        var i = 0
        while (i < 400) { maxAbs = maxOf(maxAbs, abs(OGPuppetRig.figureFloat(flyer, i * 0.05f))); i++ }
        assertTrue(maxAbs > 0f && maxAbs <= 0.05001f)
    }

    @Test
    fun headTurns_butEyesOnlyGaze() {
        val head = sample.parts.first { it.head }
        val eye = sample.parts.first { it.gaze > 0f }
        // Head mirror-flips with the look sign; a plain part stays width 1.
        assertTrue(OGPuppetRig.partScaleX(sample, head, 1f) > 0f)
        assertTrue(OGPuppetRig.partScaleX(sample, head, -1f) < 0f)
        assertEquals(1f, OGPuppetRig.partScaleX(sample, eye, -1f))
        // A symmetric face (headMirror = false) never flips — it stays width 1 and only tilts.
        assertEquals(1f, OGPuppetRig.partScaleX(sample.copy(headMirror = false), head, -1f))
        // The eye slides toward the look; a hard-right look pushes it right by +gaze.
        assertEquals(eye.gaze, OGPuppetRig.partOffsetX(eye, 1f))
        assertEquals(0f, OGPuppetRig.partOffsetX(eye, 0f))
    }

    @Test
    fun partAngle_headAddsLookTurn_overDampedIdle() {
        val head = sample.parts.first { it.head }
        // At t=0 the idle term for the head is swingDeg*0.25*sin(phase=0)=0, so the angle is purely the look-turn.
        val a = OGPuppetRig.partAngle(sample, head, 0f, 1f)
        assertEquals(sample.lookTurnDeg, a, 1e-4f)
    }

    // ---- parenting ----

    private val w = 70f
    private val h = 100f

    /** The pre-parenting per-part formula (what OGPuppetView's graphicsLayer did): rotate + scale about the
     *  pivot (head: head centre), then translate by tuck + gaze. Pins that root parts look exactly the same. */
    private fun legacyMap(spec: OGPuppetSpec, part: OGPuppetPart, t: Float, look: Float, x: Float, y: Float): Pair<Float, Float> {
        val ox = (if (part.head) spec.headCenterX else part.pivotX) * w
        val oy = (if (part.head) spec.headCenterY else part.pivotY) * h
        val r = OGPuppetRig.partAngle(spec, part, t, look) * (PI / 180.0).toFloat()
        val sx = OGPuppetRig.partScaleX(spec, part, look)
        val px = (x - ox) * sx
        val py = y - oy
        return Pair(
            ox + px * cos(r) - py * sin(r) + OGPuppetRig.partOffsetX(part, look) * w,
            oy + px * sin(r) + py * cos(r) + OGPuppetRig.partOffsetY(part) * h,
        )
    }

    private fun assertNear(expected: Float, actual: Float) = assertEquals(expected, actual, 1e-3f)

    @Test
    fun worldTransforms_rootPartsMatchTheOldMotion() {
        val tucked = sample.copy(parts = sample.parts + OGPuppetPart("tail", pivotX = 0.1f, pivotY = 0.9f, swingDeg = 9f, tuckX = 0.02f, tuckY = -0.03f))
        for (t in listOf(0f, 0.7f, 3.1f)) for (look in listOf(-1f, -0.3f, 0f, 0.8f)) {
            val world = OGPuppetRig.worldTransforms(tucked, t, look, w, h)
            tucked.parts.forEachIndexed { i, part ->
                for ((x, y) in listOf(0f to 0f, 35f to 50f, 70f to 100f, 12f to 81f)) {
                    val (ex, ey) = legacyMap(tucked, part, t, look, x, y)
                    assertNear(ex, world[i].mapX(x, y)); assertNear(ey, world[i].mapY(x, y))
                }
            }
        }
    }

    private val family = OGPuppetSpec(
        base = "body",
        parts = listOf(
            OGPuppetPart("arm", pivotX = 0.3f, pivotY = 0.4f, swingDeg = 20f),
            OGPuppetPart("hand", pivotX = 0.3f, pivotY = 0.7f, swingDeg = 10f, phase = 1f, parent = "arm"),
            OGPuppetPart("head", head = true),
            OGPuppetPart("eye", pivotX = 0.6f, pivotY = 0.4f, gaze = 0.05f, parent = "head"),
        ),
        headCenterX = 0.5f, headCenterY = 0.3f,
    )

    @Test
    fun child_followsItsParent_thenAddsItsOwnSwing() {
        val t = 0.4f
        val world = OGPuppetRig.worldTransforms(family, t, 0f, w, h)
        val arm = world[0]; val hand = world[1]
        // The hand's joint sits on the arm, so it is carried exactly where the arm moves that point.
        assertNear(arm.mapX(0.3f * w, 0.7f * h), hand.mapX(0.3f * w, 0.7f * h))
        assertNear(arm.mapY(0.3f * w, 0.7f * h), hand.mapY(0.3f * w, 0.7f * h))
        // Away from its joint, the hand also turns by its own swing.
        val own = OGPuppetRig.partAngle(family, family.parts[1], t, 0f)
        assertTrue(abs(own) > 1f)
        val tip = 0.3f * w to 0.9f * h
        assertTrue(abs(arm.mapX(tip.first, tip.second) - hand.mapX(tip.first, tip.second)) > 0.1f)
    }

    @Test
    fun eyeOnMirroredHead_flipsWithTheHead_butGazesInScreenSpace() {
        val noGaze = family.copy(parts = family.parts.map { if (it.res == "eye") it.copy(gaze = 0f) else it })
        for (look in listOf(-1f, 1f)) {
            val world = OGPuppetRig.worldTransforms(family, 0f, look, w, h)
            val base = OGPuppetRig.worldTransforms(noGaze, 0f, look, w, h)
            val head = world[2]; val eye = world[3]
            // The eye is carried by the head (incl. its mirror flip) …
            assertNear(head.a, base[3].a); assertNear(head.mapX(42f, 40f), base[3].mapX(42f, 40f))
            // … and its gaze slide always points toward the look target on screen.
            assertNear(0.05f * look * w, eye.mapX(42f, 40f) - base[3].mapX(42f, 40f))
        }
        assertTrue(OGPuppetRig.worldTransforms(family, 0f, -1f, w, h)[3].a < 0f) // flipped with the head
    }

    @Test
    fun parent_listedAfterChild_stillResolves() {
        val reversed = family.copy(parts = family.parts.reversed())
        val a = OGPuppetRig.worldTransforms(family, 1.2f, 0.5f, w, h)
        val b = OGPuppetRig.worldTransforms(reversed, 1.2f, 0.5f, w, h).reversed()
        a.indices.forEach { i -> assertNear(a[i].tx, b[i].tx); assertNear(a[i].ty, b[i].ty); assertNear(a[i].a, b[i].a) }
    }

    @Test
    fun badParents_areRefused_withTheReason() {
        val unknown = assertFailsWith<IllegalArgumentException> {
            OGPuppetSpec("b", parts = listOf(OGPuppetPart("eye", parent = "hed")))
        }
        assertTrue("unknown parent 'hed'" in unknown.message!!)
        val loop = assertFailsWith<IllegalArgumentException> {
            OGPuppetSpec("b", parts = listOf(OGPuppetPart("a", parent = "b2"), OGPuppetPart("b2", parent = "a")))
        }
        assertTrue("loop" in loop.message!!)
        assertFailsWith<IllegalArgumentException> { OGPuppetSpec("b", parts = listOf(OGPuppetPart("a", parent = "a"))) }
        val ambiguous = assertFailsWith<IllegalArgumentException> {
            OGPuppetSpec("b", parts = listOf(OGPuppetPart("eye"), OGPuppetPart("eye"), OGPuppetPart("pupil", parent = "eye")))
        }
        assertTrue("2 parts share" in ambiguous.message!!)
        // Same sprite twice is fine while nothing hangs off it; decode refuses a broken pack.
        OGPuppetSpec("b", parts = listOf(OGPuppetPart("eye"), OGPuppetPart("eye")))
        assertNull(OGPuppet.decodeOrNull("""{"base":"b","parts":[{"res":"eye","parent":"nope"}]}"""))
    }

    @Test
    fun parent_roundTrips_andOldPacksDecodeWithoutOne() {
        assertEquals(family, OGPuppet.decode(OGPuppet.encode(family)))
        assertNull(OGPuppet.decode("""{"base":"b","parts":[{"res":"arm","swingDeg":4}]}""").parts.single().parent)
    }

    @Test
    fun toMatrix_mapsLikeTheAffine() {
        val m = (OGAffine.translate(5f, -3f) * OGAffine.rotate(30f) * OGAffine.scale(-0.9f, 1f))
        val p = m.toMatrix().map(Offset(7f, 11f))
        assertNear(m.mapX(7f, 11f), p.x); assertNear(m.mapY(7f, 11f), p.y)
    }
}
