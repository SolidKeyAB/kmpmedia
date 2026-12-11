package com.solidkey.painpoints.audio.synth

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OGSynthTest {

    // ── DSP correctness ───────────────────────────────────────────────────────

    @Test
    fun sine_samples_in_unit_range() {
        val synth = OGSynth(OGSynthSpec(waveform = OGWaveform.SINE, amplitude = 1f))
        val buf = FloatArray(1024)
        synth.read(buf)
        for (v in buf) assertTrue(v in -1f..1f, "sample out of range: $v")
    }

    @Test
    fun noise_samples_in_unit_range() {
        val synth = OGSynth(OGSynthSpec(waveform = OGWaveform.NOISE, amplitude = 1f))
        val buf = FloatArray(1024)
        synth.read(buf)
        for (v in buf) assertTrue(v in -1f..1f, "noise sample out of range: $v")
    }

    @Test
    fun square_has_no_intermediate_values_in_sustain() {
        // Long attack+decay so samples in the middle are in the sustain plateau at full level.
        val spec = OGSynthSpec(waveform = OGWaveform.SQUARE, frequency = 220f, amplitude = 1f,
            attackMs = 10f, decayMs = 0f, sustain = 1f, releaseMs = 10f, durationMs = 500f, sampleRate = 44100)
        val samples = OGSynth(spec).render()
        // Check samples in the middle (well past attack, before release) — expect near ±1, nothing in between.
        val mid = samples.slice(1000..8000)
        for (v in mid) {
            assertTrue(abs(v) > 0.9f, "square wave in sustain should be near ±1 (got $v)")
        }
    }

    @Test
    fun render_length_matches_duration() {
        val spec = OGSynthSpec(durationMs = 500f, sampleRate = 44100)
        val samples = OGSynth(spec).render()
        val expected = (500f * 44100 / 1000f).toInt()
        assertEquals(expected, samples.size, "render should produce exactly duration * sampleRate samples")
    }

    @Test
    fun render_produces_nonzero_energy() {
        val spec = OGSynthSpec(waveform = OGWaveform.SINE, frequency = 440f, amplitude = 0.8f, durationMs = 200f)
        val samples = OGSynth(spec).render()
        val rms = samples.map { it * it }.average()
        assertTrue(rms > 0.01, "rendered audio should have non-zero energy (rms=$rms)")
    }

    @Test
    fun infinite_spec_renders_empty() {
        val samples = OGSynth(OGSynthSpec(durationMs = 0f)).render()
        assertEquals(0, samples.size, "infinite spec renders nothing (use read() instead)")
    }

    // ── Envelope shape ────────────────────────────────────────────────────────

    @Test
    fun envelope_starts_near_zero_and_rises() {
        val spec = OGSynthSpec(waveform = OGWaveform.SINE, amplitude = 1f, attackMs = 50f, durationMs = 300f)
        val synth = OGSynth(spec)
        val buf = FloatArray(2048)
        synth.read(buf)
        // First sample should be small (early in attack), later sample should be larger
        assertTrue(abs(buf[0]) < abs(buf[500]), "amplitude should grow during attack")
    }

    @Test
    fun envelope_ends_near_zero() {
        val spec = OGSynthSpec(waveform = OGWaveform.SINE, frequency = 440f, amplitude = 1f,
            attackMs = 5f, decayMs = 10f, sustain = 0.8f, releaseMs = 100f, durationMs = 200f)
        val samples = OGSynth(spec).render()
        // Last sample should be very close to zero (end of release)
        assertTrue(abs(samples.last()) < 0.05f, "last sample should be near zero after release (got ${samples.last()})")
    }

    // ── OGAudioSource integration ─────────────────────────────────────────────

    @Test
    fun read_stops_at_end_and_returns_zero() {
        val spec = OGSynthSpec(durationMs = 10f, sampleRate = 44100)
        val synth = OGSynth(spec)
        val totalSamples = (10f * 44100 / 1000f).toInt()
        val bigBuf = FloatArray(totalSamples + 1000)
        val written = synth.read(bigBuf)
        assertEquals(totalSamples, written, "read should stop at totalSamples")
        assertTrue(synth.isDone, "isDone should be true after reading all samples")
        val next = synth.read(FloatArray(64))
        assertEquals(0, next, "read after isDone should return 0")
    }

    @Test
    fun reset_replays_from_start() {
        val spec = OGSynthSpec(waveform = OGWaveform.SINE, durationMs = 100f)
        val synth = OGSynth(spec)
        val first = FloatArray(256).also { synth.read(it) }
        synth.read(FloatArray(256)) // advance
        synth.reset()
        val again = FloatArray(256).also { synth.read(it) }
        assertTrue(first.contentEquals(again), "reset should replay identical samples")
    }

    // ── Codec & presets ───────────────────────────────────────────────────────

    @Test
    fun codec_round_trips() {
        val spec = OGSynthSpec(name = "rt", waveform = OGWaveform.SAW, frequency = 330f, amplitude = 0.5f)
        val back = OGSynths.decodeSpec(OGSynths.encode(spec))
        assertEquals(spec, back)
    }

    @Test
    fun codec_decodes_partial_json() {
        val spec = OGSynths.decodeSpec("""{"frequency":880,"waveform":"SQUARE"}""")
        assertEquals(880f, spec.frequency)
        assertEquals(OGWaveform.SQUARE, spec.waveform)
        assertEquals(0.8f, spec.amplitude, "omitted fields keep defaults")
    }

    @Test
    fun codec_tolerates_fences_and_prose() {
        val reply = "Here you go:\n```json\n{\"frequency\":660}\n```"
        val spec = OGSynths.decodeSpecOrNull(reply)
        assertNotNull(spec)
        assertEquals(660f, spec.frequency)
    }

    @Test
    fun codec_bad_input_is_null() {
        assertNull(OGSynths.decodeSpecOrNull("not json at all"))
    }

    @Test
    fun all_presets_exist_and_render() {
        val names = listOf("thud", "blip", "whoosh", "ding", "impact")
        for (name in names) {
            val spec = OGSynths.preset(name)
            assertNotNull(spec, "preset '$name' should exist")
            val samples = OGSynth(spec).render()
            assertTrue(samples.isNotEmpty(), "preset '$name' should render non-empty audio")
        }
    }

    @Test
    fun hum_preset_is_infinite() {
        val spec = OGSynths.preset("hum")!!
        assertEquals(0f, spec.durationMs, "hum should be an infinite loop (durationMs=0)")
        val synth = OGSynth(spec)
        assertFalse(synth.isDone, "infinite synth should never be done")
        val buf = FloatArray(4096)
        val written = synth.read(buf)
        assertEquals(4096, written, "infinite synth should fill every slot requested")
    }

    @Test
    fun unknown_preset_is_null() {
        assertNull(OGSynths.preset("definitely_not_a_preset"))
    }

    @Test
    fun prompt_contains_schema_fields() {
        val p = OGSynths.synthPrompt("a soft click")
        assertTrue(p.contains("waveform") && p.contains("attackMs") && p.contains("releaseMs"))
        assertTrue(p.contains("a soft click"))
    }
}
