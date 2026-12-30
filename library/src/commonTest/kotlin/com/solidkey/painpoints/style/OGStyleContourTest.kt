package com.solidkey.painpoints.style

import com.solidkey.painpoints.shape.OGPoint
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The allocation-free style path ([OGStyleContour], the buffer kernels, [OGStyle.sameFrameAt]) must give
 * exactly the values of the list pipeline, and the refactored list ops exactly the values of the
 * implementations they replaced (kept below as `legacy*`). Equality is exact (`OGPoint` data-class
 * equality, so even a sign-of-zero difference fails), never within a tolerance.
 */
class OGStyleContourTest {

    private val glyph = List(23) { i ->
        val a = i / 23f * 2f * PI.toFloat()
        val r = if (i % 3 == 0) 0.31f else 0.42f
        OGPoint(0.5f + r * kotlin.math.cos(a), 0.5f + r * sin(a))
    }
    private val diamond = listOf(OGPoint(0.5f, 0f), OGPoint(1f, 0.5f), OGPoint(0.5f, 1f), OGPoint(0f, 0.5f))
    private val times = listOf(0L, 1L, 16L, 124L, 125L, 333L, 1_000L, 4_321L, 98_765L)

    private fun style(ops: String) = OGStyles.decode("""{"ops":[$ops]}""")

    private val pipelines = listOf(
        "",
        """{"op":"roughen","amplitude":0.02,"detail":4}""",
        """{"op":"subdivide","detail":3},{"op":"boil","amplitude":0.03}""",
        """{"op":"roughen","amplitude":0.02,"detail":4},{"op":"boil","amplitude":0.012,"boilFps":7}""",
        """{"op":"smooth","strength":0.8},{"op":"boil","amplitude":0.02,"smooth":false,"boilFps":6}""",
        """{"op":"subdivide","detail":2},{"op":"wave","amplitude":0.03,"waves":2,"speed":1.5}""",
        """{"op":"boil","amplitude":0.03},{"op":"quantize","grid":12}""",
        """{"op":"wave","amplitude":0.02},{"op":"boil","amplitude":0.01,"smooth":false},{"op":"wave","amplitude":0.01,"speed":-2}""",
        // count-changing ops after a moving one take the list route inside the contour
        """{"op":"boil","amplitude":0.03},{"op":"subdivide","detail":2},{"op":"smooth","strength":0.5}""",
        """{"op":"wave","amplitude":0.02},{"op":"roughen","amplitude":0.01,"detail":2}""",
        // zero / negative motion is a no-op step, also after a moving step
        """{"op":"wave","amplitude":0.02},{"op":"boil","amplitude":0},{"op":"wave","amplitude":-0.1}""",
        // a terminal pixelate is not part of the outline
        """{"op":"boil","amplitude":0.03},{"op":"pixelate","resolution":8},{"op":"wave"}""",
    )

    @Test
    fun contour_matchesApplyOutlineExactly_forEveryPipelineAndTime() {
        for (ops in pipelines) {
            val s = style(ops)
            for (pts in listOf(glyph, diamond)) {
                val contour = OGStyleContour(s, pts)
                for (t in times) {
                    contour.update(t)
                    assertEquals(s.apply(pts, t).outline, contour.toPoints(), "ops=[$ops] t=$t")
                }
            }
        }
    }

    @Test
    fun contour_nullStylePassesPointsThrough() {
        val contour = OGStyleContour(null, glyph)
        contour.update(500L)
        assertEquals(glyph, contour.toPoints())
    }

    @Test
    fun staticPrefix_coversLeadingTimeIndependentSteps() {
        assertEquals(2, style("""{"op":"subdivide"},{"op":"roughen"},{"op":"boil"},{"op":"smooth"}""").staticPrefix)
        assertEquals(1, style("""{"op":"boil","amplitude":0},{"op":"wave"}""").staticPrefix)
        val static = style("""{"op":"roughen"},{"op":"wave","speed":0}""")
        assertEquals(static.outlineSteps.size, static.staticPrefix)
        assertFalse(static.isAnimated)
    }

    // ── sameFrameAt ─────────────────────────────────────────────────────────────────────────────

    @Test
    fun sameFrameAt_stutterBoilHoldsWithinABoilFrame_andTheOutputIsReallyEqual() {
        val s = style("""{"op":"roughen","amplitude":0.02},{"op":"boil","amplitude":0.03,"smooth":false,"boilFps":8}""")
        assertTrue(s.sameFrameAt(0L, 124L)) // 8fps: frame 0 spans 0..124 ms
        assertFalse(s.sameFrameAt(124L, 125L))
        for (t in 0L..1_000L step 7L) {
            val held = (t / 125L) * 125L
            assertTrue(s.sameFrameAt(held, t))
            assertEquals(s.apply(glyph, held).outline, s.apply(glyph, t).outline, "t=$t")
        }
    }

