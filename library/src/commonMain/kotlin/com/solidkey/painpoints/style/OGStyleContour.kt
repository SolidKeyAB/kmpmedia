package com.solidkey.painpoints.style

import com.solidkey.painpoints.shape.OGPoint

/**
 * One closed outline prepared for styling with [style] frame after frame: the per-frame half of
 * [OGStyle.apply] without its allocation.
 *
 * The leading time-independent steps ([OGStyle.staticPrefix]: subdivide / smooth / roughen / quantize
 * before the first moving boil or wave) run once, here. [update] then runs only the moving rest, into
 * two reusable float buffers, and exposes the result as [xs] / [ys] / [size]. The values are exactly
 * `style.apply(points, timeMs).outline` (a terminal `pixelate` is not part of the outline). A `null`
 * [style] passes [points] through unchanged.
 *
 * Not thread-safe: one instance belongs to one renderer (e.g. one glyph contour of a styled text).
 */
internal class OGStyleContour(private val style: OGStyle?, points: List<OGPoint>) {
    private val base: List<OGPoint> = style?.runSteps(points, 0, style.staticPrefix, 0L) ?: points
    private val baseXs = FloatArray(base.size) { base[it].x }
    private val baseYs = FloatArray(base.size) { base[it].y }
    private var ax = FloatArray(0)
    private var ay = FloatArray(0)
    private var bx = FloatArray(0)
    private var by = FloatArray(0)

    /** X of each styled vertex (valid up to [size]) after the last [update]. */
    var xs: FloatArray = baseXs
        private set

    /** Y of each styled vertex (valid up to [size]) after the last [update]. */
    var ys: FloatArray = baseYs
        private set

    /** Number of styled vertices after the last [update]. */
    var size: Int = base.size
        private set

    /** Style the outline at [timeMs] into [xs] / [ys] / [size]. A static style costs nothing here. */
    fun update(timeMs: Long) {
        var srcX = baseXs
        var srcY = baseYs
        var n = base.size
        if (style != null) {
            var toA = true // the buffer the next step writes; never the one it reads
            val steps = style.outlineSteps
            for (i in style.staticPrefix until steps.size) {
                val step = steps[i]
                // A count-changing op after a moving one (e.g. boil then smooth) runs through the list
                // form of the same op: identical values, one list for that op per frame.
                val listOut = when (step) {
                    is OGStyle.Step.Boil, is OGStyle.Step.Wave, is OGStyle.Step.Quantize -> null
                    else -> style.runStep(step, List(n) { OGPoint(srcX[it], srcY[it]) }, timeMs)
                }
                val outN = listOut?.size ?: n
                if (toA && ax.size < outN) { ax = FloatArray(outN); ay = FloatArray(outN) }
                if (!toA && bx.size < outN) { bx = FloatArray(outN); by = FloatArray(outN) }
                val outX = if (toA) ax else bx
                val outY = if (toA) ay else by
                val changed = when (step) {
                    is OGStyle.Step.Boil -> step.boil.displaceInto(srcX, srcY, n, outX, outY, timeMs)
                    is OGStyle.Step.Wave ->
                        waveInto(srcX, srcY, n, step.amplitude, step.waves, step.speed, timeMs, outX, outY)
                    is OGStyle.Step.Quantize -> quantizeInto(srcX, srcY, n, step.grid, outX, outY)
                    else -> {
                        for (k in 0 until outN) { outX[k] = listOut!![k].x; outY[k] = listOut[k].y }
                        true
                    }
                }
                if (changed) {
                    srcX = outX
                    srcY = outY
                    n = outN
                    toA = !toA
                }
            }
        }
        xs = srcX
        ys = srcY
        size = n
    }

    /** The styled outline after the last [update], as points (for tests and list consumers). */
    fun toPoints(): List<OGPoint> = List(size) { OGPoint(xs[it], ys[it]) }
}
