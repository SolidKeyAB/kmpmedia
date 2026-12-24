package com.solidkey.painpoints.audio.synth

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Covers [OGSynthSpec.unison] / [OGSynthSpec.detuneCents]: default unchanged, loudness, beating, safety, codec. */
class OGSynthUnisonTest {

    /** A flat, long tone (instant attack, full sustain) so level measurements aren't shaped by the envelope. */
    private fun tone(waveform: OGWaveform, unison: Int, detune: Float, freq: Float = 220f, amp: Float = 0.3f, ms: Float = 4000f) =
        OGSynthSpec(
            waveform = waveform, frequency = freq, amplitude = amp, attackMs = 1f, decayMs = 0f, sustain = 1f,
            releaseMs = 1f, durationMs = ms, unison = unison, detuneCents = detune,
        )

    private fun rms(x: FloatArray, from: Int = 0, to: Int = x.size): Double {
        var s = 0.0
        for (i in from until to) s += x[i].toDouble() * x[i]
        return sqrt(s / (to - from))
    }

    @Test
    fun unisonOne_ignoresDetune_andRendersExactlyTheSingleOscillator() {
        for (w in listOf(OGWaveform.SINE, OGWaveform.SAW, OGWaveform.SQUARE)) {
            val plain = OGSynth(tone(w, unison = 1, detune = 0f, ms = 300f)).render()
            val detuned = OGSynth(tone(w, unison = 1, detune = 30f, ms = 300f)).render()
            assertContentEquals(plain, detuned, "$w")
        }
        // FM keeps its own modulator phase on the single-voice path.
        val bell = OGSynthSpec(fmRatio = 1.4f, fmIndex = 4f, fmIndexEnd = 0f, durationMs = 300f)
        assertContentEquals(OGSynth(bell).render(), OGSynth(bell.copy(detuneCents = 12f)).render())
    }

    @Test
    fun sameSpec_rendersIdentically_andResetReplaysTheSameSamples() {
        val spec = tone(OGWaveform.SAW, unison = 5, detune = 15f, ms = 500f)
        val a = OGSynth(spec).render()
        assertContentEquals(a, OGSynth(spec).render())
        val live = OGSynth(spec)
        val first = FloatArray(4000).also { live.read(it) }
        live.reset()
        val again = FloatArray(4000).also { live.read(it) }
        assertContentEquals(first, again)
    }

    @Test
    fun unisonKeepsTheLoudnessOfOneVoice() {
        val one = rms(OGSynth(tone(OGWaveform.SAW, unison = 1, detune = 0f)).render())
        for (n in listOf(3, 5, 7)) {
            val many = rms(OGSynth(tone(OGWaveform.SAW, unison = n, detune = 15f)).render())
            val db = 20 * log10(many / one)
            assertTrue(abs(db) < 1.0, "unison $n should match one voice within 1 dB, was $db dB")
        }
    }

    @Test
    fun twoDetunedSines_beatAtTheirDifferenceFrequency() {
        // Voices at f·r and f/r (r = 2^(c/1200)) beat at f·(r − 1/r): 440 Hz ± 50 cents → ≈ 25.4 Hz.
        val f = 440f
        val cents = 50f
        val spec = tone(OGWaveform.SINE, unison = 2, detune = cents, freq = f, ms = 2000f)
        val x = OGSynth(spec).render()
        val sr = spec.sampleRate
        val win = sr / 1000 // 1 ms windows
        val env = DoubleArray(x.size / win) { rms(x, it * win, (it + 1) * win) }
        val peak = env.max()
        var nodes = 0
        var inNode = false
        for (e in env.drop(50)) { // skip the attack
            if (!inNode && e < 0.2 * peak) { nodes++; inNode = true } else if (inNode && e > 0.5 * peak) inNode = false
        }
        val r = 2.0.pow(cents / 1200.0)
        val expected = f * (r - 1 / r) * (env.size - 50) / 1000.0
        assertEquals(expected, nodes.toDouble(), 2.0)
    }

    @Test
    fun maxUnisonAtFullAmplitude_staysInRange() {
        val x = OGSynth(tone(OGWaveform.SAW, unison = 99, detune = 40f, amp = 1f, ms = 1000f)).render()
        for (s in x) {
            assertFalse(s.isNaN())
            assertTrue(abs(s) <= 1f)
        }
    }

    @Test
    fun codec_omitsDefaults_andDecodesUnison() {
        val json = OGSynths.encode(OGSynthSpec())
        assertFalse("unison" in json || "detuneCents" in json)
        val spec = OGSynths.decodeSpec("""{"waveform":"SAW","unison":5,"detuneCents":12}""")
        assertEquals(5, spec.unison)
        assertEquals(12f, spec.detuneCents)
    }
}
