package com.solidkey.painpoints.stage

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import com.solidkey.painpoints.ai.OGFillSpec
import com.solidkey.painpoints.ai.OGPlacedShapeSpec
import com.solidkey.painpoints.ai.OGPointSpec
import com.solidkey.painpoints.ai.OGTextureMark
import com.solidkey.painpoints.ai.drawOGGlowPasses
import com.solidkey.painpoints.ai.drawOGTextureMarks
import com.solidkey.painpoints.ai.strokeWeight
import com.solidkey.painpoints.ai.textureTint
import com.solidkey.painpoints.ai.toSpecColor

/**
 * Everything about one scene region's paint that depends on neither time nor size: the parsed fill
 * colour, the sanitized gradient, the glow tint + passes and the texture's stroke field. Resolved once
 * per region (motion only moves a region's points and opacity, so it stays valid for a live scene too)
 * instead of re-parsing hex colours, re-sanitizing gradients and re-running the texture noise per frame.
 */
internal class OGSceneRegionPaint(s: OGPlacedShapeSpec) {
    val gradient: OGFillSpec? = s.gradient?.sanitized()?.takeIf { it.isRenderable }
    val fill: Color = s.fill?.toSpecColor() ?: Color.Transparent
    val glowTint: Color = s.glow?.color?.toSpecColor() ?: Color.White
    val glowPasses: List<Pair<Float, Float>> = s.glow?.glowPasses().orEmpty()
    val textureMarks: List<OGTextureMark>? = s.texture?.marks()
    val textureTint: Color = s.texture?.textureTint ?: Color.Black
    val textureWeight: Float = s.texture?.strokeWeight ?: 0f
}

/**
 * One region's pixel geometry at one size: its polygon [path], bounding box and (for a gradient
 * region) the brush built for that box. A static scene keeps one per region for as long as the size
 * holds; a live one reuses a single instance, rebuilding it per region per frame.
 */
internal class OGSceneRegionGeometry {
    val path = Path()
    var left = 0f
    var top = 0f
    var width = 0f
    var height = 0f
    var center = Offset.Zero
    var brush: Brush? = null

    /** False when the region has fewer than three points (nothing to fill). */
    var drawable = false
        private set

    /** Rebuild for [points] (normalized) in a [w] × [h] box, plus the brush when [paint] has a gradient. */
    fun set(points: List<OGPointSpec>, w: Float, h: Float, paint: OGSceneRegionPaint) {
        drawable = points.size >= 3
        if (!drawable) return
        path.reset()
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in points.indices) {
            val px = points[i].x * w
            val py = points[i].y * h
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            if (px < minX) minX = px
            if (px > maxX) maxX = px
            if (py < minY) minY = py
            if (py > maxY) maxY = py
        }
        path.close()
        left = minX
        top = minY
        width = (maxX - minX).coerceAtLeast(1e-3f)
        height = (maxY - minY).coerceAtLeast(1e-3f)
        center = Offset((minX + maxX) / 2f, (minY + maxY) / 2f)
        brush = paint.gradient?.toBrush(left, top, width, height)
    }
}

/** Build [geometry] for region [s] at this size and fill it. The per-frame path for moving regions. */
internal fun DrawScope.drawOGSceneRegion(
    geometry: OGSceneRegionGeometry,
    s: OGPlacedShapeSpec,
    paint: OGSceneRegionPaint,
    w: Float,
    h: Float,
) {
    geometry.set(s.points, w, h, paint)
    drawOGSceneRegion(geometry, paint, s.opacity)
}

/** Fill one prepared region with its gradient or fill. Shared by the stage player and the
 *  poke-to-deform view ([OGSceneRigView]) so both paint identically. */
internal fun DrawScope.drawOGSceneRegion(geometry: OGSceneRegionGeometry, paint: OGSceneRegionPaint, opacity: Float?) {
    if (!geometry.drawable) return
    val path = geometry.path
    val alpha = (opacity ?: 1f).coerceIn(0f, 1f)
    // Additive glow halo sits BEHIND the fill.
    if (paint.glowPasses.isNotEmpty()) {
        drawOGGlowPasses(path, geometry.center, paint.glowTint, paint.glowPasses)
    }
    val brush = geometry.brush
    if (brush != null) {
        drawPath(path, brush, alpha = alpha)
    } else if (paint.fill.alpha > 0f) {
        drawPath(path, paint.fill, alpha = alpha)
    }
    // Procedural texture (fur / grass / grain) sits OVER the fill, clipped to the region.
    paint.textureMarks?.let { marks ->
        clipPath(path) {
            drawOGTextureMarks(
                marks, paint.textureTint, paint.textureWeight,
                geometry.left, geometry.top, geometry.width, geometry.height,
            )
        }
    }
}
