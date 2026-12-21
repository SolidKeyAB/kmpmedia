package com.solidkey.painpoints.quality

import com.solidkey.painpoints.motion.OGCloth
import com.solidkey.painpoints.motion.OGClothMeshSpec
import com.solidkey.painpoints.particle.OGParticles
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The **no per-frame allocation** gate for the simulations a game steps every frame. Garbage made
 * per frame turns into GC pauses, which read as stutter long before the average fps drops. This
 * counts the bytes the test thread allocates across many warm frames (exact on HotSpot, independent
 * of runner speed), so it is as stable on CI as on a laptop.
 *
 * Drawing is covered by `OGFrameCostTest` (wasm), because Android JVM unit tests cannot create a
 * real `Path` or shader.
 */
class OGFrameAllocationTest {

    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    /** Bytes allocated on this thread while running [frames] calls of [frame], after a warm-up. */
    private fun allocatedBytes(frames: Int = 600, frame: () -> Unit): Long {
        repeat(120) { frame() } // warm-up: first-use allocation and JIT settle
        val id = Thread.currentThread().id
        val before = threads.getThreadAllocatedBytes(id)
        repeat(frames) { frame() }
        return threads.getThreadAllocatedBytes(id) - before
    }

    /** Guards the gate itself: a meter that always reads 0 would pass everything. */
    @Test
    fun meterSeesAllocation() {
        var sink: ByteArray? = null
        val bytes = allocatedBytes { sink = ByteArray(64) }
        kotlin.test.assertTrue(bytes >= 600L * 64, "meter read $bytes B for 600 × 64 B arrays (sink=${sink?.size})")
    }

    @Test
    fun particleUpdateAllocatesNothingPerFrame() {
        val leaks = OGParticles.presets.mapNotNull { (name, spec) ->
            val system = spec.toSystem()
            val bytes = allocatedBytes { system.update(1000f / 60f) }
            if (bytes > 0) "$name: $bytes B over 600 frames" else null
        }
        assertEquals(emptyList(), leaks, "particle presets that allocate per frame")
    }

    @Test
    fun clothStepAllocatesNothingPerFrame() {
        val cloth = OGCloth(OGClothMeshSpec(wind = 0.6f))
        assertEquals(0L, allocatedBytes { cloth.step(1f / 60f, 0.25f, 0.1f, 0.75f, 0.1f) }, "OGCloth.step bytes over 600 frames")
    }
}
