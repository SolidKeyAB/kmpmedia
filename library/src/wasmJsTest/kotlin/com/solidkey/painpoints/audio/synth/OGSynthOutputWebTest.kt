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
        withContext(Dispatchers.Default) { delay(1500) }   // real time: the AudioContext clock must run
        assertFalse(voice.isPlaying, "the engine was pumped through the worklet until the voice ended")
        output.close()
    }
}
