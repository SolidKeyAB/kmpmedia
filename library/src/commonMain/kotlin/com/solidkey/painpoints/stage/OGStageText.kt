package com.solidkey.painpoints.stage

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.solidkey.painpoints.ai.toSpecColor
import com.solidkey.painpoints.style.OGStyle
import com.solidkey.painpoints.text.OGTextFont
import com.solidkey.painpoints.text.OGTextOutline
import com.solidkey.painpoints.text.buildFillPath
import com.solidkey.painpoints.text.ogVectorizeText

// ============================================================================================
// OGStage TEXT — the shared draw path for a [OGStageContent.Text] layer, so the live [OGStageView]
// and the off-screen exporter ([OGStage.renderFrame]) draw a title identically (exactly how the
// action-FX layers share their per-frame `drawOG{Slash,Lightning,SpeedLines}Frame`). The expensive
// glyph vectorization + style compile happen ONCE in [OGStageTextResources]; [drawOGStageTextFrame]
// is the cheap per-frame styling + fill.
// ============================================================================================

/** Samples/em used when vectorizing a stage text layer's glyphs (curve smoothness vs cost). */
private const val STAGE_TEXT_QUALITY = 72

/**
 * The vectorize-once resources behind a [OGStageContent.Text] layer: its glyphs turned into em-unit
 * [outline] contours, its optional [style] compiled to a live [OGStyle], and its [color] parsed. Build
 * it once per layer (the player caches it with `remember`; the exporter rebuilds it per rendered frame,
 * acceptably — see [OGStageExport]) and hand it to [drawOGStageTextFrame] each frame.
 *
 * It also owns the layer's one reused fill [Path] (see [fillPath]): a static style (or none) builds it
 * once per box geometry, an animated style ([OGStyle.isAnimated]) rebuilds it only when the time moves.
 */
internal class OGStageTextResources(
    val outline: OGTextOutline,
    val style: OGStyle?,
    val color: Color,
) {
    private val path = Path()
    private val animated = style?.isAnimated == true
    private var builtEmPx = Float.NaN
    private var builtLeft = Float.NaN
    private var builtTop = Float.NaN
    private var builtTimeMs = Long.MIN_VALUE

    /** Number of times [fillPath] actually rebuilt the path (a cache-miss counter for tests). */
    internal var builds = 0
        private set

    /**
     * The styled fill path for an em of [emPx] px with the inked top at ([left], [top]) at [timeMs]. The
     * reused path is rebuilt only when the geometry changes or, for an animated style, the time does; a
     * static style's output is the same at every time, so it is built at `0` and kept.
     */
    fun fillPath(emPx: Float, left: Float, top: Float, timeMs: Long): Path {
        val t = if (animated) timeMs else 0L
        if (emPx != builtEmPx || left != builtLeft || top != builtTop || t != builtTimeMs) {
            outline.buildFillPath(path, style, t, emPx, left, top)
            builtEmPx = emPx; builtLeft = left; builtTop = top; builtTimeMs = t
            builds++
        }
        return path
    }

    companion object {
        fun of(c: OGStageContent.Text): OGStageTextResources = OGStageTextResources(
            outline = ogVectorizeText(c.text, OGTextFont(c.bold, c.italic, c.family), STAGE_TEXT_QUALITY),
            style = c.style?.takeIf { it.ops.isNotEmpty() }?.toStyle(),
            color = c.color.toSpecColor() ?: Color.White,
        )
    }
}

/**
 * Draw a stage text layer's glyphs at layer-local [timeMs], centred in a [boxW] × [boxH] box with em
 * height `emHeightFraction * boxH` (so it is resolution-independent). The SINGLE code path the live
 * [OGStageView] and the exporter both call.
 *
 * The player passes identity [alpha] / [cf] / [blend] (its `graphicsLayer` + `ogLook` grade the whole
 * layer); the exporter passes the resolved layer opacity / look / blend so the baked pixels composite
 * the same. Glyph outlines run through [OGStageTextResources.style] only when the output changes
 * ([OGStageTextResources.fillPath]): once for a static style, per frame for a `boil` / `wave` style,
 * which stays alive at 60fps; a terminal `pixelate` op is ignored (its pre-pixelate outline is filled),
 * matching [com.solidkey.painpoints.text.OGStyledText].
 */
internal fun DrawScope.drawOGStageTextFrame(
    res: OGStageTextResources,
    emHeightFraction: Float,
    boxW: Float,
    boxH: Float,
    timeMs: Long,
    alpha: Float = 1f,
    cf: ColorFilter? = null,
    blend: BlendMode = DrawScope.DefaultBlendMode,
) {
    val outline = res.outline
    if (outline.contours.isEmpty() || boxW <= 0f || boxH <= 0f) return
    val emPx = emHeightFraction * boxH
    if (emPx <= 0f) return
    val textW = outline.widthEm * emPx
    val textH = outline.heightEm * emPx
    val left = (boxW - textW) / 2f
    val top = (boxH - textH) / 2f
    drawPath(res.fillPath(emPx, left, top, timeMs), res.color, alpha = alpha, colorFilter = cf, blendMode = blend)
}
