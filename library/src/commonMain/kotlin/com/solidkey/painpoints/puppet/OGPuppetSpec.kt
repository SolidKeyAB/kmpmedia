package com.solidkey.painpoints.puppet

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The **data-defined cut-out puppet**: a hand-drawn figure cut into transparent part-layers (a still
 * **base** plus jointed **movers**) and reassembled as a live raster puppet — each mover rotating about
 * the joint it was pinned at, breathing, leaning and *watching* a look target. It is the raster sibling
 * of the library's generative data packs ([com.solidkey.painpoints.particle.OGParticleSpec] particles,
 * [com.solidkey.painpoints.shape.OGParametricSpec] shapes): a designer (or the Layer Cutter tool) authors
 * a `.puppet` pack of joints + motion, and the lib brings it to life — no per-app rigging code.
 *
 * Decode/encode + a ready-made preset live on [OGPuppet]; drop it on screen with
 * [com.solidkey.painpoints.puppet.OGPuppetView]. The pure transform math ([OGPuppetRig]) is split out so it
 * is deterministic and testable without Compose (same `tSec` + `look` → same pose on Android and iOS).
 *
 * **Coordinates.** Every part sprite shares the base's frame (each cut part baked/placed on the same canvas,
 * so a mover needs only its joint). [OGPuppetPart.pivotX]/[OGPuppetPart.pivotY] are the joint as a `0..1`
 * fraction of that frame; [OGPuppetPart.tuckX]/[tuckY] and [OGPuppetPart.gaze] are fractions of the frame
 * width/height. A **look** value is `-1..1` horizontally (−1 = hard left, +1 = hard right, 0 = centre).
 *
 * **Parenting.** A part may name a [OGPuppetPart.parent] (another part's [OGPuppetPart.res]): it then moves
 * with that parent — the parent's swing, head turn and mirror carry it — and adds its own motion on top (forward
 * kinematics, see [OGPuppetRig.worldTransforms]). Pivots stay in the shared frame, and drawing order stays the
 * list order, so a child can draw over or under its parent. A spec whose parent links name no part, name a
 * sprite used by more than one part, or loop back on themselves is rejected when built (and so when decoded).
 */
@kotlinx.serialization.Serializable
data class OGPuppetPart(
    /** Resource name of this part's transparent sprite (resolved by the platform image loader). */
    val res: String,
    /** The joint this mover rotates about, as a `0..1` fraction of the shared frame. */
    val pivotX: Float = 0.5f,
    val pivotY: Float = 0.5f,
    /** Idle rotation amplitude (degrees) about the pivot — a faint life-swing (`0` = still). */
    val swingDeg: Float = 0f,
    /** Idle swing rate + phase, so sibling parts don't move in lockstep. */
    val speed: Float = 1f,
    val phase: Float = 0f,
    /** A static offset of this part within the frame (fraction of width/height). */
    val tuckX: Float = 0f,
    val tuckY: Float = 0f,
    /** This part WATCHES the look target: it slides toward it by `gaze·look` (fraction of width) — e.g. coal
     *  eyes/a mouth with no head to turn. */
    val gaze: Float = 0f,
    /** This part is the HEAD: it turns toward the look target (a tilt + a mirror-flip in place about
     *  [OGPuppetSpec.headCenterX]/[headCenterY]) instead of a plain idle swing. At most one part should set this. */
    val head: Boolean = false,
    /** The [res] of the part this one is attached to (`null` = attached to the base). The part follows its
     *  parent's motion and adds its own; its [gaze] slide stays in screen space, so eyes on a mirrored head
     *  still look toward the target. */
    val parent: String? = null,
)

/**
 * A whole cut-out puppet: the still [base] sprite plus its [parts] (movers, back→front), the frame [aspect],
 * and the feel of its idle life. [grounded] = it stands/sits on a surface (bends gently about its feet,
 * never lifts); otherwise it hovers in place (a slow vertical float + airborne tilt), like a flying figure.
 */
