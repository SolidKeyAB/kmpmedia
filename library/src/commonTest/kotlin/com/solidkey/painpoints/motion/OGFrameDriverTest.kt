package com.solidkey.painpoints.motion

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableFloatStateOf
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

private class Clock60(private val scheduler: TestCoroutineScheduler) : MonotonicFrameClock {
    var frames = 0
    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        delay(16)
        frames++
        return onFrame(scheduler.currentTime * 1_000_000)
    }
}

class OGFrameDriverTest {

    @Test
    fun frameLoop_passesRealDt_firstFrameZero() = runTest {
        val clock = Clock60(testScheduler)
        val dts = mutableListOf<Float>()
        val job = launch(clock) { runFrameLoop({ 0 }) { dt -> dts += dt; dts.size < 3 } }
        advanceTimeBy(1_000); runCurrent()
        assertEquals(3, dts.size)
        assertEquals(0f, dts[0])
        assertEquals(0.016f, dts[1], 1e-6f)
        assertEquals(0.016f, dts[2], 1e-6f)
        assertEquals(3, clock.frames, "stops once onFrame returns false")
        job.cancel()
    }

    @Test
    fun spring_settlesExactlyOnTarget_parks_andWakesOnNewTarget() = runTest {
        val clock = Clock60(testScheduler)
        val target = mutableFloatStateOf(1f)
        val spring = OGSpringValue(0f)
        val spec = OGSpringSpec(stiffness = 300f, dampingRatio = 0.7f)
        val job = launch(clock) {
            runFrameLoop({ target.floatValue }) { dt -> stepSpringToward(spring, target.floatValue, dt, spec, 0.001f) }
        }
        advanceTimeBy(5_000); runCurrent()
        assertEquals(1f, spring.value, "snaps exactly onto the target")
        assertEquals(0f, spring.velocity)
        val settledFrames = clock.frames
        assertTrue(settledFrames in 10..120, "settles in a sensible number of frames ($settledFrames)")
        advanceTimeBy(5_000); runCurrent()
        assertEquals(settledFrames, clock.frames, "a settled spring takes no frames")

        target.floatValue = -2f
        Snapshot.sendApplyNotifications()
        advanceTimeBy(5_000); runCurrent()
        assertEquals(-2f, spring.value)
        assertTrue(clock.frames > settledFrames, "a new target wakes it")
        job.cancel()
    }
}