    @Test
    fun sameFrameAt_falseForSmoothBoilAndWave_trueForStatic() {
        assertFalse(style("""{"op":"boil","amplitude":0.03}""").sameFrameAt(10L, 11L))
        assertFalse(style("""{"op":"boil","amplitude":0.03,"smooth":false},{"op":"wave"}""").sameFrameAt(10L, 11L))
        assertTrue(style("""{"op":"roughen"},{"op":"pixelate","resolution":8},{"op":"wave"}""").sameFrameAt(0L, 9_999L))
        assertTrue(style("""{"op":"wave","amplitude":0.02}""").sameFrameAt(42L, 42L))
    }

    // ── refactored list ops vs the implementations they replaced ────────────────────────────────

    @Test
    fun displace_matchesLegacy() {
        for (boil in listOf(OGBoil(), OGBoil(0.05f, 11f, smooth = false, seed = 3), OGBoil(0.02f, 0.5f, seed = -7))) {
            for (t in times) assertEquals(legacyDisplace(boil, glyph, t), boil.displace(glyph, t), "$boil t=$t")
        }
    }

    @Test
    fun wave_matchesLegacy() {
        val degenerate = listOf(OGPoint(0f, 0f), OGPoint(0f, 0f), OGPoint(0f, 0f), OGPoint(1f, 1f))
        for (pts in listOf(glyph, diamond, degenerate)) for (t in times) {
            assertEquals(legacyWave(pts, 0.03f, 3, 1.3f, t), waveVertices(pts, 0.03f, 3, 1.3f, t), "t=$t")
        }
    }

    @Test
    fun quantize_matchesLegacy() {
        for (g in listOf(1, 7, 16, 32)) assertEquals(legacyQuantize(glyph, g), quantizeVertices(glyph, g))
    }

    // Verbatim copies of the pre-buffer implementations.

    private fun legacyDisplace(b: OGBoil, points: List<OGPoint>, timeMs: Long): List<OGPoint> {
        if (b.amplitude <= 0f || points.isEmpty()) return points
        val fps = b.boilFps.coerceAtLeast(0.001f)
        val pos = timeMs * fps.toDouble() / 1000.0
        val frame = floor(pos).toInt()
        val frac = (pos - frame).toFloat()
        val t = if (b.smooth) frac * frac * (3f - 2f * frac) else 0f
        fun noise(i: Int, frame: Int, axis: Int): Float {
            var h = i * 374761393 + frame * 668265263 + axis * 1013904223 + b.seed * 1274126177
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            return (h and 0xFFFF) / 32768f - 1f
        }
        fun lerp(a: Float, c: Float, t: Float) = a + (c - a) * t
        return points.mapIndexed { i, p ->
            val dx = lerp(noise(i, frame, 0), noise(i, frame + 1, 0), t)
            val dy = lerp(noise(i, frame, 1), noise(i, frame + 1, 1), t)
            OGPoint(p.x + dx * b.amplitude, p.y + dy * b.amplitude)
        }
    }

    private fun legacyWave(points: List<OGPoint>, amplitude: Float, waves: Int, speed: Float, timeMs: Long): List<OGPoint> {
        val n = points.size
        if (amplitude <= 0f || n < 3) return points
        val twoPi = (2.0 * PI).toFloat()
        val cyclesAround = waves.coerceAtLeast(1)
        val phase = (timeMs / 1000.0 * speed).toFloat() * twoPi
        return List(n) { i ->
            val prev = points[(i - 1 + n) % n]
            val next = points[(i + 1) % n]
            val tx = next.x - prev.x
            val ty = next.y - prev.y
            val len = sqrt(tx * tx + ty * ty)
            val p = points[i]
            if (len < 1e-6f) {
                p
            } else {
                val nx = ty / len
                val ny = -tx / len
                val offset = amplitude * sin(twoPi * cyclesAround * (i / n.toFloat()) + phase)
                OGPoint(p.x + nx * offset, p.y + ny * offset)
            }
        }
    }

    private fun legacyQuantize(points: List<OGPoint>, grid: Int): List<OGPoint> {
        if (grid < 1 || points.isEmpty()) return points
        val g = grid.toFloat()
        return points.map { OGPoint(round(it.x * g) / g, round(it.y * g) / g) }
    }
}
