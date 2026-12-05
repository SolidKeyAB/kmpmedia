package com.solidkey.painpoints.shape

import kotlin.math.cos
import kotlin.math.sin

/**
 * A seeded procedural orb-web — biologically-inspired model (Zschokke & Vollrath 1995):
 * - Hub placed off-centre, biased downward (orb-weavers hang below their hub)
 * - Each spoke has a distinct length → irregular outer boundary, not a circle
 * - Capture rings follow per-spoke mesh-height jitter → no two rings are perfect circles
 * - 4 arc-sampled segments per inter-spoke span with parabolic inward bow
 *
 * Result segments are approximately within a unit circle centred at `(0,0)`.
 * Scale + translate via the `a.x * rx` / `a.y * ry` pattern to place on-screen.
 */
object OGSpiderWeb {

    /**
     * Generate a web for [seed]. [spokes] = radial lines (12 is natural, 5–20); [rings] =
     * capture-ring count (6 is natural, 3–12). Two different seeds produce structurally different
     * webs: distinct spoke lengths, hub positions, and per-ring mesh heights.
     */
    fun generate(seed: Int, spokes: Int = 12, rings: Int = 6): List<OGSnowflakeSegment> {
        val s = spokes.coerceIn(5, 20)
        val r = rings.coerceIn(3, 12)
        var rng = (seed * -1640531527) xor 0x9E3779B1.toInt()
        fun next(): Float {
            rng = rng xor (rng shl 13); rng = rng xor (rng ushr 17); rng = rng xor (rng shl 5)
            return ((rng ushr 8) and 0xFFFFFF) / 16_777_216f
        }

        // Hub offset — slightly below centre (orb-weavers build the hub below midpoint)
        val hubX = (next() - 0.5f) * 0.22f
        val hubY = (next() - 0.5f) * 0.12f - 0.08f

        // Spoke angles — evenly spaced with per-seed jitter
        val angles = FloatArray(s) { k ->
            k * (TWO_PI / s) + (next() - 0.5f) * (0.40f * TWO_PI / s)
        }

        // Spoke lengths — vary per spoke → irregular outer frame, not a circle
        val lengths = FloatArray(s) { 0.65f + next() * 0.28f }

        val hubR = 0.04f + next() * 0.03f

        // Free zone — dead area between hub and first capture ring
        val innerT = 0.12f + next() * 0.10f

        // Ring t-parameters — each ring's fractional position along the spokes
        var cumT = innerT
        val ringTs = FloatArray(r) {
            val step = ((1.0f - innerT) / r) * (0.55f + next() * 0.90f)
            cumT = (cumT + step).coerceAtMost(0.98f)
            cumT
        }

        // Pre-compute ring sample points with per-spoke mesh-height jitter.
        // Each spoke has a slightly different t for each ring → rings are irregular polygons.
        val rpx = Array(r) { FloatArray(s) }
        val rpy = Array(r) { FloatArray(s) }
        for (ri in 0 until r) {
            for (k in 0 until s) {
                val tj = (ringTs[ri] + (next() - 0.5f) * 0.028f).coerceIn(innerT, 0.97f)
                rpx[ri][k] = hubX + cos(angles[k]) * lengths[k] * tj
                rpy[ri][k] = hubY + sin(angles[k]) * lengths[k] * tj
            }
        }

        val out = ArrayList<OGSnowflakeSegment>(s * 2 + r * s * 4)

        // Spokes: hub edge → spoke tip
        for (k in 0 until s) {
            val a = angles[k]; val len = lengths[k]
            out += OGSnowflakeSegment(
                OGPoint(hubX + cos(a) * hubR, hubY + sin(a) * hubR),
                OGPoint(hubX + cos(a) * len,  hubY + sin(a) * len),
            )
        }

        // Hub ring
        for (k in 0 until s) {
            val a0 = angles[k]; val a1 = angles[(k + 1) % s]
            out += OGSnowflakeSegment(
                OGPoint(hubX + cos(a0) * hubR, hubY + sin(a0) * hubR),
                OGPoint(hubX + cos(a1) * hubR, hubY + sin(a1) * hubR),
            )
        }

        // Capture rings — 4 subdivided segments per inter-spoke span.
        // Bow pulls the mid-span slightly toward the hub (tension sag).
        for (ri in 0 until r) {
            val sagScale = 0.88f + next() * 0.10f   // 0.88–0.98 inward bow per ring
            for (k in 0 until s) {
                val k1 = (k + 1) % s
                val px0 = rpx[ri][k];  val py0 = rpy[ri][k]
                val px1 = rpx[ri][k1]; val py1 = rpy[ri][k1]
                var prevX = px0; var prevY = py0
                for (j in 1..4) {
                    val t  = j.toFloat() / 4f
                    val lx = px0 + (px1 - px0) * t
                    val ly = py0 + (py1 - py0) * t
                    // Parabolic bow toward hub: zero at endpoints, peaks at mid-span
                    val bowStr = 4f * t * (1f - t) * (1f - sagScale)
                    val nx = lx + (hubX - lx) * bowStr
                    val ny = ly + (hubY - ly) * bowStr
                    out += OGSnowflakeSegment(OGPoint(prevX, prevY), OGPoint(nx, ny))
                    prevX = nx; prevY = ny
                }
            }
        }

        return out
    }

