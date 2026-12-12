package com.solidkey.painpoints.audio.synth

import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A 0.25 s, 440 Hz, 1/8-amplitude mono MP3 clip, made with ffmpeg for this test. */
@OptIn(ExperimentalEncodingApi::class)
private val MP3 = Base64.decode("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")

class OGAudioDecoderWebTest {
    @Test
    fun decodes_mp3_through_decodeAudioData() = runTest {
        val pcm = assertNotNull(OGAudioDecoder.decode(MP3))
        assertTrue(pcm.durationMs in 200f..340f, "duration ${pcm.durationMs}")
        val rms = sqrt(pcm.samples.sumOf { (it * it).toDouble() } / pcm.samples.size)
        assertTrue(rms in 0.07..0.11, "ffmpeg's sine is 1/8 amplitude (rms ≈ 0.088), got $rms")
    }
}
