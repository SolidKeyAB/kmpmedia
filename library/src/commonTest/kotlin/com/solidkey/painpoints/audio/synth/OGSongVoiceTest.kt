package com.solidkey.painpoints.audio.synth

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** [OGSongVoice]: the handle [OGSynthPlayer.playSong] returns drives adaptive stems on the live engine path. */
class OGSongVoiceTest {

    private val rate = 44100

    /** A looping song with one stem that only plays at intensity ≥ 0.5. */
    private val song = OGSynthSong(
        bpm = 120f,
        loop = true,
        tracks = listOf(
            OGSynthTrack(
                waveform = OGWaveform.SINE, amplitude = 0.6f, sampleRate = rate, intensity = 0.5f,
                notes = listOf(OGSynthNote(note = "A4", durationMs = 2000f)),
            ),
        ),
    )

    private fun rms(buf: FloatArray): Float {
        var sum = 0.0
        for (x in buf) sum += x.toDouble() * x
        return sqrt(sum / buf.size).toFloat()
    }

    /** Render [seconds] of stereo output from [engine]. */
    private fun render(engine: OGSynthEngine, seconds: Float): FloatArray =
        FloatArray((seconds * rate).toInt() * 2).also { engine.render(it) }

    @Test
    fun raisingIntensityOnTheHandle_fadesTheStemIn_andLoweringItFadesItOut() {
        val engine = OGSynthEngine(rate)
        val voice = engine.start(OGSongVoice(OGSynthSong.Player(song), 1f, 0f, OGSynthBus.MUSIC, 0f), rate)
        assertEquals(0f, voice.intensity)
        assertTrue(rms(render(engine, 0.3f)) < 1e-4f, "stem is silent below its intensity")

        voice.intensity = 1f
        render(engine, 0.8f) // the ~0.6 s stem fade
        assertTrue(rms(render(engine, 0.2f)) > 0.1f, "stem is audible once the intensity reaches it")

        voice.intensity = 0f
        render(engine, 0.8f)
        assertTrue(rms(render(engine, 0.2f)) < 1e-3f, "stem fades back out")
    }

    @Test
    fun theHandleIsTheSamePlayerState() {
        val player = OGSynthSong.Player(song)
        val voice = OGSongVoice(player, 1f, 0f, OGSynthBus.MUSIC, 0f)
        voice.intensity = 0.7f
        assertEquals(0.7f, player.intensity)
        player.intensity = 0.2f
        assertEquals(0.2f, voice.intensity)
    }
}
