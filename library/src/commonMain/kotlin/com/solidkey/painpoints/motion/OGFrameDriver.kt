package com.solidkey.painpoints.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs

/**
 * Runs [onFrame] once per display frame with the seconds since the previous frame, for as long as it
 * returns `true` ("still moving"). When it returns `false` the loop parks without touching the frame
 * clock, so a settled effect costs nothing per frame, until the snapshot state read by [wake] changes
 * (a new target, a trigger counter, ...). Then it runs again. The first frame of each run gets
 * `dtSeconds = 0` (it only sets the time origin).
 *
 * This is the driver for the live steppers ([OGSpringValue], [OGFollowChain], [OGClothStrip],
 * [OGTimeRampValue]): step them in [onFrame], write the result to snapshot state, and read that state
 * in the draw phase (`graphicsLayer { }`, `drawBehind { }`) so only drawing is invalidated.
 *
 * ```kotlin
 * val ramp = remember { OGTimeRampValue(OGTimeRamp.HIT_STOP) }
 * var hits by remember { mutableIntStateOf(0) }       // on a hit: ramp.trigger(); hits++
 * val timeScale = remember { mutableFloatStateOf(1f) }
 * OGFrameLoopEffect(wake = { hits }) { dt ->
 *     ramp.update(dt)
 *     timeScale.floatValue = ramp.timeScale
 *     ramp.isActive                                    // keep running until the ramp is over
 * }
 * ```
 */
@Composable
fun OGFrameLoopEffect(wake: () -> Any?, onFrame: (dtSeconds: Float) -> Boolean) {
    val currentWake by rememberUpdatedState(wake)
    val currentOnFrame by rememberUpdatedState(onFrame)
    LaunchedEffect(Unit) { runFrameLoop({ currentWake() }) { dt -> currentOnFrame(dt) } }
}

/** The body of [OGFrameLoopEffect], callable from any coroutine with a frame clock (and from tests). */
internal suspend fun runFrameLoop(wake: () -> Any?, onFrame: (dtSeconds: Float) -> Boolean): Nothing {
    var moving = true
    var lastNanos = -1L
    runFramesUntilSettled(
        wakeCount = wake,
        isSettled = { !moving },
        onRunStart = { moving = true; lastNanos = -1L },
    ) { nanos ->
        val dt = if (lastNanos < 0L) 0f else (nanos - lastNanos) / 1_000_000_000f
        lastNanos = nanos
        moving = onFrame(dt)
    }
}

/**
 * One frame of [rememberOGSpring]: step [spring] toward [goal]; once within [threshold] (distance and
 * speed) snap exactly onto it. Returns `true` while still moving.
 */
internal fun stepSpringToward(spring: OGSpringValue, goal: Float, dt: Float, spec: OGSpringSpec, threshold: Float): Boolean {
    spring.update(goal, dt, spec)
    val settled = abs(spring.value - goal) < threshold && abs(spring.velocity) < threshold
    if (settled) spring.snapTo(goal)
    return !settled
}

/**
 * A spring-smoothed value that chases [target]: returns a reader of the current value, meant to be
 * called in the draw phase (`graphicsLayer { translationY = y() }`), so the chase only redraws and
 * never recomposes. The frame loop parks once the value is within [threshold] of the target with
 * near-zero velocity (it then snaps exactly onto the target) and wakes when [target] changes.
 *
 * [target] is read as snapshot state (pass `{ targetY }` for a state-backed `targetY`). [initial]
 * defaults to the target's first value, so the spring starts at rest. Allocation-free per frame.
 *
 * @param threshold distance (and speed per second) below which the spring counts as settled, in the
 *   value's own units: the default suits `0..1` fractions; use about `0.5f` for pixels.
 */
@Composable
fun rememberOGSpring(
    target: () -> Float,
    spec: OGSpringSpec = OGSpringSpec(),
    initial: Float? = null,
    threshold: Float = 0.001f,
): () -> Float {
    val currentTarget by rememberUpdatedState(target)
    val currentSpec by rememberUpdatedState(spec)
    val spring = remember { OGSpringValue(initial ?: target()) }
    val out = remember { mutableFloatStateOf(spring.value) }
    OGFrameLoopEffect(wake = { currentTarget() }) { dt ->
        val moving = stepSpringToward(spring, currentTarget(), dt, currentSpec, threshold)
        out.floatValue = spring.value
        moving
    }
    return remember { { out.floatValue } }
}

/**
 * A running clock: returns a reader of the seconds played so far, for driving the closed-form motion
 * (`OGSway`, `OGSceneIdle`, [OGSpring.valueAt], `OGSpriteSheet.frameAt`, ...) from the draw phase.
 * While [playing] is `false` the clock holds its time and the frame loop stops; it resumes from there.
 */
@Composable
fun rememberOGFrameTime(playing: Boolean = true): () -> Float {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var lastNanos = -1L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos >= 0L) time.floatValue += (nanos - lastNanos) / 1_000_000_000f
                lastNanos = nanos
            }
        }
    }
    return remember { { time.floatValue } }
}
