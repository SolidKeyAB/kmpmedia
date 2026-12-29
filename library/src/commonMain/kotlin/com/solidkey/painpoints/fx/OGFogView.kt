package com.solidkey.painpoints.fx

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntSize
import com.solidkey.painpoints.ai.toSpecColor
import kotlin.math.ceil
import kotlin.math.min

/**
 * Draw and run an [spec]'s **fog / smoke / mist / steam**, filling this composable's bounds with a soft
 * drifting haze. Set [playing] to `false` to freeze it.
 *
 * 60fps + cross-platform: a handful of big, soft radial-gradient puffs that drift and wander (see
 * [OGFogSpec]) — GPU gradient fills, the fractal noise sampled once per puff, no per-pixel work. Overlay
 * it in a `Box` above (or below) your subject; it is transparent between the puffs. For a thicker bank,
 * raise [OGFogSpec.density] or stack two layers with different seeds/speeds.
 */
@Composable
fun OGFogView(
    spec: OGFogSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val s = remember(spec) { spec.sanitized() }
    val color = remember(s) { s.color.toSpecColor() ?: Color.White }

    var elapsed by remember(s) { mutableStateOf(0f) }
    LaunchedEffect(s, playing) {
        if (!playing) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { elapsed = (it - start).toFloat() }
    }

    val puff = remember(s, color) { fogPuffBrush(color, s.softness) }
    // The haze is soft by nature, so it renders into an offscreen layer at 1/[FOG_DOWNSCALE] size and
    // is scaled up when composited. Full-size, the puffs stacked several board-sized translucent
    // gradient fills every frame; at 1/4 size that fill work drops ~16x for the same look.
    val layer = rememberGraphicsLayer()
    Spacer(
        modifier.clipToBounds().drawBehind {
            val lw = ceil(size.width / FOG_DOWNSCALE).toInt()
            val lh = ceil(size.height / FOG_DOWNSCALE).toInt()
            if (lw <= 0 || lh <= 0) return@drawBehind
            layer.compositingStrategy = CompositingStrategy.Offscreen
            layer.record(size = IntSize(lw, lh)) { drawOGFogFrame(s, elapsed / 1000f, color, puff) }
            layer.pivotOffset = Offset.Zero
            layer.scaleX = size.width / lw
            layer.scaleY = size.height / lh
            drawLayer(layer)
        },
    )
}

/** [OGFogView] renders at this fraction of its size and scales up; the haze has no detail to lose. */
private const val FOG_DOWNSCALE = 4f

/**
 * The soft puff sprite: a unit-radius radial gradient centred on the origin in [color] (opaque) that
 * every puff is drawn with — translated, scaled to its radius and faded by its alpha — so a frame
 * builds no gradients. softness 1 → fully feathered from the centre; 0 → a solid core to ~0.9r.
 */
internal fun fogPuffBrush(color: Color, softness: Float): Brush {
    val solidTo = (1f - softness).coerceIn(0f, 0.9f).coerceAtLeast(1e-3f)
    val core = color.copy(alpha = 1f)
    return Brush.radialGradient(
        colorStops = arrayOf(0f to core, solidTo to core, 1f to core.copy(alpha = 0f)),
        center = Offset.Zero,
        radius = 1f,
    )
}

/**
 * Draw one frame of a [spec]'s fog at [timeSec] with its resolved [color], into the current [DrawScope].
 * The per-frame body shared by the live [OGFogView] and any off-screen baker — one code path, so an
 * export matches the preview. Each puff is the shared [puffBrush] sprite, plus the edge-wrapped copies
 * it spills onto, so the drift tiles with no seam. Clip to the bounds first.
 */
internal fun DrawScope.drawOGFogFrame(
    spec: OGFogSpec,
    timeSec: Float,
    color: Color,
    puffBrush: Brush = fogPuffBrush(color, spec.softness),
) {
    val w = size.width; val h = size.height
    if (w <= 0f || h <= 0f) return
    val short = min(w, h)
    forEachFogPuff(spec, timeSec) { cx, cy, radiusFrac, alpha ->
        val px = cx * w; val py = cy * h
        val r = (radiusFrac * short).coerceAtLeast(1f)
        // Toroidal wrap: draw this puff and only the edge copies that actually spill into view.
        for (dx in WRAP) for (dy in WRAP) {
            val ox = dx * w; val oy = dy * h
            if (px + ox + r < 0f || px + ox - r > w || py + oy + r < 0f || py + oy - r > h) continue
            translate(px + ox, py + oy) {
                scale(r, r, pivot = Offset.Zero) { drawCircle(puffBrush, radius = 1f, center = Offset.Zero, alpha = alpha) }
            }
        }
    }
}

private val WRAP = intArrayOf(-1, 0, 1)
