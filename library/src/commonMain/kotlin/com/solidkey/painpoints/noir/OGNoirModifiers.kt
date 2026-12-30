package com.solidkey.painpoints.noir

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import com.solidkey.painpoints.ai.toSpecColor
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ── Film grain ────────────────────────────────────────────────────────────────

/**
 * **Film grain overlay** — scattered light-noise dots whose pattern changes at [OGGrainSpec.speed]
 * per second, giving authentic celluloid chatter. Draws over this composable's content.
 *
 * [timeSec] drives the grain chatter. Drive it from your animation loop or use the self-animating
 * [OGGrainView] wrapper. The overlay only redraws when the pattern actually changes (`speed` times per
 * second), not on every new [timeSec], and each pattern is drawn as a few batched point draws.
 */
fun Modifier.ogGrain(spec: OGGrainSpec, timeSec: Float): Modifier {
    val s = spec.sanitized()
    return this then OGGrainElement(s, grainSeed(s, timeSec))
}

/**
 * Self-animating film grain overlay. Wraps [ogGrain] with an internal frame loop — set [playing] to
 * `false` to freeze. Draws grain dots over a transparent canvas; stack it on top of your content
 * in a `Box` or composable hierarchy. It redraws only when the pattern changes ([OGGrainSpec.speed]
 * times per second).
 */
@Composable
fun OGGrainView(
    spec: OGGrainSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val s = remember(spec) { spec.sanitized() }
    val grainColor = remember(s) { s.color.toSpecColor() ?: Color.White }
    val dots = remember { OGGrainDots() }
    // Only the pattern seed is state: writing an unchanged seed invalidates nothing.
    var seed by remember(s) { mutableIntStateOf(0) }
    LaunchedEffect(s, playing) {
        if (!playing || s.intensity <= 0f) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { seed = grainSeed(s, (it - start) / 1000f) }
    }
    Canvas(modifier.clipToBounds()) {
        val w = size.width; val h = size.height
        if (w > 0f && h > 0f && s.intensity > 0f) dots.draw(this, s, seed, grainColor)
    }
}

/** The grain pattern index at [timeSec]: the dots change only when this does. */
internal fun grainSeed(spec: OGGrainSpec, timeSec: Float): Int = (timeSec * spec.speed).toInt()

/** [ogGrain]'s node element: equal (spec, seed) means an unchanged pattern, so no update and no redraw. */
private data class OGGrainElement(val spec: OGGrainSpec, val seed: Int) : ModifierNodeElement<OGGrainNode>() {
    override fun create() = OGGrainNode(spec, seed)
    override fun update(node: OGGrainNode) = node.set(spec, seed)
}

private class OGGrainNode(var spec: OGGrainSpec, var seed: Int) : Modifier.Node(), DrawModifierNode {
    private var color = spec.color.toSpecColor() ?: Color.White
    private val dots = OGGrainDots()

    fun set(spec: OGGrainSpec, seed: Int) {
        if (spec != this.spec) color = spec.color.toSpecColor() ?: Color.White
        this.spec = spec
        this.seed = seed
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (size.width <= 0f || size.height <= 0f || spec.intensity <= 0f) return
        dots.draw(this, spec, seed, color)
    }
}

/**
 * One grain pattern, built once per (seed, size, spec) and drawn as [GRAIN_ALPHA_LEVELS] round-cap point
 * batches (one per opacity level) instead of up to 2500 separate circles. Dot positions and the random
 * stream are exactly those of the per-dot version; each dot's opacity is quantized to the nearest of
 * the levels (a step of at most ~2% of [OGGrainSpec.intensity], below what film noise can show).
 */
internal class OGGrainDots {
    private var builtSpec: OGGrainSpec? = null
    private var builtSeed = 0
    private var builtSize = Size.Zero
    private var levels: Array<FloatArray> = emptyArray()
    private val paint = Paint().apply {
        style = PaintingStyle.Stroke
        strokeCap = StrokeCap.Round
    }

