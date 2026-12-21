package com.solidkey.painpoints.quality

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

/**
 * What one frame asks the GPU to do — the deterministic stand-in for "fps". Wall-clock timing on a
 * shared CI runner is noise (see `OGSceneScaleBench`), but these counts are exact for a given spec
 * and time, so a regression (an effect suddenly issuing twice the draws, or a new offscreen layer)
 * fails the build no matter how fast the machine is.
 */
data class OGFrameCost(
    /** Every primitive draw (rect, circle, path, image, points, …). */
    val draws: Int = 0,
    /** Of [draws], how many were `drawPath` — the costliest primitive to rasterize. */
    val paths: Int = 0,
    /** Offscreen layers (`saveLayer`) — each one is a full extra composite pass. */
    val layers: Int = 0,
    /** Clip operations. */
    val clips: Int = 0,
) {
    /** The per-field maximum, so a run over many frames reports its worst frame. */
    fun max(o: OGFrameCost) = OGFrameCost(
        maxOf(draws, o.draws), maxOf(paths, o.paths), maxOf(layers, o.layers), maxOf(clips, o.clips),
    )

    /** True when no field exceeds the [budget]. */
    fun within(budget: OGFrameCost) =
        draws <= budget.draws && paths <= budget.paths && layers <= budget.layers && clips <= budget.clips
}

/** A [Canvas] that records nothing but how many of each operation it was asked to do. */
private class CountingCanvas : Canvas {
    var draws = 0
    var paths = 0
    var layers = 0
    var clips = 0

    fun cost() = OGFrameCost(draws, paths, layers, clips)

    override fun save() {}
    override fun restore() {}
    override fun saveLayer(bounds: Rect, paint: Paint) { layers++ }
    override fun translate(dx: Float, dy: Float) {}
    override fun scale(sx: Float, sy: Float) {}
    override fun rotate(degrees: Float) {}
    override fun skew(sx: Float, sy: Float) {}
    override fun concat(matrix: Matrix) {}
    override fun clipRect(left: Float, top: Float, right: Float, bottom: Float, clipOp: ClipOp) { clips++ }
    override fun clipPath(path: Path, clipOp: ClipOp) { clips++ }
    override fun drawLine(p1: Offset, p2: Offset, paint: Paint) { draws++ }
    override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) { draws++ }
    override fun drawRoundRect(
        left: Float, top: Float, right: Float, bottom: Float, radiusX: Float, radiusY: Float, paint: Paint,
    ) { draws++ }
    override fun drawOval(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) { draws++ }
    override fun drawCircle(center: Offset, radius: Float, paint: Paint) { draws++ }
    override fun drawArc(
        left: Float, top: Float, right: Float, bottom: Float,
        startAngle: Float, sweepAngle: Float, useCenter: Boolean, paint: Paint,
    ) { draws++ }
    override fun drawPath(path: Path, paint: Paint) { draws++; paths++ }
    override fun drawImage(image: ImageBitmap, topLeftOffset: Offset, paint: Paint) { draws++ }
    override fun drawImageRect(
        image: ImageBitmap, srcOffset: IntOffset, srcSize: IntSize, dstOffset: IntOffset, dstSize: IntSize, paint: Paint,
    ) { draws++ }
    override fun drawPoints(pointMode: PointMode, points: List<Offset>, paint: Paint) { draws++ }
    override fun drawRawPoints(pointMode: PointMode, points: FloatArray, paint: Paint) { draws++ }
    override fun drawVertices(vertices: Vertices, blendMode: BlendMode, paint: Paint) { draws++ }
    override fun enableZ() {}
    override fun disableZ() {}
}

/** The size every effect is measured at — a phone-ish portrait view. */
val OG_COST_SIZE = Size(400f, 800f)

/** Count what [block] draws in one frame of [size]. */
fun measureFrame(size: Size = OG_COST_SIZE, block: DrawScope.() -> Unit): OGFrameCost {
    val canvas = CountingCanvas()
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, size, block)
    return canvas.cost()
}
