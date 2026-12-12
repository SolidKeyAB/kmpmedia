package com.solidkey.painpoints.audio.synth

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OGPcmTest {

    private fun sine(n: Int, freq: Float = 440f, rate: Int = 44100) =
        FloatArray(n) { (0.5 * sin(2 * PI * freq * it / rate)).toFloat() }

    private fun rms(a: FloatArray) = sqrt(a.sumOf { (it * it).toDouble() } / a.size).toFloat()

    @Test
    fun wav_round_trips_through_encode_and_decode() {
        val src = sine(1000)
        val pcm = assertNotNull(OGWav.decode(OGWav.encode(src, 22050)))
        assertEquals(22050, pcm.sampleRate)
        assertEquals(1000, pcm.samples.size)
        for (i in src.indices) assertEquals(src[i], pcm.samples[i], 1f / 16000f)
    }

    @Test
    fun wav_decodes_stereo_float32_to_mono() {
        // Hand-built 2-channel IEEE-float WAV: L = 0.5, R = -0.25 → mono 0.125.
        val frames = 4
        val data = ByteArray(frames * 8)
        fun putF(off: Int, v: Float) { val b = v.toRawBits(); for (k in 0..3) data[off + k] = (b shr (8 * k)).toByte() }
        for (f in 0 until frames) { putF(f * 8, 0.5f); putF(f * 8 + 4, -0.25f) }
        val header = ByteArray(44)
        fun ascii(o: Int, s: String) = s.forEachIndexed { i, c -> header[o + i] = c.code.toByte() }
        fun le(o: Int, v: Int, n: Int) { for (k in 0 until n) header[o + k] = (v shr (8 * k)).toByte() }
        ascii(0, "RIFF"); le(4, 36 + data.size, 4); ascii(8, "WAVE"); ascii(12, "fmt "); le(16, 16, 4)
        le(20, 3, 2); le(22, 2, 2); le(24, 48000, 4); le(28, 48000 * 8, 4); le(32, 8, 2); le(34, 32, 2)
        ascii(36, "data"); le(40, data.size, 4)
        val pcm = assertNotNull(OGWav.decode(header + data))
        assertEquals(48000, pcm.sampleRate)
        assertEquals(frames, pcm.samples.size)
        pcm.samples.forEach { assertEquals(0.125f, it, 1e-6f) }
    }

    @Test
    fun non_wav_bytes_are_rejected_by_the_wav_parser() {
        assertNull(OGWav.decode(ByteArray(0)))
        assertNull(OGWav.decode("ID3 not a wav file at all".encodeToByteArray()))
    }

    @Test
    fun pcm_source_resamples_by_pitch_and_rate() {
        val pcm = OGPcm(sine(4410), 44100)
        fun length(pitch: Float, out: Int): Int {
            val s = OGPcmSource(pcm, out, pitch)
            val buf = FloatArray(1024)
            var total = 0
            while (true) { val n = s.read(buf); if (n == 0) break; total += n }
            return total
        }
        assertEquals(4410, length(1f, 44100))
        assertTrue(abs(length(2f, 44100) - 2205) <= 1)
        assertTrue(abs(length(1f, 48000) - 4800) <= 1, "re-targeted to the output rate")
    }

    @Test
    fun pcm_source_interpolates_smoothly_at_identity_pitch() {
        val src = sine(2000)
        val out = FloatArray(2000).also { OGPcmSource(OGPcm(src, 44100), 44100).read(it) }
        for (i in src.indices) assertEquals(src[i], out[i], 1e-6f)
    }

    @Test
    fun looping_clip_plays_until_released_then_finishes_its_pass() {
        val s = OGPcmSource(OGPcm(sine(100), 44100), 44100, loop = true)
        val buf = FloatArray(1000)
        assertEquals(1000, s.read(buf))
        assertFalse(s.isDone)
        s.noteOff()
        var total = 0
        while (true) { val n = s.read(buf); if (n == 0) break; total += n }
        assertTrue(total <= 100, "finishes the current pass only")
        assertTrue(s.isDone)
    }

    @Test
    fun pcm_plays_through_the_engine_like_a_synth_voice() {
        val engine = OGSynthEngine()
        val voice = engine.start(OGPcmSource(OGPcm(sine(2205), 44100), 44100), 44100, pan = 1f)
        val out = FloatArray(4410 * 2).also { engine.render(it, 4410) }
        val l = FloatArray(4410) { out[2 * it] }
        val r = FloatArray(4410) { out[2 * it + 1] }
        assertEquals(0f, rms(l), 1e-7f)
        assertTrue(rms(r) > 0.1f)
        assertFalse(voice.isPlaying)
    }
}
