package com.solidkey.painpoints.audio.synth

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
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
        FloatArray(frames * 2).also { OGSynthSong.Player(song).readStereo(it) }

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
}