@kotlinx.serialization.Serializable
data class OGPuppetSpec(
    val base: String,
    val parts: List<OGPuppetPart> = emptyList(),
    /** The base frame's width / height. */
    val aspect: Float = 1f,
    val grounded: Boolean = false,
    /** Breathing: a gentle whole-figure scale pulse. */
    val breatheAmp: Float = 0.02f,
    val breatheSpeed: Float = 0.5f,
    /** Whole-figure horizontal lean toward the look target (fraction of width). */
    val leanAmp: Float = 0.06f,
    /** Head-turn tilt toward the look target (degrees), for a part with [OGPuppetPart.head]. */
    val lookTurnDeg: Float = 12f,
    /** The head's own centre (frame fraction) — a head mirror-flips about this to turn in place. */
    val headCenterX: Float = 0.5f,
    val headCenterY: Float = 0.5f,
    /** Whether a head part mirror-FLIPS to turn (a profile/one-sided face reads as turning when flipped).
     *  `false` for a symmetric forward face (e.g. a bee) — it just tilts toward the look, no flip. */
    val headMirror: Boolean = true,
    /** Invert the head's look DIRECTION (both the turn-tilt and the mirror). The right sign depends on which
     *  way the drawn head faces; set `true` if the head turns AWAY from the look target instead of toward it. */
    val headLookInvert: Boolean = false,
    /** Grounded idle bend amplitude (degrees) + how much MORE it leans toward the look target. */
    val bendDeg: Float = 4f,
    val bendLookDeg: Float = 5f,
    /** Flying hover: vertical float (fraction of height) + airborne tilt sway (degrees). */
    val hoverAmp: Float = 0.05f,
    val tiltDeg: Float = 1.5f,
    val name: String? = null,
) {
    init {
        val problems = parentProblems(parts)
        require(problems.isEmpty()) { "Invalid puppet '${name ?: base}': " + problems.joinToString("; ") }
    }

    /** The head part, if any (the one that turns toward the look target). */
    val headPart: OGPuppetPart? get() = parts.firstOrNull { it.head }
}

/** Every broken parent link in [parts]: an unknown or ambiguous parent name, or a loop. Empty = valid. */
private fun parentProblems(parts: List<OGPuppetPart>): List<String> {
    val byRes = parts.groupBy { it.res }
    val problems = mutableListOf<String>()
    parts.forEach { part ->
        val parent = part.parent ?: return@forEach
        val matches = byRes[parent].orEmpty()
        when {
            matches.isEmpty() -> problems += "part '${part.res}' names unknown parent '$parent'"
            matches.size > 1 -> problems += "part '${part.res}' names parent '$parent', which ${matches.size} parts share"
        }
    }
    if (problems.isNotEmpty()) return problems
    parts.forEach { part ->
        val seen = mutableSetOf(part.res)
        var p = part.parent
        while (p != null) {
            if (!seen.add(p)) { problems += "part '${part.res}' is in a parent loop"; break }
            p = byRes.getValue(p).single().parent
        }
    }
    return problems
}

/**
 * A 2D affine transform `x' = a·x + c·y + tx`, `y' = b·x + d·y + ty` (screen axes, y down). The rig's
 * per-part result: [OGPuppetRig.worldTransforms] composes parents with [times].
 */
data class OGAffine(
    val a: Float = 1f, val b: Float = 0f,
    val c: Float = 0f, val d: Float = 1f,
    val tx: Float = 0f, val ty: Float = 0f,
) {
    /** `this · other`: apply [other] first, then this. */
    operator fun times(o: OGAffine) = OGAffine(
        a = a * o.a + c * o.b, b = b * o.a + d * o.b,
        c = a * o.c + c * o.d, d = b * o.c + d * o.d,
        tx = a * o.tx + c * o.ty + tx, ty = b * o.tx + d * o.ty + ty,
    )

    fun mapX(x: Float, y: Float) = a * x + c * y + tx
    fun mapY(x: Float, y: Float) = b * x + d * y + ty

    companion object {
        val Identity = OGAffine()
        fun translate(x: Float, y: Float) = OGAffine(tx = x, ty = y)
        fun scale(sx: Float, sy: Float) = OGAffine(a = sx, d = sy)
        /** Rotation by [deg] degrees — clockwise on screen, like Compose's `rotationZ`. */
        fun rotate(deg: Float): OGAffine {
            val r = deg * (PI / 180.0).toFloat()
            val cs = cos(r); val sn = sin(r)
            return OGAffine(a = cs, b = sn, c = -sn, d = cs)
        }
    }
}

/**
 * A transient whole-figure pose laid **on top** of the idle life — the host app folds its own game beats
 * (a score pop, a tap-spotlight, an emotional reaction) into one of these. Identity = [Idle].
 * [dy] is a fraction of height, [scale] a multiplier, [rot] degrees.
 */
data class OGPuppetPose(val dy: Float = 0f, val scale: Float = 1f, val rot: Float = 0f) {
    companion object { val Idle = OGPuppetPose() }
}

/**
 * The puppet's pure, deterministic pose math — no Compose, no platform. Given a clock [tSec] and a look
 * target, it yields the whole-figure transform and each part's local transform. [OGPuppetView] renders
 * these; tests pin them. Same inputs → identical output on every platform.
 */
