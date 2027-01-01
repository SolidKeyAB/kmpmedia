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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.solidkey.painpoints.ai.LocalOGColorRoles
import com.solidkey.painpoints.ai.OGColorRoles
import com.solidkey.painpoints.shape.OGPoint
import com.solidkey.painpoints.style.inkOutline
import kotlin.math.roundToInt

/**
 * What an [OGSlider] draw slot gets each frame. One instance is reused across frames: read it, don't
 * keep it. All positions are pixels in the slider's own canvas.
 */
class OGSliderFrame internal constructor() {
    /** Where the value sits, `0..1`. */
    var fraction: Float = 0f; internal set
    /** The press squash, `0` (released) .. `1` (held), springy on release. */
    var press: Float = 0f; internal set
    var enabled: Boolean = true; internal set
    /** The track's start and end x: the thumb centre travels between them. */
    var trackStart: Float = 0f; internal set
    var trackEnd: Float = 0f; internal set
    /** The vertical centre of the track. */
    var centerY: Float = 0f; internal set
    /** The thumb centre's x. */
    var thumbX: Float = 0f; internal set
    /** The number of snap points between the ends (`0` = continuous). */
    var steps: Int = 0; internal set
}

/**
 * A **skinnable slider**: all the behaviour (tap to jump, drag to slide, [steps] snapping like
 * Material's slider, the press squash, accessibility) with the look supplied as data or code:
 *
 *  - [spec], an [OGSliderSpec] (JSON-authorable via [OGSliders], with presets). The default is a
 *    hand-inked pill track with a round thumb; the spec can change the track shape and gradient, the
 *    thumb shape (circle, pill, square, diamond, any polygon such as a star, an ink glyph, or none),
 *    the ink, and ticks.
 *  - [track] / [thumb] draw slots, for a look the spec can't express. Each replaces that part of the
 *    spec's drawing. The [thumb] slot is called with the canvas moved to the thumb centre and scaled by
 *    the press squash, so draw around `(0, 0)`.
 *
 * ```
 * OGSlider(zoom, { zoom = it }, valueRange = 1f..4f, spec = OGSliders.preset("star")!!)
 * OGSlider(level, { level = it }, thumb = { drawCircle(Color.Red, 14.dp.toPx()) })
 * ```
 *
 * ### Cost
 * The spec's outlines are built once per size; moving the value only redraws (it is read in the draw
 * phase), and nothing runs while idle. Slots run every drawn frame, so keep them allocation-free.
 * Inside a vertical scroll, a vertical swipe scrolls.
 *
 * @param value the current value, inside [valueRange].
 * @param onValueChange called with the new (snapped) value while tapping or dragging.
 * @param valueRange the value at the left and right ends.
 * @param steps the number of snap points *between* the ends (`0` = continuous), as in Material.
 * @param onValueChangeFinished called when the finger lifts.
 * @param spec the look as data; see [OGSliders.presets].
 * @param seed varies the inked rims so two sliders never share a hand.
 * @param track replaces the spec's track drawing (full canvas coordinates).
 * @param thumb replaces the spec's thumb drawing (origin at the thumb centre, press-scaled).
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
    spec: OGSliderSpec = OGSliderSpec(),
    seed: Int = 0,
    contentDescription: String? = null,
    track: (DrawScope.(OGSliderFrame) -> Unit)? = null,
    thumb: (DrawScope.(OGSliderFrame) -> Unit)? = null,
) {
    val fraction = rememberUpdatedState(ogSliderFraction(value, valueRange))
    val onChange = rememberUpdatedState(onValueChange)
    val onFinished = rememberUpdatedState(onValueChangeFinished)
    val trackSlot = rememberUpdatedState(track)
    val thumbSlot = rememberUpdatedState(thumb)
    var pressed by remember { mutableStateOf(false) }
    val press = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (pressed) tween(60) else spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "ogSliderPress",
    )
    val thumbHalf = spec.thumb.size * spec.thumb.halfWidthFactor()

    val roles = LocalOGColorRoles.current
    val draw = remember(spec, seed, enabled, steps, roles) {
        Modifier.drawWithCache {
            val look = SliderLook(spec, roles, seed, enabled, this, size)
            val frame = OGSliderFrame().apply {
                this.enabled = enabled
                this.steps = steps
                trackStart = look.start
                trackEnd = look.end
                centerY = look.cy
            }
            onDrawBehind {
                frame.fraction = fraction.value
                frame.press = press.value
                frame.thumbX = look.start + (look.end - look.start) * frame.fraction
                val customTrack = trackSlot.value
                if (customTrack != null) customTrack(frame) else look.drawTrack(this, frame)
                translate(frame.thumbX, look.cy) {
                    scale(1f + spec.pressScale * frame.press, 1f + spec.pressScale * 0.45f * frame.press, pivot = Offset.Zero) {
                        val customThumb = thumbSlot.value
                        if (customThumb != null) customThumb(frame) else look.drawThumb(this)
                    }
                }
            }
        }
    }

    Box(
        modifier
            .height(spec.height.dp)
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
                if (!enabled) Modifier else Modifier.pointerInput(valueRange, steps, thumbHalf) {
                    val inset = thumbHalf.dp.toPx()
                    fun valueAt(x: Float): Float {
                        val span = (size.width - 2f * inset).coerceAtLeast(1f)
                        val f = ((x - inset) / span).coerceIn(0f, 1f)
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

/** The spec's look resolved for one size: colours, brushes and inked paths, built once. */
private class SliderLook(spec: OGSliderSpec, private val roles: OGColorRoles, seed: Int, enabled: Boolean, density: Density, size: Size) {
    private val alpha = if (enabled) 1f else spec.disabledAlpha.coerceIn(0f, 1f)
    private fun color(s: String) = (roles.color(s) ?: Color.Transparent).let { it.copy(alpha = it.alpha * alpha) }

