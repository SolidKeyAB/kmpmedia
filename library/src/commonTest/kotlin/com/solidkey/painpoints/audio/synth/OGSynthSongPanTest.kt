package com.solidkey.painpoints.audio.synth

import kotlin.math.sqrt
import kotlin.test.Test
import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Per-track stereo pan on [OGSynthSong]: a track's [OGSynthTrack.pan] places it in the stereo field
 * when the song is read via [OGSynthSong.Player.readStereo] (the live-playback path), while the mono
 * [OGSynthSong.Player.read] mixdown ignores pan exactly as before.
 */
class OGSynthSongPanTest {

    private val rate = 44100
    private val frames = 4096

    private fun note(name: String, ms: Float) = OGSynthNote(note = name, durationMs = ms)
    private fun rest(ms: Float) = OGSynthNote(frequency = 0f, durationMs = ms)

    private fun tone(pan: Float, resting: Boolean) = OGSynthTrack(
        waveform = OGWaveform.SINE,
        amplitude = 0.8f,
        notes = listOf(if (resting) rest(500f) else note("A4", 500f)),
        sampleRate = rate,
        pan = pan,
    )

    private fun rms(buf: FloatArray, offset: Int): Float {
        var sum = 0.0
        var i = offset
        while (i < buf.size) { sum += buf[i].toDouble() * buf[i]; i += 2 }
        return sqrt(sum / (buf.size / 2)).toFloat()
    }

    private fun renderStereo(song: OGSynthSong): FloatArray =
        FloatArray(frames * 2).also { OGSynthSong.Player(song).readStereo(it, FloatArray(frames)) }

    @Test
    fun hard_left_track_only_feeds_the_left_channel() {
        // One audible track panned hard left; a silent track on the right proves the right stays clean.
        val song = OGSynthSong(tracks = listOf(tone(pan = -1f, resting = false), tone(pan = 1f, resting = true)))
        val out = renderStereo(song)
        assertTrue(rms(out, 0) > 0.05f, "left channel should carry the left-panned tone")
        assertEquals(0f, rms(out, 1), "right channel must be silent when only a left-panned tone sounds")
    }

    @Test
    fun hard_right_track_only_feeds_the_right_channel() {
        val song = OGSynthSong(tracks = listOf(tone(pan = 1f, resting = false), tone(pan = -1f, resting = true)))
        val out = renderStereo(song)
        assertTrue(rms(out, 1) > 0.05f, "right channel should carry the right-panned tone")
        assertEquals(0f, rms(out, 0), "left channel must be silent when only a right-panned tone sounds")
    }

    @Test
    fun centre_track_feeds_both_channels_equally() {
        val song = OGSynthSong(tracks = listOf(tone(pan = 0f, resting = false)))
        val out = renderStereo(song)
        val l = rms(out, 0)
        val r = rms(out, 1)
        assertTrue(l > 0.05f && r > 0.05f, "a centred tone should sound in both channels")
        assertEquals(l, r, 1e-4f, "a centred tone should be equal in both channels")
    }

    @Test
    fun two_tracks_split_left_and_right() {
        val song = OGSynthSong(tracks = listOf(tone(pan = -1f, resting = false), tone(pan = 1f, resting = false)))
        val out = renderStereo(song)
        assertTrue(rms(out, 0) > 0.05f, "left channel should carry the left track")
        assertTrue(rms(out, 1) > 0.05f, "right channel should carry the right track")
    }

    @Test
    fun mono_mixdown_ignores_pan() {
        // The same notes, panned vs centred, must produce an identical MONO read() — pan is stereo-only.
        val panned = OGSynthSong(tracks = listOf(tone(pan = -1f, resting = false)))
        val centred = OGSynthSong(tracks = listOf(tone(pan = 0f, resting = false)))
        val a = FloatArray(frames).also { OGSynthSong.Player(panned).read(it) }
        val b = FloatArray(frames).also { OGSynthSong.Player(centred).read(it) }
        for (i in a.indices) assertEquals(a[i], b[i], 0f, "mono mixdown must not depend on pan (sample $i)")
    }
    // ---- the shipped live path: OGSynthVoice.mixInto / OGSynthEngine.render ----

