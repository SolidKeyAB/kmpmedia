package com.solidkey.painpoints.motion

import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * The **settle / wake** frame loop shared by the event-driven views (particles, ripples): run [onFrame]
 * once per frame while [isSettled] is `false`; once it settles, park without touching the frame clock
 * until the snapshot-state value [wakeCount] changes (e.g. a spawn counter, or a target value), then run again. An
 * idle view therefore costs nothing per frame. [onRunStart] fires before each run (reset a dt baseline).
 * Call it from a `LaunchedEffect`; it never returns.
 */
internal suspend fun runFramesUntilSettled(
    wakeCount: () -> Any?,
    isSettled: () -> Boolean,
    onRunStart: () -> Unit = {},
    onFrame: (frameTimeNanos: Long) -> Unit,
): Nothing {
    while (true) {
        val seen = wakeCount()
        onRunStart()
        while (!isSettled()) withFrameNanos(onFrame)
        snapshotFlow(wakeCount).first { it != seen }
    }
}

/**
 * The frame loop of a **timeline** effect: [onFrame] receives the ms elapsed since the loop's first frame
 * (that first frame only sets the origin, so the effect starts at `0`). After each frame [idleMsAt] says
 * how long the output stays unchanged from that elapsed time: `0` = keep animating, a positive value =
 * nothing changes for that long (the loop sleeps instead of drawing identical frames, waking a little
 * early so the next change lands on the same frame it would have), and [Float.POSITIVE_INFINITY] = the
 * effect is over (the loop returns; the last frame stays drawn).
 */
internal suspend fun runTimeline(
    idleMsAt: (elapsedMs: Float) -> Float,
    onFrame: (elapsedMs: Float) -> Unit,
) {
    val start = withFrameMillis { it }
    while (true) {
        val elapsed = withFrameMillis { ms -> (ms - start).toFloat().also(onFrame) }
        val idle = idleMsAt(elapsed)
        if (idle == Float.POSITIVE_INFINITY) return
        if (idle > WAKE_LEAD_MS) delay((idle - WAKE_LEAD_MS).toLong())
    }
}

/** How early a sleeping [runTimeline] wakes before the next change: two 60Hz frames of slack. */
internal const val WAKE_LEAD_MS = 32f