    /** Draw [spec]'s grain pattern [seed] in [color] over [scope]'s whole area. */
    fun draw(scope: DrawScope, spec: OGGrainSpec, seed: Int, color: Color) {
        val size = scope.size
        if (spec != builtSpec || seed != builtSeed || size != builtSize) {
            levels = grainLevels(spec, seed, size.width, size.height)
            builtSpec = spec
            builtSeed = seed
            builtSize = size
        }
        paint.strokeWidth = spec.scale * 2f // a round-cap point of this width = a circle of radius scale
        scope.drawIntoCanvas { canvas ->
            for (i in levels.indices) {
                val pts = levels[i]
                if (pts.isEmpty()) continue
                paint.color = color.copy(alpha = grainLevelAlpha(spec, i))
                canvas.drawRawPoints(PointMode.Points, pts, paint)
            }
        }
    }
}

/** Opacity levels a grain pattern is batched into. */
internal const val GRAIN_ALPHA_LEVELS = 16

/** The opacity of grain level [i]: the centre of its slice of the per-dot range. */
internal fun grainLevelAlpha(spec: OGGrainSpec, i: Int): Float =
    ((((i + 0.5f) / GRAIN_ALPHA_LEVELS) * 0.65f + 0.35f) * spec.intensity).coerceIn(0f, 1f)

/**
 * The dots of grain pattern [seed] over a [w]×[h] area, as interleaved `x,y` arrays per opacity level.
 * Consumes `Random(seed)` exactly like the original per-dot draw (x, y, opacity per dot).
 */
internal fun grainLevels(spec: OGGrainSpec, seed: Int, w: Float, h: Float): Array<FloatArray> {
    val dotCount = (spec.intensity * 2500f).toInt().coerceIn(50, 2500)
    val xy = FloatArray(dotCount * 2)
    val level = IntArray(dotCount)
    val counts = IntArray(GRAIN_ALPHA_LEVELS)
    val rng = kotlin.random.Random(seed)
    for (d in 0 until dotCount) {
        xy[2 * d] = rng.nextFloat() * w
        xy[2 * d + 1] = rng.nextFloat() * h
        val l = (rng.nextFloat() * GRAIN_ALPHA_LEVELS).toInt().coerceAtMost(GRAIN_ALPHA_LEVELS - 1)
        level[d] = l
        counts[l]++
    }
    val out = Array(GRAIN_ALPHA_LEVELS) { FloatArray(counts[it] * 2) }
    val fill = IntArray(GRAIN_ALPHA_LEVELS)
    for (d in 0 until dotCount) {
        val l = level[d]
        val arr = out[l]
        arr[fill[l]++] = xy[2 * d]
        arr[fill[l]++] = xy[2 * d + 1]
    }
    return out
}

// ── Venetian blinds ───────────────────────────────────────────────────────────

/**
 * **Venetian blind stripes** — angled dark bands drawn over this composable, with optional slow
 * oscillation. Draws on top of content; ideal for noir window light.
 *
 * [timeSec] drives the oscillation. Drive from your animation loop or use [OGBlindsView].
 */
fun Modifier.ogBlinds(spec: OGBlindSpec, timeSec: Float): Modifier {
    val s = spec.sanitized()
    return drawWithContent {
        drawContent()
        val w = size.width; val h = size.height
        if (w <= 0f || h <= 0f || s.opacity <= 0f) return@drawWithContent
        val stripeColor = s.color.toSpecColor() ?: Color.Black
        drawBlindsLayer(s, timeSec, stripeColor)
    }
}

/**
 * Self-animating venetian blinds overlay. Stack on top of content in a `Box`.
 */
@Composable
fun OGBlindsView(
    spec: OGBlindSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val s = remember(spec) { spec.sanitized() }
    val stripeColor = remember(s) { s.color.toSpecColor() ?: Color.Black }
    var elapsed by remember(s) { mutableStateOf(0f) }
    LaunchedEffect(s, playing) {
        if (!playing) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { elapsed = (it - start).toFloat() }
    }
    Canvas(modifier.clipToBounds()) {
        val w = size.width; val h = size.height
        if (w > 0f && h > 0f && s.opacity > 0f) drawBlindsLayer(s, elapsed / 1000f, stripeColor)
    }
}

