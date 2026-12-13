package com.solidkey.painpoints.stage

import com.solidkey.painpoints.audio.synth.OGSynths
import com.solidkey.painpoints.fx.OGEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OGStageCueTest {

    private val stage = OGStage(
        durationMs = 1000L,
        cues = listOf(OGStageCue(atMs = 0L, sound = "a"), OGStageCue(atMs = 500L, sound = "b"), OGStageCue(atMs = 990L, sound = "c")),
    )

    private fun passed(from: Long, dt: Long, loop: Boolean = true) =
        buildList { stage.forEachCuePassed(from, dt, loop) { add(it.sound) } }

    @Test
    fun fires_each_cue_once_as_the_clock_passes_it() {
        assertEquals(listOf("a"), passed(0L, 16L))
        assertEquals(emptyList(), passed(16L, 16L))
        assertEquals(listOf("b"), passed(490L, 16L))
        assertEquals(emptyList(), passed(506L, 16L))
        assertEquals(emptyList(), passed(100L, 0L), "a paused clock fires nothing")
    }

    @Test
    fun looping_across_the_end_also_fires_the_next_pass_start() {
        assertEquals(listOf("c", "a"), passed(985L, 30L))
        assertEquals(listOf("c"), passed(985L, 30L, loop = false))
    }

    @Test
    fun cues_round_trip_through_the_stage_codec() {
        val decoded = OGStages.decode(OGStages.encode(stage))
        assertEquals(stage.cues, decoded.cues)
    }

    @Test
    fun built_in_event_stages_cue_real_synth_sounds() {
        for (s in listOf(OGEvents.thunderStage(), OGEvents.earthquakeStage(), OGEvents.floodStage())) {
            assertTrue(s.cues.isNotEmpty())
            for (c in s.cues) {
                val name = c.sound ?: continue
                assertTrue(OGSynths.scene(name) != null || OGSynths.preset(name) != null, "unknown sound $name")
                assertTrue(c.atMs in 0 until s.durationMs)
            }
        }
    }
}
