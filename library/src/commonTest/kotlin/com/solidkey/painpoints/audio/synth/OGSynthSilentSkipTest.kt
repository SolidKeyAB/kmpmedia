package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Inaudible sources are advanced, not synthesized: a voice on a muted bus (no send) and a song stem
 * faded fully out skip their DSP but keep their timing, so what is heard is unchanged. Also the shared
 * reverb, which now rings out until it has decayed instead of for a fixed time.
 */
class OGSynthSilentSkipTest {

    private val rate = 44100

    /** A source the engine cannot skip (not a library type), so it is always read: the reference. */
    private class Opaque(private val inner: OGAudioSource) : OGAudioSource {
        override fun read(out: FloatArray) = inner.read(out)
    }

    private fun OGSynthEngine.stereo(frames: Int) = FloatArray(frames * 2).also { render(it, frames) }

    private fun assertBitIdentical(expected: FloatArray, actual: FloatArray, what: String) {
        val i = expected.indices.firstOrNull { expected[it].toRawBits() != actual[it].toRawBits() }
        assertEquals(null, i, "$what: first differing sample $i (${i?.let { expected[it] }} vs ${i?.let { actual[it] }})")
        assertEquals(expected.size, actual.size)
    }

    // ── OGSynth.skip ──────────────────────────────────────────────────────────

    private val plainSpecs = listOf(
        OGSynthSpec(waveform = OGWaveform.SINE, frequency = 300f, frequencyEnd = 900f, sweepCurve = OGSynthCurve.EXP,
            delayMs = 7f, durationMs = 400f, envCurve = OGSynthCurve.EXP),
        OGSynthSpec(waveform = OGWaveform.SQUARE, frequency = 220f, tremoloRate = 6f, tremoloDepth = 0.5f, durationMs = 0f),
        OGSynthSpec(waveform = OGWaveform.SAW, frequency = 110f, frequencyEnd = 55f, drive = 0.4f, durationMs = 300f),
        OGSynthSpec(waveform = OGWaveform.SINE, frequency = 440f, fmRatio = 2f, fmIndex = 3f, fmIndexEnd = 0.5f, durationMs = 500f),
    )

    @Test
    fun skipped_oscillator_resumes_sample_identical() {
        for (spec in plainSpecs) for (skip in intArrayOf(1, 300, 4410, 9000)) {
            val whole = FloatArray(skip + 2048).also { OGSynth(spec).read(it) }
            val skipped = OGSynth(spec)
            assertEquals(skip, skipped.skip(skip))
            val rest = FloatArray(2048).also { skipped.read(it) }
            assertBitIdentical(whole.copyOfRange(skip, skip + 2048), rest, "${spec.waveform} after skip $skip")
        }
    }

    @Test
    fun skip_ends_a_finite_sound_where_read_would() {
        val spec = OGSynthSpec(durationMs = 100f, delayMs = 20f)
        val read = OGSynth(spec).read(FloatArray(10_000))
        val s = OGSynth(spec)
        assertEquals(read, s.skip(10_000))
        assertTrue(s.isDone)
        val released = OGSynth(spec.copy(durationMs = 0f)).apply { skip(3000); noteOff() }
        val reference = OGSynth(spec.copy(durationMs = 0f)).apply { read(FloatArray(3000)); noteOff() }
        assertEquals(reference.read(FloatArray(100_000)), released.skip(100_000), "release length survives a skip")
    }

