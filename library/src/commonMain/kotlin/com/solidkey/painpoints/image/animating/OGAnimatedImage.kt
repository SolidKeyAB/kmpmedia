package com.solidkey.painpoints.image.animating

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.solidkey.painpoints.image.OGImageView
import com.solidkey.painpoints.image.svg.OGSVGView
import com.solidkey.painpoints.image.svg.SVGScalingBehavior
import com.solidkey.painpoints.image.loading.OGSvgSourceType
import com.solidkey.painpoints.source.OGSourceType

/**
 * ✨ **The wrapping power of KMPMedia.**
 *
 * Wraps ANY static [content] — a plain logo, an SVG with zero `<animate>` tags,
 * a raster image — and brings it to life by continuously applying the library's
 * animation primitives ([OGAnimationType]). The primitives **compose**: enable
 * [OGAnimationType.SCALE] + [OGAnimationType.ROTATE] together and the artwork
 * pulses while it spins. Nothing about the source file has to change — the
 * motion is entirely the library wrapping the content.
 *
 * Pass an empty [animations] set and the content renders perfectly still.
 *
 * The oscillating primitives ([OGAnimationType.SCALE], [OGAnimationType.FADE],
 * [OGAnimationType.TRANSLATE]) scale their amplitude by [intensity]: `0f` is no
 * motion, `1f` is the normal amount, `>1f` exaggerates. This makes the container
 * ideal for *state-driven* motion — e.g. a game sprite whose shake/flicker grows
 * with a damage level — without swapping the animation set. ([OGAnimationType.ROTATE]
 * is a continuous full spin; [intensity] only gates it on/off.)
 *
 * Only the selected primitives animate (a still container runs no animation at all), and the
 * motion is applied in the draw phase, so it costs a redraw per frame and never a recomposition or
 * a layout pass: cheap enough to wrap every cell of a game board. Being draw-only, the motion moves
 * the pixels, not the layout box: a clickable [content] keeps its resting hit area.
 *
 * @param animations the primitives to run simultaneously (empty = fully static)
 * @param durationMillis one full cycle of each primitive (lower = more frantic)
 * @param slidePx horizontal travel of [OGAnimationType.TRANSLATE] at intensity 1
 * @param intensity amplitude multiplier for SCALE/FADE/TRANSLATE (0 = still, 1 = normal)
 */
@Composable
fun OGAnimatedContainer(
    animations: Set<OGAnimationType>,
    modifier: Modifier = Modifier,
    durationMillis: Int = 1200,
    slidePx: Float = 40f,
    intensity: Float = 1f,
    content: @Composable () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "og-animated")
    val amp = intensity.coerceAtLeast(0f)

    // One channel per RUNNING primitive ([ogRunningAnimations]); any other runs no animation at all and
    // simply rests. Amplitudes scale by [amp] so the SAME set can read as gentle or violent.
    val running = ogRunningAnimations(animations, intensity)
    val scale = if (OGAnimationType.SCALE in running) {
        transition.channel(1f, 1f + 0.4f * amp, durationMillis, FastOutSlowInEasing, RepeatMode.Reverse, "scale")
    } else null
    val rotation = if (OGAnimationType.ROTATE in running) {
        transition.channel(0f, 360f, durationMillis, LinearEasing, RepeatMode.Restart, "rotation")
    } else null
    val fade = if (OGAnimationType.FADE in running) {
        transition.channel(1f, (1f - 0.75f * amp).coerceAtLeast(0f), durationMillis, FastOutSlowInEasing, RepeatMode.Reverse, "fade")
    } else null
    // 0f..1f factor mapped to -slide..+slide so the slide is centred on the origin.
    val slide = if (OGAnimationType.TRANSLATE in running) {
        transition.channel(0f, 1f, durationMillis, FastOutSlowInEasing, RepeatMode.Reverse, "slide")
    } else null

    // FADE goes through an explicit graphics layer whose alpha is set at draw time. It must NOT clip the
    // artwork: with the default compositing strategy, alpha < 1 forces an offscreen buffer sized to THIS
    // box and clips any content that overflows it, so a wrapped image larger than its box would get
    // chopped the instant it starts fading. ModulateAlpha applies the alpha per draw-instruction instead
    // (no bounds-clipped offscreen buffer), so fading dims the whole image without cropping it.
    val fadeLayer = if (fade != null) rememberGraphicsLayer() else null

    // Everything time-varying is read here, in the draw phase: a per-frame graphicsLayer parameter would
    // make Compose report a layout change every frame (with an accessibility service on, that re-walks
    // the whole semantics tree), which is far too costly for a board full of animated cells.
    val animated = scale != null || rotation != null || fade != null || slide != null
    Box(
        modifier = if (!animated) modifier else modifier.drawWithContent {
            val s = scale?.value ?: 1f
            val tx = slide?.let { (it.value * 2f - 1f) * slidePx * amp } ?: 0f
            withTransform({
                translate(tx, 0f)
                rotate(rotation?.value ?: 0f, center)
                scale(s, s, center)
            }) {
                if (fade != null && fadeLayer != null) {
                    fadeLayer.record { this@drawWithContent.drawContent() }
                    fadeLayer.compositingStrategy = CompositingStrategy.ModulateAlpha
                    fadeLayer.alpha = fade.value
                    drawLayer(fadeLayer)
                } else {
                    this@drawWithContent.drawContent()
                }
            }
        }
    ) {
        content()
    }
}

/**
 * The primitives of [animations] that actually run at [intensity]. Intensity scales SCALE / FADE /
 * TRANSLATE and gates ROTATE on/off, so at `0` (or below) nothing moves and none of them runs a
 * frame; above `0` every selected primitive runs.
 */
internal fun ogRunningAnimations(animations: Set<OGAnimationType>, intensity: Float): Set<OGAnimationType> =
    if (intensity > 0f) animations else emptySet()

/** One repeating channel of [OGAnimatedContainer], [from] to [to] and back (or round again). */
@Composable
private fun InfiniteTransition.channel(
    from: Float,
    to: Float,
    durationMillis: Int,
    easing: Easing,
    repeatMode: RepeatMode,
    label: String,
): State<Float> = animateFloat(
    initialValue = from,
    targetValue = to,
    animationSpec = infiniteRepeatable(
        animation = tween(durationMillis, easing = easing),
        repeatMode = repeatMode,
    ),
    label = label,
)

/**
 * Convenience over [OGAnimatedContainer]: resolves a [source] (SVG → [OGSVGView],
 * anything else → [OGImageView]) and animates it with the selected [animations].
 * This is the one-call "give me a static image, hand me back an animated one" API.
 *
 * @param width/[height] the intrinsic pixel box used when the source is an SVG
 */
@Composable
fun OGAnimatedImage(
    source: OGSourceType,
    animations: Set<OGAnimationType>,
    width: Float = 512f,
    height: Float = 512f,
    modifier: Modifier = Modifier,
    durationMillis: Int = 1200,
    intensity: Float = 1f,
    slidePx: Float = 40f,
    onError: ((String) -> Unit)? = null,
) {
    OGAnimatedContainer(
        animations = animations,
        modifier = modifier,
        durationMillis = durationMillis,
        intensity = intensity,
        slidePx = slidePx
    ) {
        if (source is OGSvgSourceType) {
            OGSVGView(
                source = source,
                width = width,
                height = height,
                scalingBehavior = SVGScalingBehavior.FIT,
                onError = onError
            )
        } else {
            OGImageView(
                source = source,
                modifier = Modifier,
                onError = onError,
                onEventTriggered = { _, _ -> }
            )
        }
    }
}
