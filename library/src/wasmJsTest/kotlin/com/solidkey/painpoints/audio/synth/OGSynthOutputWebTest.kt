package com.solidkey.painpoints.audio.synth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OGSynthOutputWebTest {
    @Test
    fun web_output_streams_a_voice_to_completion() = runTest {
        val engine = OGSynthEngine()
        val output = OGSynthOutput(engine)
        val voice = engine.start(OGSynth(OGSynthSpec(durationMs = 100f, releaseMs = 20f)), 44100)
        assertTrue(output.wake(), "web audio output should start")
        // Real time: the AudioContext clock must run. Poll instead of a fixed sleep so a slow CI
        // browser just takes longer (bounded by WAIT_MS).
        withContext(Dispatchers.Default) {
            var waited = 0
            while (voice.isPlaying && waited < WAIT_MS) { delay(50); waited += 50 }
        }
        assertFalse(voice.isPlaying, "the engine was pumped through the worklet until the voice ended")
        output.close()
    }
}

/** Upper bound for the voice to finish in real time (a slow CI browser may start the clock late). */
private const val WAIT_MS = 10_000
