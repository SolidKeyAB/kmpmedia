package com.solidkey.painpoints.reflection

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import com.solidkey.painpoints.ai.OGAiVector
import com.solidkey.painpoints.ai.toSpecColor
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Presets and draw utilities for simulated surface reflections.
 *
 * Apply as a [Modifier]:
 * ```
 * Box(Modifier.ogReflection(OGReflection.WATER_CALM))
 * ```
 * Or use [OGReflectionView] for animated water / wet-floor ripple.
 */
object OGReflection {
    val json get() = OGAiVector.json

    // ── Mirror presets ───────────────────────────────────────────────────────────────────────────────
    val FLAT_MIRROR    = OGReflectionSpec(name = "flat_mirror",    mode = OGReflectionMode.MIRROR,    reflectedColor = "#F0F4FF", intensity = 0.75f, angleDeg = 90f)
    val TINTED_MIRROR  = OGReflectionSpec(name = "tinted_mirror",  mode = OGReflectionMode.MIRROR,    reflectedColor = "#FFF8E0", intensity = 0.65f, angleDeg = 90f)
    val PORTAL_FLOOR   = OGReflectionSpec(name = "portal_floor",   mode = OGReflectionMode.MIRROR,    reflectedColor = "#C0D8FF", intensity = 0.85f, fresnel = 0.1f, angleDeg = 90f)

    // ── Water presets ────────────────────────────────────────────────────────────────────────────────
    val WATER_CALM     = OGReflectionSpec(name = "water_calm",     mode = OGReflectionMode.WATER,     reflectedColor = "#A8D8F0", ripple = 0.20f, angleDeg = 90f)
    val WATER_CHOPPY   = OGReflectionSpec(name = "water_choppy",   mode = OGReflectionMode.WATER,     reflectedColor = "#7EC8E0", ripple = 0.65f, angleDeg = 90f)
    val ICE_SURFACE    = OGReflectionSpec(name = "ice_surface",    mode = OGReflectionMode.WATER,     reflectedColor = "#D8EEFF", intensity = 0.5f, fresnel = 0.4f, ripple = 0.05f, angleDeg = 90f)

    // ── Glass presets ────────────────────────────────────────────────────────────────────────────────
    val GLASS_PANE     = OGReflectionSpec(name = "glass_pane",     mode = OGReflectionMode.GLASS,     reflectedColor = "#DCF0FF", angleDeg = 0f)
    val GLASS_TINTED   = OGReflectionSpec(name = "glass_tinted",   mode = OGReflectionMode.GLASS,     reflectedColor = "#C8E8D8", intensity = 0.3f, angleDeg = 0f)

    // ── Wet floor presets ────────────────────────────────────────────────────────────────────────────
    val WET_PAVEMENT   = OGReflectionSpec(name = "wet_pavement",   mode = OGReflectionMode.WET_FLOOR, reflectedColor = "#202830", ripple = 0.15f, angleDeg = 90f)
    val POLISHED_FLOOR = OGReflectionSpec(name = "polished_floor", mode = OGReflectionMode.WET_FLOOR, reflectedColor = "#484850", intensity = 0.4f, ripple = 0.05f, angleDeg = 90f)

    val presets: Map<String, OGReflectionSpec> = listOf(
        FLAT_MIRROR, TINTED_MIRROR, PORTAL_FLOOR,
        WATER_CALM, WATER_CHOPPY, ICE_SURFACE,
        GLASS_PANE, GLASS_TINTED,
        WET_PAVEMENT, POLISHED_FLOOR,
    ).associateBy { it.name!! }
}

// ── DrawScope ────────────────────────────────────────────────────────────────────────────────────────

/**
 * Draws a reflection band onto this [DrawScope], clipped to [outline].
 *
 * @param timeSec  Elapsed seconds — drives ripple animation. Use `0f` for a static frame.
 */