    @Test
    fun filtered_sound_keeps_its_timing_and_settles_back_onto_the_same_signal() {
        for (spec in listOf(
            OGSynthSpec(waveform = OGWaveform.NOISE, filter = OGSynthFilter.LOWPASS, cutoff = 2000f, resonance = 0.5f, durationMs = 0f),
            OGSynthSpec(waveform = OGWaveform.SAW, filter = OGSynthFilter.BANDPASS, cutoff = 800f, cutoffEnd = 3000f, durationMs = 2000f),
            OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 500f, durationMs = 0f),
        )) {
            val whole = FloatArray(20_000 + 8192).also { OGSynth(spec).read(it) }
            val skipped = OGSynth(spec).apply { skip(20_000) }
            val rest = FloatArray(8192).also { skipped.read(it) }
            // The filter memory was not run, so the first few ms differ; with the coefficients restored
            // the output then converges onto the never-skipped signal.
            val tail = (4096 until 8192).maxOf { abs(rest[it] - whole[20_000 + it]) }
            assertTrue(tail < 1e-5f, "${spec.waveform}/${spec.filter} still off by $tail after settling")
        }
    }

    // ── tracks, scenes, songs, PCM ────────────────────────────────────────────

    private val track = OGSynthTrack(
        waveform = OGWaveform.SQUARE, amplitude = 0.4f, ringOut = true, releaseMs = 300f,
        notes = listOf(OGSynthNote(note = "C4", durationMs = 120f), OGSynthNote(frequency = 0f, durationMs = 60f),
            OGSynthNote(note = "G4", durationMs = 200f), OGSynthNote(note = "E4", durationMs = 90f)),
    )

    @Test
    fun track_skip_matches_read_across_notes_tails_and_the_loop_point() {
        for (loop in listOf(0L, 30_000L)) {
            val whole = OGSynthTrack.Player(track, loopSamples = loop)
            val skipped = OGSynthTrack.Player(track, loopSamples = loop)
            var pos = 0
            for (n in intArrayOf(1, 777, 256, 5000, 4096, 13_000, 9999)) {
                assertEquals(whole.read(FloatArray(n)), skipped.skip(n), "same frame count at $pos")
                pos += n
            }
            val a = FloatArray(4096).also { whole.read(it) }
            val b = FloatArray(4096).also { skipped.read(it) }
            assertBitIdentical(a, b, "track (loop=$loop) after skipping $pos frames")
        }
    }

    @Test
    fun scene_and_pcm_skip_match_read() {
        val scene = OGSynthScene(layers = plainSpecs.take(2))
        val a = OGSynthScene.Player(scene).apply { read(FloatArray(5000)) }
        val b = OGSynthScene.Player(scene).apply { skip(5000) }
        assertBitIdentical(FloatArray(2048).also { a.read(it) }, FloatArray(2048).also { b.read(it) }, "scene")

        val pcm = OGPcm(FloatArray(1000) { kotlin.math.sin(it * 0.05f) }, 22050)
        val p = OGPcmSource(pcm, rate, pitch = 1.3f, loop = true).apply { read(FloatArray(3333)) }
        val q = OGPcmSource(pcm, rate, pitch = 1.3f, loop = true).apply { skip(3333) }
        assertBitIdentical(FloatArray(2048).also { p.read(it) }, FloatArray(2048).also { q.read(it) }, "pcm")
    }

    @Test
    fun faded_out_stem_is_not_heard_and_rejoins_in_time() {
        val lead = OGSynthTrack(waveform = OGWaveform.SAW, amplitude = 0.3f, pan = -0.3f,
            notes = List(8) { OGSynthNote(note = if (it % 2 == 0) "A3" else "E4", durationMs = 150f) })
        val stem = track.copy(intensity = 0.5f, pan = 0.5f)
        val withStem = OGSynthSong.Player(OGSynthSong(tracks = listOf(lead, stem), loop = true))
        val leadOnly = OGSynthSong.Player(OGSynthSong(tracks = listOf(lead), loop = true))
        // Stem out (intensity 0): skipped, so the mix is bit-identical to the song without it.
        for (k in 0 until 20) {
            val a = FloatArray(1024); val am = FloatArray(512)
            val b = FloatArray(1024); val bm = FloatArray(512)
            assertEquals(leadOnly.readStereo(b, bm), withStem.readStereo(a, am))
            assertBitIdentical(b, a, "stereo block $k")
            assertBitIdentical(bm, am, "mono block $k")
        }
        // Raised: it fades in at the right place in its pattern (as if it had been playing all along).
        withStem.intensity = 1f
        val reference = OGSynthTrack.Player(stem, loopSamples = withStem.totalSamples).apply { read(FloatArray(20 * 512)) }
        val out = FloatArray(1024); val mono = FloatArray(512)
        withStem.readStereo(out, mono)
        val leadPart = FloatArray(1024).also { leadOnly.readStereo(it, FloatArray(512)) }
        val stemPart = FloatArray(512).also { reference.read(it) }
        val step = 1f / (0.6f * rate)
        for (i in 0 until 512) {
            val expected = leadPart[2 * i + 1] + stemPart[i] * (step * (i + 1)) * ogRightGain(1f, 0.5f)
            assertEquals(expected, out[2 * i + 1], 1e-6f, "frame $i of the fade-in")
        }
    }

    // ── engine: muted buses ───────────────────────────────────────────────────

    private fun plainTrack() = OGSynthTrack.Player(track, loopSamples = 40_000L)

    /** Same scene twice: [source] as given, and wrapped so it can never be skipped. Returns both renders. */
    private fun renderPair(
        blocks: Int,
        setup: OGSynthEngine.() -> Unit,
        source: () -> OGAudioSource,
        bus: OGSynthBus,
        reverb: Float = 0f,
        each: OGSynthEngine.(Int) -> Unit = {},
    ): Pair<FloatArray, FloatArray> {
        fun run(wrap: Boolean): FloatArray {
            val e = OGSynthEngine(rate).apply(setup)
            e.start(OGSynth(OGSynthSpec(waveform = OGWaveform.SINE, frequency = 660f, amplitude = 0.4f, durationMs = 0f)), rate,
                bus = if (bus == OGSynthBus.MUSIC) OGSynthBus.SFX else OGSynthBus.MUSIC, pan = 0.4f)
            e.start(if (wrap) Opaque(source()) else source(), rate, bus = bus, reverb = reverb, pan = -0.2f)
            val out = FloatArray(blocks * 1000 * 2)
            for (k in 0 until blocks) { e.each(k); FloatArray(2000).also { e.render(it) }.copyInto(out, k * 2000) }
            return out
        }
        return run(wrap = false) to run(wrap = true)
    }

    @Test
    fun muted_music_bus_skips_its_voices_and_unmutes_in_place() {
        val (skipped, reference) = renderPair(60, { musicVolume = 0f }, ::plainTrack, OGSynthBus.MUSIC) {
            if (it == 30) musicVolume = 1f
        }
        assertBitIdentical(reference, skipped, "muted then unmuted music bus")
        assertTrue((30_500 until 60_000).any { abs(skipped[2 * it]) > 0.05f }, "the music is heard after the unmute")
    }

    @Test
    fun muted_bus_voice_with_a_reverb_send_still_feeds_the_reverb() {
        val (a, ref) = renderPair(30, { musicVolume = 0f }, ::plainTrack, OGSynthBus.MUSIC, reverb = 0.6f)
        assertBitIdentical(ref, a, "muted bus with a send")
        val dryOnly = OGSynthEngine(rate).apply {
            start(OGSynth(OGSynthSpec(waveform = OGWaveform.SINE, frequency = 660f, amplitude = 0.4f, durationMs = 0f)), rate, pan = 0.4f)
        }.stereo(30_000)
        assertTrue(a.indices.any { abs(a[it] - dryOnly[it]) > 1e-3f }, "the muted voice's reverb is audible")
    }

    @Test
    fun muted_sfx_bus_still_ducks_the_music_while_ducking_is_on() {
        fun sfx() = OGSynth(OGSynthSpec(waveform = OGWaveform.SQUARE, amplitude = 0.8f, durationMs = 0f))
        val (ducked, ref) = renderPair(20, { sfxVolume = 0f; ducking = 1f }, ::sfx, OGSynthBus.SFX)
        assertBitIdentical(ref, ducked, "muted SFX bus with ducking on")
        val (skipped, ref2) = renderPair(20, { sfxVolume = 0f }, ::sfx, OGSynthBus.SFX)
        assertBitIdentical(ref2, skipped, "muted SFX bus, ducking off")
        val tail = { x: FloatArray -> (10_000 until 20_000).maxOf { abs(x[2 * it]) } }
        assertTrue(tail(ducked) < tail(skipped) * 0.5f, "ducking still follows the muted SFX bus")
    }

    @Test
    fun one_shot_on_a_muted_bus_still_ends_on_time() {
        val engine = OGSynthEngine(rate).apply { sfxVolume = 0f }
        val v = engine.start(OGSynth(OGSynthSpec(durationMs = 100f)), rate)
        engine.stereo(4000)
        assertTrue(v.isPlaying)
        engine.stereo(1000)
        assertFalse(v.isPlaying, "a skipped voice finishes after its 100 ms like a heard one")
    }

    // ── reverb tail ───────────────────────────────────────────────────────────

    @Test
    fun reverb_is_not_decayed_while_its_input_is_still_in_flight() {
        val reverb = OGSynthReverb(rate)
        val out = FloatArray(512)
        reverb.process(FloatArray(256) { 0.5f }, out, 256)
        assertFalse(reverb.isDecayed(), "the burst is in the delay lines even before any of it comes out")
    }

    @Test
    fun decayed_reverb_has_nothing_audible_left() {
        for (size in floatArrayOf(0f, 0.6f, 1f)) for (damping in floatArrayOf(0f, 1f)) {
            val reverb = OGSynthReverb(rate).apply { this.size = size; this.damping = damping }
            val silence = FloatArray(256)
            val out = FloatArray(512)
            reverb.process(FloatArray(256) { if (it % 2 == 0) 1f else -1f }, out, 256)
            var blocks = 0
            while (!reverb.isDecayed()) { out.fill(0f); reverb.process(silence, out, 256); blocks++ }
            // Keep running what clear() would have dropped: it must stay below about -100 dBFS.
            var left = 0f
            repeat(rate * 4 / 256) {
                out.fill(0f); reverb.process(silence, out, 256)
                for (x in out) left = maxOf(left, abs(x))
            }
            assertTrue(left < 1e-5f, "size $size damping $damping: $left left after ${blocks * 256f / rate} s")
        }
    }

    @Test
    fun reverb_tail_ends_when_decayed_not_after_a_fixed_time() {
        fun idleAfterSeconds(size: Float): Float {
            val engine = OGSynthEngine(rate).apply { reverbSize = size }
            engine.start(OGSynth(OGSynthSpec(waveform = OGWaveform.SAW, amplitude = 0.9f, durationMs = 120f)), rate, reverb = 1f)
            var frames = 0
            while (!engine.isIdle && frames < 60 * rate) { engine.stereo(512); frames += 512 }
            return frames.toFloat() / rate
        }
        val normal = idleAfterSeconds(0.6f)
        assertTrue(normal < 4.5f, "the default room has died away well before the old fixed 6 s: $normal s")
        assertTrue(idleAfterSeconds(0f) < normal, "a smaller room ends sooner")
        assertTrue(idleAfterSeconds(1f) > 6f, "a big room is no longer cut off at 6 s")
    }
}
