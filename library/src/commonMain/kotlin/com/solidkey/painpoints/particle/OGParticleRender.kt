package com.solidkey.painpoints.particle

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.solidkey.painpoints.look.OGBlendMode

/**
 * The draw-side cache for one [OGParticleSystem]: the shape outline, a reusable [Path], and the
 * soft-glow sprite brushes. Build it once per system (the live view `remember`s it) so a frame draws
 * with **no allocation**. Shared by [OGParticleView] and the stage exporter so live and exported
 * particles look the same.
 */
internal class OGParticleRenderer(val system: OGParticleSystem) {
    val outline: List<Offset>? = unitOutline(system.shape)
    val path = Path()

    /**
     * [GLOW_STEPS] unit-radius radial sprites (centred on the origin), one per step of the colour
     * ramp over life — a particle picks the brush nearest its life fraction and is drawn scaled to its
     * radius, so no gradient is built per frame. `null` when [OGParticleSystem.glow] is off.
     */
    val glowBrushes: Array<Brush>? = if (system.glow <= 0f) null else {
        val core = (1f - system.glow).coerceIn(0f, 0.999f)
        Array(GLOW_STEPS) { k ->
            val c = Color(system.rgbAt(k / (GLOW_STEPS - 1f)))
            Brush.radialGradient(
                0f to c,
                core to c,
                1f to c.copy(alpha = 0f),
                center = Offset.Zero,
                radius = 1f,
            )
        }
    }

    companion object {
        const val GLOW_STEPS = 32
    }
}

/**
 * Draw every live particle of [renderer]'s system into this scope's `w × h` box. [layerAlpha],
 * [colorFilter] and [layerBlend] come from a host compositor (the stage); a non-NORMAL
 * [OGParticleSpec.blend] on the spec wins over [layerBlend] per particle.
 */
internal fun DrawScope.drawOGParticles(
    renderer: OGParticleRenderer,
    w: Float,
    h: Float,
    layerAlpha: Float = 1f,
    colorFilter: ColorFilter? = null,
    layerBlend: BlendMode = BlendMode.SrcOver,
) {
    val system = renderer.system
    val bm = if (system.blend != OGBlendMode.NORMAL) system.blend.toBlendMode() else layerBlend
    val short = minOf(w, h)
    val outline = renderer.outline
    val glow = renderer.glowBrushes
    val stretch = system.stretch
    for (i in 0 until system.count) {
        val r = system.size[i] * short
        if (r <= 0f) continue
        val cx = system.x[i] * w
        val cy = system.y[i] * h
        val color = Color(system.argb[i])
        when {
            outline != null -> {
                val path = renderer.path
                path.reset()
                path.moveTo(cx + outline[0].x * r, cy + outline[0].y * r)
                for (k in 1 until outline.size) path.lineTo(cx + outline[k].x * r, cy + outline[k].y * r)
                path.close()
                rotate(system.rotationDeg[i], pivot = Offset(cx, cy)) {
                    drawPath(path, color, alpha = layerAlpha, colorFilter = colorFilter, blendMode = bm)
                }
            }
            stretch > 0f -> drawLine(
                color,
                start = Offset(cx - system.vx[i] * stretch * w, cy - system.vy[i] * stretch * h),
                end = Offset(cx, cy),
                strokeWidth = 2f * r,
                cap = StrokeCap.Round,
                alpha = layerAlpha,
                colorFilter = colorFilter,
                blendMode = bm,
            )
            glow != null -> {
                val brush = glow[(system.life01[i] * (OGParticleRenderer.GLOW_STEPS - 1) + 0.5f).toInt()]
                translate(cx, cy) {
                    scale(r, r, pivot = Offset.Zero) {
                        drawCircle(
                            brush, radius = 1f, center = Offset.Zero,
                            alpha = color.alpha * layerAlpha, colorFilter = colorFilter, blendMode = bm,
                        )
                    }
                }
            }
            else -> drawCircle(color, r, Offset(cx, cy), alpha = layerAlpha, colorFilter = colorFilter, blendMode = bm)
        }
    }
}