fun DrawScope.drawOGReflection(outline: Path, spec: OGReflectionSpec, timeSec: Float = 0f) {
    val s = spec.sanitized()
    if (s.isIdentity) return
    val tint = s.reflectedColor.toSpecColor() ?: Color.White
    val blendMode = if (s.mode == OGReflectionMode.WET_FLOOR) BlendMode.Multiply else BlendMode.Screen
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val span = hypot(w, h) * 0.5f
    val (dx, dy) = reflectionDirection(s.angleDeg)

    clipPath(outline) {
        // Reflection band: peaks at centre of gradient, fades to transparent at both ends
        val bandStart = Offset(cx - dx * span, cy - dy * span)
        val bandEnd   = Offset(cx + dx * span, cy + dy * span)
        val zero = tint.copy(alpha = 0f)
        val edge = tint.copy(alpha = s.intensity * (1f - s.fresnel * 0.5f) * 0.4f)
        val peak = tint.copy(alpha = s.intensity)
        drawRect(
            brush = Brush.linearGradient(
                0f to zero, 0.25f to edge, 0.5f to peak, 0.75f to edge, 1f to zero,
                start = bandStart, end = bandEnd,
            ),
            size = size,
            blendMode = blendMode,
        )

        // Fresnel rim: radial gradient — transparent centre, tinted edges (grazing angle brightening)
        if (s.fresnel > 0.05f) {
            drawRect(
                brush = Brush.radialGradient(
                    0f to Color.Transparent,
                    0.55f to Color.Transparent,
                    1f to tint.copy(alpha = s.fresnel * s.intensity * 0.65f),
                    center = Offset(cx, cy),
                    radius = span,
                ),
                size = size,
                blendMode = blendMode,
            )
        }

        // Ripple bands: sinusoidal horizontal shimmer strips driven by timeSec
        if (s.ripple > 0.05f) {
            val bands = 12
            val bandH = h / bands
            repeat(bands) { i ->
                val t = i / bands.toFloat()
                val alpha = ((sin(t * 5f * PI.toFloat() + timeSec * 2.5f) + 1f) * 0.5f) *
                        s.ripple * s.intensity * 0.45f
                drawRect(
                    color = tint.copy(alpha = alpha),
                    topLeft = Offset(0f, i * bandH),
                    size = Size(w, bandH * 1.5f),
                    blendMode = blendMode,
                )
            }
        }
    }
}

/** Apply a reflection band over this composable's content, clipped to [shape]. */
fun Modifier.ogReflection(spec: OGReflectionSpec, shape: Shape = RectangleShape): Modifier =
    this.drawWithCache {
        val outline = shapeToPath(shape, this)
        onDrawWithContent {
            drawContent()
            drawOGReflection(outline, spec)
        }
    }

/**
 * Animated reflection view — a [Canvas] that renders a living water or wet-floor ripple.
 * For static modes (MIRROR, GLASS), prefer [Modifier.ogReflection] instead.
 *
 * @param playing  `false` = paused on the first (static) frame.
 */
@Composable
fun OGReflectionView(
    spec: OGReflectionSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val s = remember(spec) { spec.sanitized() }
    var elapsed by remember(s) { mutableStateOf(0f) }
    LaunchedEffect(s, playing) {
        if (!playing) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { elapsed = (it - start).toFloat() }
    }
    Canvas(modifier.clipToBounds()) {
        val outline = Path().apply { addRect(Rect(Offset.Zero, size)) }
        drawOGReflection(outline, s, elapsed / 1000f)
    }
}

// ── private helpers ──────────────────────────────────────────────────────────────────────────────────

private fun androidx.compose.ui.draw.CacheDrawScope.shapeToPath(
    shape: Shape,
    density: androidx.compose.ui.unit.Density,
): Path = when (val o = shape.createOutline(size, layoutDirection, density)) {
    is Outline.Generic   -> o.path
    is Outline.Rectangle -> Path().apply { addRect(o.rect) }
    is Outline.Rounded   -> Path().apply { addRoundRect(o.roundRect) }
}