    private const val TWO_PI = 6.2831855f
}

/**
 * A seeded procedural leaf vein skeleton — a deterministic `seed` → a unique branching leaf as plain
 * line segments. A central **midrib** runs top-to-bottom; [veins] alternating side veins branch off it
 * at seeded angles, each optionally sprouting [depth] levels of smaller sub-veins.
 *
 * Result segments fit a `1×2` bounding box centred at `(0,0)` (tip at `y = -1`, base at `y = +1`).
 * Scale and translate to fit your canvas.
 */
object OGLeafVeins {

    /**
     * Generate a leaf for [seed]. [veins] = side-vein pairs per side (1–8; default 4); [depth] =
     * sub-vein recursion (0–3; default 2). Result fits a `1×2` bounding box centred at `(0,0)`.
     */
    fun generate(seed: Int, veins: Int = 4, depth: Int = 2): List<OGSnowflakeSegment> {
        val v = veins.coerceIn(1, 8)
        val d = depth.coerceIn(0, 3)
        var rng = (seed * 1013904223) xor 0x6C62272E.toInt()
        fun next(): Float {
            rng = rng xor (rng shl 17); rng = rng xor (rng ushr 13); rng = rng xor (rng shl 5)
            return ((rng ushr 8) and 0xFFFFFF) / 16_777_216f
        }

        val out = ArrayList<OGSnowflakeSegment>()
        // Midrib from (0,-1) to (0,+1)
        out += OGSnowflakeSegment(OGPoint(0f, -1f), OGPoint(0f, 1f))

        // Side veins: v pairs, each at a seeded y position along the midrib
        // Top quarter and bottom quarter avoided — veins sit in the middle 60% of the midrib
        for (i in 0 until v) {
            val t = -0.6f + (i + 0.5f + (next() - 0.5f) * 0.4f) / v * 1.2f  // y along midrib [-0.6..0.6]
            val baseLen = (0.3f + next() * 0.3f) * (1f - t * t)                // shorter near tip/base
            val angle = (38f + next() * 28f) * DEG                             // 38°..66° from midrib

            // Right vein
            growVein(out, 0f, t, angle, baseLen, d, true) { next() }
            // Left vein (mirror X)
            growVein(out, 0f, t, angle, baseLen, d, false) { next() }
        }

        return out
    }

    private fun growVein(
        out: MutableList<OGSnowflakeSegment>,
        bx: Float, by: Float, angle: Float, len: Float, depth: Int, right: Boolean,
        next: () -> Float,
    ) {
        val sign = if (right) 1f else -1f
        val tx = bx + sign * cos(angle) * len
        val ty = by - sin(angle) * len           // tip goes upward (y decreases)
        out += OGSnowflakeSegment(OGPoint(bx, by), OGPoint(tx, ty))
        if (depth <= 0) return
        val subLen = len * (0.4f + next() * 0.2f)
        val subAngle = angle + (8f + next() * 15f) * DEG  // child fans out a bit more
        growVein(out, tx, ty, subAngle, subLen, depth - 1, right, next)
        if (depth >= 2) {
            val subAngle2 = angle - (5f + next() * 10f) * DEG
            growVein(out, tx, ty, subAngle2, subLen * 0.7f, depth - 2, right, next)
        }
    }

    private const val DEG = 0.017453292f
}