private fun DrawScope.drawBlindsLayer(spec: OGBlindSpec, timeSec: Float, color: Color) {
    val w = size.width; val h = size.height
    val cx = w * 0.5f; val cy = h * 0.5f
    val diag = sqrt(w * w + h * h)

    val currentAngleDeg = spec.angleDeg +
            spec.oscillationDeg * sin(timeSec * spec.oscillationSpeed * TAU)

    withTransform({
        rotate(degrees = currentAngleDeg, pivot = Offset(cx, cy))
    }) {
        // In rotated space, draw horizontal bands covering the full diagonal extent
        val pitch = diag / spec.slats
        val stripeH = pitch * (1f - spec.gapRatio)
        val startY = cy - diag * 0.5f
        for (i in 0 until spec.slats) {
            drawRect(
                color = color.copy(alpha = spec.opacity),
                topLeft = Offset(cx - diag * 0.5f, startY + i * pitch),
                size = Size(diag, stripeH),
            )
        }
    }
}

// ── Spotlight ─────────────────────────────────────────────────────────────────

/**
 * **Scene spotlight** — a dark scrim with a soft circular lit hole drawn over this composable,
 * optionally swinging.
 *
 * [timeSec] drives the swing. Drive from your animation loop or use [OGSpotlightView]. The scrim
 * gradient is built once per size; a swing only translates it.
 */
fun Modifier.ogSpotlight(spec: OGSpotlightSpec, timeSec: Float): Modifier {
    val s = spec.sanitized()
    return drawWithCache {
        val brush = spotlightBrush(s, size)
        onDrawWithContent {
            drawContent()
            if (brush != null) drawSpotlightLayer(s, brush, timeSec)
        }
    }
}

/**
 * Self-animating spotlight overlay. Renders a dark scrim with a lit hole over a transparent
 * canvas; stack on top of content in a `Box`. A spec that doesn't swing ([OGSpotlightSpec.isAnimated]
 * `false`) runs no frame clock at all.
 */
@Composable
fun OGSpotlightView(
    spec: OGSpotlightSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val s = remember(spec) { spec.sanitized() }
    var elapsed by remember(s) { mutableFloatStateOf(0f) }
    LaunchedEffect(s, playing) {
        if (!playing || !s.isAnimated) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { elapsed = (it - start).toFloat() }
    }
    Spacer(
        modifier.clipToBounds().drawWithCache {
            val brush = spotlightBrush(s, size)
            onDrawBehind { if (brush != null) drawSpotlightLayer(s, brush, elapsed / 1000f) }
        },
    )
}

/** The scrim of sanitized [spec] over a [size] area, centred on the un-swung spot; `null` when it
 *  draws nothing. */
private fun spotlightBrush(spec: OGSpotlightSpec, size: Size): Brush? {
    val w = size.width; val h = size.height
    if (w <= 0f || h <= 0f || spec.scrimOpacity <= 0f) return null
    val scrimColor = spec.scrimColor.toSpecColor() ?: Color.Black

    val litR = spec.radius * min(w, h)
    val softR = litR * (1f + spec.softness * 1.2f)
    // Large enough circle to cover corners from an off-center spotlight
    val diag = sqrt(w * w + h * h)

    val litFrac = litR / diag
    val softFrac = (softR / diag).coerceAtMost(0.98f)

    return Brush.radialGradient(
        colorStops = arrayOf(
            0.0f to Color.Transparent,
            litFrac to Color.Transparent,
            softFrac to scrimColor.copy(alpha = spec.scrimOpacity * 0.55f),
            (softFrac + (1f - softFrac) * 0.4f) to scrimColor.copy(alpha = spec.scrimOpacity),
            1.0f to scrimColor.copy(alpha = spec.scrimOpacity),
        ),
        center = Offset(spec.centerX * w, spec.centerY * h),
        radius = diag,
    )
}

/** Draw [brush] (from [spotlightBrush]) swung to [timeSec]: the swing moves the whole scrim sideways. */
private fun DrawScope.drawSpotlightLayer(spec: OGSpotlightSpec, brush: Brush, timeSec: Float) {
    val w = size.width; val h = size.height
    val swingX = spec.swingAmp * sin(timeSec * spec.swingSpeed * TAU) * w
    val diag = sqrt(w * w + h * h)
    translate(left = swingX) {
        drawCircle(brush = brush, radius = diag, center = Offset(spec.centerX * w, spec.centerY * h))
    }
}

private val TAU = (2.0 * PI).toFloat()
