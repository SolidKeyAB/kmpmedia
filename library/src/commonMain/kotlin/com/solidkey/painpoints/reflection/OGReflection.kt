package com.solidkey.painpoints.reflection

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import com.solidkey.painpoints.ai.OGAiVector
import com.solidkey.painpoints.ai.toSpecColor
import com.solidkey.painpoints.shape.toPath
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

/** Ripple amplitude below which the shimmer strips are not drawn at all. */
private const val RIPPLE_MIN = 0.05f

/** `true` when this **sanitized** spec draws time-varying ripple strips, i.e. its output changes with
 *  `timeSec`. Anything else renders the same frame at every time, so [OGReflectionView] runs no clock. */
internal val OGReflectionSpec.isRippling: Boolean get() = !isIdentity && ripple > RIPPLE_MIN

/**
 * Draws a reflection band onto this [DrawScope], clipped to [outline].
 *
 * @param timeSec  Elapsed seconds — drives ripple animation. Use `0f` for a static frame.
 */
fun DrawScope.drawOGReflection(outline: Path, spec: OGReflectionSpec, timeSec: Float = 0f) {
    ogReflectionPaint(spec.sanitized(), size)?.draw(this, outline, timeSec)
}

/**
 * A reflection resolved for one draw-area size: the tint, blend mode and band / fresnel gradients are
 * built once here, so a caller that caches it ([Modifier.ogReflection], [OGReflectionView]) only replays
 * them and redraws the time-driven ripple strips each frame.
 */
private class OGReflectionPaint(
    private val s: OGReflectionSpec,
    private val area: Size,
    private val tint: Color,
    private val blendMode: BlendMode,
    private val band: Brush,
    private val fresnel: Brush?,
) {
    private val bands = 12
    private val bandSize = Size(area.width, area.height / bands * 1.5f)

    fun draw(scope: DrawScope, outline: Path, timeSec: Float) = with(scope) {
        clipPath(outline) {
            drawRect(brush = band, size = area, blendMode = blendMode)
            fresnel?.let { drawRect(brush = it, size = area, blendMode = blendMode) }
            // Ripple bands: sinusoidal horizontal shimmer strips driven by timeSec
            if (s.ripple > RIPPLE_MIN) {
                val bandH = area.height / bands
                repeat(bands) { i ->
                    val t = i / bands.toFloat()
                    val alpha = ((sin(t * 5f * PI.toFloat() + timeSec * 2.5f) + 1f) * 0.5f) *
                            s.ripple * s.intensity * 0.45f
                    drawRect(
                        color = tint.copy(alpha = alpha),
                        topLeft = Offset(0f, i * bandH),
                        size = bandSize,
                        blendMode = blendMode,
                    )
                }
            }
        }
    }
}

/** Resolve a **sanitized** [s] for an [area]-sized scope; `null` when it draws nothing. */
private fun ogReflectionPaint(s: OGReflectionSpec, area: Size): OGReflectionPaint? {
    if (s.isIdentity) return null
    val tint = s.reflectedColor.toSpecColor() ?: Color.White
    val blendMode = if (s.mode == OGReflectionMode.WET_FLOOR) BlendMode.Multiply else BlendMode.Screen
    val cx = area.width / 2f
    val cy = area.height / 2f
    val span = hypot(area.width, area.height) * 0.5f
    val (dx, dy) = reflectionDirection(s.angleDeg)
    // Reflection band: peaks at centre of gradient, fades to transparent at both ends
    val zero = tint.copy(alpha = 0f)
    val edge = tint.copy(alpha = s.intensity * (1f - s.fresnel * 0.5f) * 0.4f)
    val peak = tint.copy(alpha = s.intensity)
    val band = Brush.linearGradient(
        0f to zero, 0.25f to edge, 0.5f to peak, 0.75f to edge, 1f to zero,
        start = Offset(cx - dx * span, cy - dy * span),
        end = Offset(cx + dx * span, cy + dy * span),
    )
    // Fresnel rim: radial gradient — transparent centre, tinted edges (grazing angle brightening)
    val fresnel = if (s.fresnel > 0.05f) {
        Brush.radialGradient(
            0f to Color.Transparent,
            0.55f to Color.Transparent,
            1f to tint.copy(alpha = s.fresnel * s.intensity * 0.65f),
            center = Offset(cx, cy),
            radius = span,
        )
    } else null
    return OGReflectionPaint(s, area, tint, blendMode, band, fresnel)
}

/** Apply a reflection band over this composable's content, clipped to [shape]. The silhouette and the
 *  gradients are built once per size, not on every draw. */
fun Modifier.ogReflection(spec: OGReflectionSpec, shape: Shape = RectangleShape): Modifier =
    this.drawWithCache {
        val outline = shape.toPath(size, layoutDirection, this)
        val paint = ogReflectionPaint(spec.sanitized(), size)
        onDrawWithContent {
            drawContent()
            paint?.draw(this, outline, 0f)
        }
    }

/**
 * Animated reflection view — a canvas that renders a living water or wet-floor ripple.
 * For static modes (MIRROR, GLASS), prefer [Modifier.ogReflection] instead. The frame clock only runs
 * while the spec actually ripples; a ripple-free spec draws one static frame.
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
    val elapsedMs = remember(s) { mutableLongStateOf(0L) }
    if (playing && s.isRippling) {
        LaunchedEffect(s) {
            val start = withFrameMillis { it }
            while (true) withFrameMillis { elapsedMs.longValue = it - start }
        }
    }
    Spacer(
        modifier.clipToBounds().drawWithCache {
            val outline = Path().apply { addRect(Rect(Offset.Zero, size)) }
            val paint = ogReflectionPaint(s, size)
            // The clock is read only here, in the draw phase, so a tick redraws without recomposing.
            onDrawBehind { paint?.draw(this, outline, elapsedMs.longValue / 1000f) }
        },
    )
}
