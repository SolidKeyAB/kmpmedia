package com.solidkey.painpoints.fx

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.solidkey.painpoints.ai.toSpecColor
import com.solidkey.painpoints.motion.runFramesUntilSettled
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow

/**
 * Holds the active [OGTapRippleEvent]s for an [OGTapRippleView] or [Modifier.ogTapRipple].
 * Spawn new taps with [spawn]; the view culls expired events automatically each frame, and its frame
 * loop stops once the last one has faded (a spawn wakes it again).
 */
class OGTapRippleState {
    private val _events = mutableListOf<OGTapRippleEvent>()
    internal val events: List<OGTapRippleEvent> get() = _events

    /** Bumped on every [spawn]: the snapshot signal that wakes a settled view's frame loop. */
    internal var spawns by mutableIntStateOf(0)
        private set

    /** Record a tap at normalised position ([cx], [cy]), [nowMs] from [withFrameMillis]. */
    fun spawn(cx: Float, cy: Float, nowMs: Long) {
        _events += OGTapRippleEvent(cx = cx.coerceIn(0f, 1f), cy = cy.coerceIn(0f, 1f), startMs = nowMs)
        if (_events.size > 32) _events.removeAt(0)
        spawns++
    }

    internal fun cull(nowMs: Long, spec: OGTapRippleSpec) {
        // Keep events alive for all rings to finish, plus the dot fade window
        val totalMs = spec.durationMs() * (1f + spec.ringCount * spec.ringStagger) + 100f
        _events.removeAll { (nowMs - it.startMs) > totalMs }
    }
}

/** Creates and [remember]s an [OGTapRippleState]. */
@Composable
fun rememberOGTapRippleState(): OGTapRippleState = remember { OGTapRippleState() }

/**
 * Standalone Canvas that draws tap-ripple pulses. Transparent by default — place over content
 * in a [Box] to overlay the indicators. Returns the internal state so callers can [OGTapRippleState.spawn].
 *
 * Convenience overload: manages its own [OGTapRippleState].
 */
@Composable
fun OGTapRippleView(
    spec: OGTapRippleSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
): OGTapRippleState {
    val state = rememberOGTapRippleState()
    OGTapRippleView(state = state, spec = spec, modifier = modifier, playing = playing)
    return state
}

/**
 * Standalone Canvas that draws tap-ripple pulses from [state] according to [spec].
 * Drive with [OGTapRippleState.spawn] from demo / scripted input logic.
 */
@Composable
fun OGTapRippleView(
    state: OGTapRippleState,
    spec: OGTapRippleSpec,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
) {
    val s         = remember(spec) { spec.sanitized() }
    val ringColor = remember(s) { s.color.toSpecColor()    ?: Color.White }
    val dotColor  = remember(s) { s.dotColor.toSpecColor() ?: Color.White }

    val nowMs = tapRippleClock(state, s, playing)

    Canvas(modifier.clipToBounds()) {
        drawOGTapRippleFrame(s, state, nowMs.value, ringColor, dotColor)
    }
}

/**
 * The frame time (ms) [state]'s ripples are drawn at, advanced only while taps are alive: once the last
 * one is culled the loop parks until the next [OGTapRippleState.spawn], so an idle view or modifier
 * costs nothing per frame. Read the returned state in the draw phase only.
 */
@Composable
private fun tapRippleClock(state: OGTapRippleState, s: OGTapRippleSpec, playing: Boolean): State<Long> {
    val nowMs = remember { mutableLongStateOf(0L) }
    LaunchedEffect(state, s, playing) {
        if (!playing) return@LaunchedEffect
        runFramesUntilSettled(wakeCount = { state.spawns }, isSettled = { state.events.isEmpty() }) { nanos ->
            val t = nanos / 1_000_000 // the same clock as withFrameMillis
            nowMs.longValue = t
            state.cull(t, s)
        }
    }
    return nowMs
}

/**
 * Draws tap-ripple pulse rings **on top of the composable's existing content**.
 * Uses [composed] to maintain its own animation loop so it can be attached to any composable.
 *
 * Example — overlay on a demo keyboard:
 * ```
 * ChainLetterKeyboard(
 *     modifier = Modifier.ogTapRipple(tapState, OGTapRipple.FINGER),
 *     …
 * )
 * ```
 * The host is redrawn only while ripples are alive; with no taps in flight the modifier does no
 * per-frame work.
 */
fun Modifier.ogTapRipple(
    state: OGTapRippleState,
    spec: OGTapRippleSpec,
): Modifier = ogTapRipple(state, spec, playing = true)

/**
 * [ogTapRipple] with a [playing] switch: `false` freezes the ripples in flight (no frame loop at all),
 * like `OGTapRippleView(playing = false)`.
 */
fun Modifier.ogTapRipple(
    state: OGTapRippleState,
    spec: OGTapRippleSpec,
    playing: Boolean,
): Modifier = composed {
    val s         = remember(spec) { spec.sanitized() }
    val ringColor = remember(s) { s.color.toSpecColor()    ?: Color.White }
    val dotColor  = remember(s) { s.dotColor.toSpecColor() ?: Color.White }

    val nowMs = tapRippleClock(state, s, playing)

    drawWithContent {
        drawContent()
        drawOGTapRippleFrame(s, state, nowMs.value, ringColor, dotColor)
    }
}

/** Shared render function: draws all active events' rings and dots into [DrawScope]. */
fun DrawScope.drawOGTapRippleFrame(
    spec: OGTapRippleSpec,
    state: OGTapRippleState,
    nowMs: Long,
    ringColor: Color,
    dotColor: Color,
) {
    val w = size.width; val h = size.height
    if (w <= 0f || h <= 0f) return
    val minDim     = min(w, h)
    val s          = spec.sanitized()
    val strokePx   = s.lineWidth * minDim
    val maxRPx     = s.maxRadius * minDim
    val dotRPx     = s.dotRadius * minDim
    val durationMs = s.durationMs()

    for (event in state.events) {
        val cx           = event.cx * w
        val cy           = event.cy * h
        val eventAgeMs   = (nowMs - event.startMs).toFloat().coerceAtLeast(0f)

        // Centre dot — fades out over the first 35% of duration
        if (dotRPx > 0f) {
            val dotP     = (eventAgeMs / (durationMs * 0.35f)).coerceIn(0f, 1f)
            val dotAlpha = s.peakAlpha * (1f - dotP)
            if (dotAlpha > 0.01f) {
                drawCircle(
                    color  = dotColor.copy(alpha = dotAlpha),
                    radius = dotRPx,
                    center = Offset(cx, cy),
                )
            }
        }

        // Rings — each staggered by ringStagger × duration
        for (i in 0 until s.ringCount) {
            val ringStartMs = i * s.ringStagger * durationMs
            val ringAgeMs   = (eventAgeMs - ringStartMs).coerceAtLeast(0f)
            val p           = (ringAgeMs / durationMs).coerceIn(0f, 1f)
            if (p >= 1f) continue

            // Decelerated expansion: p^0.55 gives a fast initial burst that coasts outward
            val radius = maxRPx * p.toDouble().pow(0.55).toFloat()
            // Peaks early (around p≈0.1) then fades with exponential decay
            val alpha  = s.peakAlpha * (1f - p) * exp(-s.decayLambda * p)
            if (alpha < 0.012f) continue

            drawCircle(
                color  = ringColor.copy(alpha = alpha),
                radius = radius,
                center = Offset(cx, cy),
                style  = Stroke(width = strokePx),
            )
        }
    }
}