object OGPuppetRig {
    private const val TAU = (2.0 * PI).toFloat()

    /** The resolved look `-1..1`: the host's [look] when it is watching something, else a slow idle glance. */
    fun effectiveLook(look: Float?, tSec: Float): Float =
        look?.coerceIn(-1f, 1f) ?: (sin(tSec * 0.7f) * 0.6f)

    /** Whole-figure vertical offset (fraction of height): a hover float for a flying figure, `0` if grounded. */
    fun figureFloat(spec: OGPuppetSpec, tSec: Float): Float =
        if (spec.grounded) 0f else sin(tSec * 2.5f) * spec.hoverAmp

    /** Whole-figure breathing scale multiplier. */
    fun figureBreathe(spec: OGPuppetSpec, tSec: Float): Float =
        1f + sin(TAU * spec.breatheSpeed * tSec) * spec.breatheAmp

    /** Whole-figure horizontal lean (fraction of width) toward the look target. */
    fun figureLean(spec: OGPuppetSpec, look: Float): Float = look * spec.leanAmp

    /** Whole-figure rotation (degrees): a grounded side-to-side bend about the feet, or an airborne tilt. */
    fun figureRotation(spec: OGPuppetSpec, tSec: Float, look: Float): Float =
        if (spec.grounded) sin(tSec * 1.05f) * spec.bendDeg + look * spec.bendLookDeg
        else sin(tSec * 1.3f) * spec.tiltDeg

    /** The look as the head sees it — inverted when [OGPuppetSpec.headLookInvert] is set (the drawn head faces
     *  the other way), so "toward the move" means the same direction for the tilt and the mirror. */
    private fun headLook(spec: OGPuppetSpec, look: Float): Float = if (spec.headLookInvert) -look else look

    /** A mover's local rotation (degrees) about its pivot: a head adds a damped look-turn, others idle-swing. */
    fun partAngle(spec: OGPuppetSpec, part: OGPuppetPart, tSec: Float, look: Float): Float {
        val idle = part.swingDeg * sin(2.2f * part.speed * tSec + part.phase)
        return if (part.head) idle * 0.25f + headLook(spec, look) * spec.lookTurnDeg else idle
    }

    /** A head mirror-flips toward the look direction to read as turning in place (kept near full width so the
     *  flip never looks squished) — only when [OGPuppetSpec.headMirror] is set (a one-sided face). A symmetric
     *  face (headMirror = false) and every non-head part stay at width 1. */
    fun partScaleX(spec: OGPuppetSpec, part: OGPuppetPart, look: Float): Float {
        if (!(part.head && spec.headMirror)) return 1f
        val l = headLook(spec, look)
        return (if (l >= 0f) 1f else -1f) * (0.9f + 0.1f * abs(l))
    }

    /** A mover's horizontal offset (fraction of width): its static tuck plus a gaze slide toward the look. */
    fun partOffsetX(part: OGPuppetPart, look: Float): Float = part.tuckX + part.gaze * look

    /** A mover's vertical offset (fraction of height): its static tuck. */
    fun partOffsetY(part: OGPuppetPart): Float = part.tuckY

    /**
     * Each part's transform inside a [width]×[height] frame (any units, e.g. pixels), in list order: the
     * parent's transform (if any), then the part's own tuck, swing / head turn and mirror about its pivot,
     * then its [OGPuppetPart.gaze] slide in screen space. A part with no parent gets exactly the motion it
     * had before parenting existed. The whole-figure breathe / lean / bend sit outside this, on the frame.
     */
    fun worldTransforms(spec: OGPuppetSpec, tSec: Float, look: Float, width: Float, height: Float): List<OGAffine> {
        val index = spec.parts.withIndex().associate { (i, p) -> p.res to i }
        val world = arrayOfNulls<OGAffine>(spec.parts.size)
        fun resolve(i: Int): OGAffine = world[i] ?: run {
            val part = spec.parts[i]
            val ox = (if (part.head) spec.headCenterX else part.pivotX) * width
            val oy = (if (part.head) spec.headCenterY else part.pivotY) * height
            val local = OGAffine.translate(part.tuckX * width + ox, part.tuckY * height + oy) *
                OGAffine.rotate(partAngle(spec, part, tSec, look)) *
                OGAffine.scale(partScaleX(spec, part, look), 1f) *
                OGAffine.translate(-ox, -oy)
            val parentWorld = part.parent?.let { resolve(index.getValue(it)) } ?: OGAffine.Identity
            (OGAffine.translate(part.gaze * look * width, 0f) * parentWorld * local).also { world[i] = it }
        }
        return spec.parts.indices.map(::resolve)
    }
}
