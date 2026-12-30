package com.solidkey.painpoints.motion

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A 60Hz frame clock on the test scheduler's virtual time; counts the frames it serves. */
private class FakeFrameClock(private val scheduler: TestCoroutineScheduler) : MonotonicFrameClock {
    var frames = 0
    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        delay(16)
        frames++
        return onFrame(scheduler.currentTime * 1_000_000)
    }
}

class OGFrameLoopsTest {

    @Test
    fun settlingLoop_stopsWhenSettled_andWakesOnTheCounter() = runTest {
        val clock = FakeFrameClock(testScheduler)
        val wakes = mutableIntStateOf(0)
        var alive = 3
        val job = launch(clock) {
            runFramesUntilSettled(wakeCount = { wakes.intValue }, isSettled = { alive == 0 }) { alive-- }
        }
        advanceTimeBy(1_000); runCurrent()
        assertEquals(3, clock.frames, "runs exactly until settled")
        advanceTimeBy(5_000); runCurrent()
        assertEquals(3, clock.frames, "an idle (settled) loop takes no frames")

        alive = 2
        wakes.intValue++
        Snapshot.sendApplyNotifications()
        advanceTimeBy(1_000); runCurrent()
        assertEquals(5, clock.frames, "a wake runs it again until settled")
        job.cancel()
    }

    @Test
    fun settlingLoop_runStartFiresPerRun() = runTest {
        val clock = FakeFrameClock(testScheduler)
        val wakes = mutableIntStateOf(0)
        var alive = 1
        var runs = 0
        val job = launch(clock) {
            runFramesUntilSettled({ wakes.intValue }, { alive == 0 }, onRunStart = { runs++ }) { alive-- }
        }
        advanceTimeBy(500); runCurrent()
        alive = 1
        wakes.intValue++
        Snapshot.sendApplyNotifications()
        advanceTimeBy(500); runCurrent()
        assertEquals(2, runs)
        job.cancel()
    }

    @Test
    fun timeline_sleepsThroughIdleSpans_andEndsAtInfinity() = runTest {
        val clock = FakeFrameClock(testScheduler)
        var last = -1f
        val job = launch(clock) {
            runTimeline(
                idleMsAt = { e ->
                    when {
                        e < 100f -> 0f                       // animating
                        e < 1_000f -> 1_000f - e             // static until 1000
                        e < 1_100f -> 0f                     // animating again
                        else -> Float.POSITIVE_INFINITY      // over
                    }
                },
            ) { last = it }
        }
        advanceTimeBy(10_000); runCurrent()
        assertTrue(job.isCompleted, "the loop returns once the effect is over")
        assertTrue(last >= 1_100f && last < 1_100f + 16f, "the final frame lands on the end: $last")
        // ~7 frames before 100ms, ~3 waking early before 1000ms, ~7 through 1000..1100, +1 origin;
        // a free-running loop would have taken ~70.
        assertTrue(clock.frames in 15..24, "frames: ${clock.frames}")
    }

    @Test
    fun timeline_firstFrameIsTheOrigin() = runTest {
        val clock = FakeFrameClock(testScheduler)
        val seen = mutableListOf<Float>()
        val job = launch(clock) { runTimeline(idleMsAt = { if (it >= 32f) Float.POSITIVE_INFINITY else 0f }) { seen += it } }
        advanceTimeBy(1_000); runCurrent()
        assertEquals(listOf(16f, 32f), seen)
        job.cancel()
    }
}
