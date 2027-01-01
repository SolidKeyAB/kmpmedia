package com.solidkey.painpoints.control

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.solidkey.painpoints.shape.OGPoint
import com.solidkey.painpoints.style.inkOutline
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A **hand-inked slider**: a rounded track with an inked rim, a filled part up to the value, and a
 * round inked thumb that squashes up a little while you hold it. Tap anywhere on the track to jump,
 * drag to slide; [steps] snaps to evenly spaced values. The rims are inked from [seed], so two sliders
 * never share a hand.
 *
 * Accessibility: it reports its range and value and accepts "set progress" from TalkBack / VoiceOver.
 *
 * ### Cost
 * The inked track and thumb outlines are built once per size; moving the value only redraws (the
 * value is read in the draw phase), and nothing runs while idle. It is at least [height] tall (44dp
 * by default) so the thumb is easy to hit. Inside a vertical scroll, a vertical swipe scrolls.
 *
 * @param value the current value, inside [valueRange].
 * @param onValueChange called with the new (snapped) value while tapping or dragging.
 * @param valueRange the value at the left and right ends.
 * @param steps the number of snap points *between* the ends (`0` = continuous), as in Material.
 * @param onValueChangeFinished called when the finger lifts.
 * @param trackColor the empty track; [fillColor] the part up to the value; [thumbColor] the thumb;
 *   [inkColor] the rims.
 * @param trackHeight the track's thickness; [thumbSize] the thumb's diameter.
 */
@Composable
fun OGSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    trackColor: Color = Color(0xFFE8DCC0),
    fillColor: Color = Color(0xFF54A69B),
    thumbColor: Color = Color(0xFFFFF8E7),
    inkColor: Color = Color(0xFF3B2A1A),
    trackHeight: Dp = 10.dp,
    thumbSize: Dp = 24.dp,
    height: Dp = 44.dp,
    seed: Int = 0,
    contentDescription: String? = null,
) {
    val fraction = rememberUpdatedState(ogSliderFraction(value, valueRange))
    val onChange = rememberUpdatedState(onValueChange)
    val onFinished = rememberUpdatedState(onValueChangeFinished)
    var pressed by remember { mutableStateOf(false) }
    val press = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed) tween(60) else spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "ogSliderPress",
    )
    val dim = if (enabled) 1f else 0.45f

    val draw = remember(trackColor, fillColor, thumbColor, inkColor, trackHeight, thumbSize, seed, dim) {
        Modifier.drawWithCache {
            val thumbR = thumbSize.toPx() / 2f
            val trackH = trackHeight.toPx()
            val left = thumbR
            val right = (size.width - thumbR).coerceAtLeast(left)
            val cy = size.height / 2f
            val pen = 2.dp.toPx()
            val wobble = 0.8.dp.toPx()
            val wave = 16.dp.toPx()
            val trackTop = cy - trackH / 2f
            val trackOutline = inkOutline(
                roundedRectOutline(right - left + trackH, trackH, trackH / 2f, 0f, cornerSteps = 8)
                    .map { OGPoint(it.x + left - trackH / 2f, it.y + trackTop) },
                closed = true, amplitude = wobble, wavelength = wave, seed = seed,
            ).toClosedPath()
            val ring = List(32) {
                val a = it * (2f * PI.toFloat() / 32f)
                OGPoint(cos(a) * (thumbR - pen), sin(a) * (thumbR - pen))
            }
            val thumbOutline = inkOutline(ring, closed = true, amplitude = wobble, wavelength = wave / 2f, seed = seed + 7).toClosedPath()
            val stroke = Stroke(pen, cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                val x = left + (right - left) * fraction.value
                val corner = CornerRadius(trackH / 2f)
                drawRoundRect(trackColor.copy(alpha = trackColor.alpha * dim), Offset(left - trackH / 2f, trackTop), Size(right - left + trackH, trackH), corner)
                clipRect(right = x) {
                    drawRoundRect(fillColor.copy(alpha = fillColor.alpha * dim), Offset(left - trackH / 2f, trackTop), Size(right - left + trackH, trackH), corner)
                }
                drawPath(trackOutline, inkColor.copy(alpha = inkColor.alpha * dim), style = stroke)
                translate(x, cy) {
                    val p = press.value
                    scale(1f + 0.18f * p, 1f + 0.08f * p, pivot = Offset.Zero) {
                        drawCircle(thumbColor.copy(alpha = thumbColor.alpha * dim), thumbR - pen, Offset.Zero)
                        drawPath(thumbOutline, inkColor.copy(alpha = inkColor.alpha * dim), style = stroke)
                    }
                }
            }
        }
    }

    Box(
        modifier
            .height(height)
            .semantics {
                contentDescription?.let { this.contentDescription = it }
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(valueRange), valueRange, steps)
                if (enabled) {
                    setProgress { target ->
                        onChange.value(ogSliderSnap(target, valueRange, steps))
                        onFinished.value?.invoke()
                        true
                    }
                } else {
                    disabled()
                }
            }
            .then(
                if (!enabled) Modifier else Modifier.pointerInput(valueRange, steps, thumbSize) {
                    val thumbR = thumbSize.toPx() / 2f
                    fun valueAt(x: Float): Float {
                        val span = (size.width - 2f * thumbR).coerceAtLeast(1f)
                        val f = ((x - thumbR) / span).coerceIn(0f, 1f)
                        return ogSliderSnap(valueRange.start + f * (valueRange.endInclusive - valueRange.start), valueRange, steps)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        pressed = true
                        onChange.value(valueAt(down.position.x))
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                            onChange.value(valueAt(change.position.x))
                        }
                        if (drag != null) {
                            horizontalDrag(drag.id) { change ->
                                change.consume()
                                onChange.value(valueAt(change.position.x))
                            }
                        }
                        pressed = false
                        onFinished.value?.invoke()
                    }
                },
            )
            .then(draw),
    )
}

/** Where [value] sits in [range], `0..1` (clamped; an empty range is `0`). Pure. */
fun ogSliderFraction(value: Float, range: ClosedFloatingPointRange<Float>): Float {
    val span = range.endInclusive - range.start
    return if (span <= 0f) 0f else ((value - range.start) / span).coerceIn(0f, 1f)
}

/** [value] clamped to [range] and snapped to one of `steps + 2` evenly spaced values (`steps = 0` = no snap). Pure. */
fun ogSliderSnap(value: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    val v = value.coerceIn(range)
    if (steps <= 0) return v
    val intervals = steps + 1
    val f = (ogSliderFraction(v, range) * intervals).roundToInt() / intervals.toFloat()
    return range.start + f * (range.endInclusive - range.start)
}