    private val block = OGSynthEngine.BLOCK_FRAMES

    /** One [OGSynthVoice.mixInto] block; returns (interleaved mix, reverb send). */
    private fun mixOnce(voice: OGSynthVoice): Pair<FloatArray, FloatArray> {
        val mix = FloatArray(block * 2)
        val send = FloatArray(block)
        voice.mixInto(mix, send, FloatArray(block), FloatArray(block * 2))
        return mix to send
    }

    @Test
    fun centred_song_through_the_engine_matches_the_mono_path_exactly() {
        // A song with all-zero pans must sound exactly as it did when it was a plain mono source.
        val song = OGSynthSong(tracks = listOf(tone(pan = 0f, resting = false), tone(pan = 0f, resting = false)))
        val stereoEngine = OGSynthEngine(rate)
        val monoEngine = OGSynthEngine(rate)
        stereoEngine.start(OGSynthSong.Player(song), rate, reverb = 0.3f)
        val mono = OGSynthSong.Player(song)
        monoEngine.start(object : OGAudioSource { override fun read(out: FloatArray) = mono.read(out) }, rate, reverb = 0.3f)
        val a = FloatArray(frames * 2).also { stereoEngine.render(it) }
        val b = FloatArray(frames * 2).also { monoEngine.render(it) }
        assertTrue(a.any { it != 0f }, "the song should be audible")
        for (i in a.indices) assertEquals(b[i], a[i], 0f, "stereo path must equal the mono path at pan 0 (sample $i)")
    }

    @Test
    fun reverb_send_does_not_depend_on_track_pan() {
        val left = OGSynthVoice(OGSynthSong.Player(OGSynthSong(tracks = listOf(tone(pan = -1f, resting = false)))), reverb = 0.5f)
        val centre = OGSynthVoice(OGSynthSong.Player(OGSynthSong(tracks = listOf(tone(pan = 0f, resting = false)))), reverb = 0.5f)
        val sendLeft = mixOnce(left).second
        val sendCentre = mixOnce(centre).second
        assertTrue(sendCentre.any { it != 0f }, "the send should carry the tone")
        for (i in sendLeft.indices) assertEquals(sendCentre[i], sendLeft[i], 0f, "send must be pre-pan (sample $i)")
    }

    @Test
    fun voice_pan_is_a_master_balance_on_top_of_track_pan() {
        // Voice pan hard right silences the left channel, including a hard-left track.
        val song = OGSynthSong(tracks = listOf(tone(pan = -1f, resting = false), tone(pan = 1f, resting = false)))
        val (mix, _) = mixOnce(OGSynthVoice(OGSynthSong.Player(song), pan = 1f))
        assertEquals(0f, rms(mix, 0), "voice pan 1 must silence the left channel")
        assertTrue(rms(mix, 1) > 0.05f, "the right track should still sound")
    }

    @Test
    fun stop_fades_both_channels_to_silence() {
        val song = OGSynthSong(tracks = listOf(tone(pan = -0.5f, resting = false), tone(pan = 0.5f, resting = false)))
        val voice = OGSynthVoice(OGSynthSong.Player(song))
        mixOnce(voice)
        voice.stop()
        val (mix, _) = mixOnce(voice)   // DECLICK_SAMPLES (256) == one block: the last sample is at 1/256 gain
        assertEquals(0f, mix[mix.size - 2], 0.01f, "left must be faded out at the end of the declick")
        assertEquals(0f, mix[mix.size - 1], 0.01f, "right must be faded out at the end of the declick")
        assertTrue(!voice.isPlaying, "voice should finish after the declick")
    }

    @Test
    fun out_of_range_track_pan_is_refused() {
        assertFailsWith<IllegalArgumentException> { OGSynthSong.Player(OGSynthSong(tracks = listOf(tone(pan = 1.5f, resting = false)))) }
        assertFailsWith<IllegalArgumentException> { OGSynthSong.Player(OGSynthSong(tracks = listOf(tone(pan = Float.NaN, resting = false)))) }
    }
}