    val cy: Float = size.height / 2f
    val start: Float
    val end: Float
    private val trackH: Float
    private val corner: CornerRadius
    private val pen: Float
    private val tickH: Float
    private val ticks: Boolean = spec.ticks
    private val trackColor = color(spec.track.color)
    private val fillColor = color(spec.track.fillColor)
    private val thumbColor = color(spec.thumb.color)
    private val inkColor: Color? = spec.ink?.let { color(it.color) }
    private val fillBrush: Brush?
    private val trackOutline: Path?
    private val thumbFills: List<Path>
    private val thumbInk: List<Path>
    private val stroke: Stroke?

    init {
        with(density) {
            trackH = spec.track.thickness.dp.toPx()
            val thumbPx = spec.thumb.size.dp.toPx()
            val half = thumbPx * spec.thumb.halfWidthFactor()
            start = half
            end = (size.width - half).coerceAtLeast(start)
            val rad = trackH / 2f * spec.track.roundness.coerceIn(0f, 1f)
            corner = CornerRadius(rad)
            pen = spec.ink?.width?.dp?.toPx() ?: 0f
            tickH = trackH + 6.dp.toPx()
            val left = start - rad
            val width = end - start + 2f * rad
            val top = cy - trackH / 2f
            fillBrush = spec.track.fill?.let(roles::resolve)?.sanitized()?.toBrush(left, top, width, trackH)
            val ink = spec.ink
            val wobble = ink?.wobble?.dp?.toPx() ?: 0f
            val wave = ink?.wavelength?.dp?.toPx() ?: 1f
            trackOutline = ink?.let {
                inkOutline(
                    roundedRectOutline(width, trackH, rad, 0f, 8).map { OGPoint(it.x + left, it.y + top) },
                    closed = true, amplitude = wobble, wavelength = wave, seed = seed,
                ).toClosedPath()
            }
            val strokes = ogSliderThumbOutline(spec.thumb, (thumbPx - pen).coerceAtLeast(1f))
            thumbFills = strokes.filter { it.closed }.map { it.points.toClosedPath() }
            thumbInk = strokes.mapIndexed { i, s ->
                val pts = if (ink != null) inkOutline(s.points, s.closed, wobble, wave / 2f, seed + 7 + i) else s.points
                if (s.closed) pts.toClosedPath() else pts.toOpenPath()
            }
            // A glyph thumb has no body, so it always needs a pen.
            val glyphPen = if (strokes.any { !it.closed }) thumbPx * 0.09f else 0f
            stroke = if (pen > 0f || glyphPen > 0f) Stroke(maxOf(pen, glyphPen), cap = StrokeCap.Round, join = StrokeJoin.Round) else null
        }
    }

    fun drawTrack(scope: DrawScope, frame: OGSliderFrame) = with(scope) {
        val left = start - corner.x
        val width = end - start + 2f * corner.x
        val top = cy - trackH / 2f
        drawRoundRect(trackColor, Offset(left, top), Size(width, trackH), corner)
        clipRect(right = frame.thumbX) {
            if (fillBrush != null) {
                drawRoundRect(fillBrush, Offset(left, top), Size(width, trackH), corner, alpha = alpha)
            } else {
                drawRoundRect(fillColor, Offset(left, top), Size(width, trackH), corner)
            }
        }
        val tickColor = inkColor ?: fillColor
        if (ticks && frame.steps > 0) {
            val n = frame.steps + 1
            val w = if (pen > 0f) pen * 0.7f else 1.5.dp.toPx()
            for (k in 0..n) {
                val x = start + (end - start) * k / n
                drawLine(tickColor, Offset(x, cy - tickH / 2f), Offset(x, cy + tickH / 2f), strokeWidth = w, cap = StrokeCap.Round)
            }
        }
        if (trackOutline != null && inkColor != null && stroke != null) drawPath(trackOutline, inkColor, style = stroke)
    }

    fun drawThumb(scope: DrawScope) = with(scope) {
        for (p in thumbFills) drawPath(p, thumbColor)
        if (stroke != null) for (p in thumbInk) drawPath(p, inkColor ?: thumbColor, style = stroke)
    }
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

private fun List<OGPoint>.toOpenPath(): Path = Path().apply {
    if (isEmpty()) return@apply
    moveTo(this@toOpenPath[0].x, this@toOpenPath[0].y)
    for (i in 1 until size) lineTo(this@toOpenPath[i].x, this@toOpenPath[i].y)
}
