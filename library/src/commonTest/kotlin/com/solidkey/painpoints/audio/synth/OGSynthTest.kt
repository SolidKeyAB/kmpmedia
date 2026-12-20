package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
        // amplitude 0.8 = the soft limiter's knee, so the plateau is untouched by limiting.
        val spec = OGSynthSpec(waveform = OGWaveform.SQUARE, frequency = 220f, amplitude = 0.8f,
            attackMs = 10f, decayMs = 0f, sustain = 1f, releaseMs = 10f, durationMs = 500f, sampleRate = 44100)
        val samples = OGSynth(spec).render()
        // In the sustain plateau a square sits at ±1 except the 2 PolyBLEP-smoothed samples per edge.
        val mid = samples.slice(1000..8000)
        val edges = mid.count { abs(it) < 0.72f }
        val cycles = 7001 * 220 / 44100   // ≈ 35 cycles → 2 edges each
        assertTrue(edges <= cycles * 2 * 2 + 4, "only edge samples may be intermediate (got $edges)")
        assertTrue(mid.count { abs(it) > 0.79f } > mid.size * 0.9, "square should mostly sit at ±amplitude")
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

    // ── Frequency sweep ───────────────────────────────────────────────────────

    @Test
    fun frequency_sweep_produces_different_pitch_at_start_and_end() {
        // With a dramatic sweep 220→1760Hz we expect the dominant frequency content to shift.
        // Check via zero-crossing rate — higher pitch = more zero crossings per unit time.
        val spec = OGSynthSpec(waveform = OGWaveform.SINE, frequency = 220f, frequencyEnd = 1760f,
            amplitude = 1f, attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 1f, durationMs = 1000f)
        val samples = OGSynth(spec).render()
        fun zeroCrossings(slice: FloatArray): Int {
            var count = 0
            for (i in 1 until slice.size) if (slice[i - 1] < 0f && slice[i] >= 0f) count++
            return count
        }
        val window = 1024
        val early = zeroCrossings(samples.sliceArray(0 until window))
        val late = zeroCrossings(samples.sliceArray(samples.size - window until samples.size))
        assertTrue(late > early * 2, "late pitch ($late zc) should be much higher than early ($early zc) for 220→1760Hz sweep")
    }

    @Test
    fun no_sweep_when_frequencyEnd_negative() {
        val spec = OGSynthSpec(waveform = OGWaveform.SINE, frequency = 440f, frequencyEnd = -1f,
            amplitude = 1f, durationMs = 500f)
        val samples = OGSynth(spec).render()
        val window = 4096  // ~41 cycles at 440 Hz, so ±1 crossing quantisation stays well under 20%
        fun zeroCrossings(slice: FloatArray): Int {
            var c = 0; for (i in 1 until slice.size) if (slice[i-1] < 0f && slice[i] >= 0f) c++; return c
        }
        val early = zeroCrossings(samples.sliceArray(100 until 100 + window))
        val late = zeroCrossings(samples.sliceArray(samples.size - window until samples.size))
        // Within ±20% — no significant pitch change
        assertTrue(abs(late - early).toFloat() / early < 0.2f,
            "without sweep, zero-crossing rate should be stable (early=$early late=$late)")
    }

    // ── Tremolo ───────────────────────────────────────────────────────────────

    @Test
    fun tremolo_modulates_amplitude() {
        val spec = OGSynthSpec(waveform = OGWaveform.SINE, frequency = 440f, amplitude = 1f,
            attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 1f, durationMs = 500f,
            tremoloRate = 10f, tremoloDepth = 1f)   // deep 10Hz tremolo
        val samples = OGSynth(spec).render()
        // Peak amplitude should vary — min abs significantly lower than max abs
        val mid = samples.sliceArray(1000..samples.size - 1000)
        val maxAbs = mid.maxOf { abs(it) }
        val minAbs = mid.minOf { abs(it) }
        assertTrue(maxAbs > 0.5f, "peak amplitude should reach above 0.5 (got $maxAbs)")
        assertTrue(minAbs < 0.05f, "tremolo depth=1 should silence the signal at trough (got $minAbs)")
    }

    @Test
    fun no_tremolo_when_rate_is_zero() {
        val specWith = OGSynthSpec(waveform = OGWaveform.SINE, frequency = 440f, amplitude = 0.8f,
            attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 1f, durationMs = 200f,
            tremoloRate = 0f, tremoloDepth = 0.9f)
        val specWithout = specWith.copy(tremoloDepth = 0f)
        val withTremolo = OGSynth(specWith).render()
        val withoutTremolo = OGSynth(specWithout).render()
        // With rate=0 tremolo should have no effect regardless of depth
        assertTrue(withTremolo.contentEquals(withoutTremolo), "tremoloRate=0 should produce identical output to no tremolo")
    }

    // ── OGSynthScene ──────────────────────────────────────────────────────────

    @Test
    fun scene_mixes_layers() {
        val spec1 = OGSynthSpec(waveform = OGWaveform.SINE, frequency = 440f, amplitude = 0.5f,
            attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 1f, durationMs = 100f)
        val spec2 = OGSynthSpec(waveform = OGWaveform.SINE, frequency = 880f, amplitude = 0.5f,
            attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 1f, durationMs = 100f)
        val scene = OGSynthScene(layers = listOf(spec1, spec2))
        val player = OGSynthScene.Player(scene)
        val buf = FloatArray(4096)
        val n = player.read(buf)
        assertTrue(n > 0, "scene player should produce samples")
        assertTrue(buf.take(n).any { abs(it) > 0.01f }, "mixed output should have energy")
    }

    @Test
    fun scene_isDone_when_all_finite_layers_done() {
        val spec = OGSynthSpec(durationMs = 10f, sampleRate = 44100)
        val scene = OGSynthScene(layers = listOf(spec))
        val player = OGSynthScene.Player(scene)
        val buf = FloatArray(10000)
        player.read(buf)
        assertTrue(player.isDone, "scene player should be done after all finite layers exhausted")
    }

    @Test
    fun all_scene_presets_exist_and_render() {
        val names = listOf("rain", "thunder", "fire", "hurricane", "explosion", "magic", "powerup_full", "glass_shatter")
        for (name in names) {
            val scene = OGSynths.scene(name)
            assertNotNull(scene, "scene preset '$name' should exist")
            assertTrue(scene.layers.isNotEmpty(), "scene '$name' should have at least one layer")
        }
    }

    @Test
    fun new_spec_presets_exist() {
        val names = listOf("thunder_crack", "powerup", "sword_swing", "wind_gust", "rain_drip", "horror_drone")
        for (name in names) {
            assertNotNull(OGSynths.preset(name), "preset '$name' should exist")
        }
    }

    @Test
    fun scene_codec_round_trips() {
        val scene = OGSynths.scene("magic")!!
        val back = OGSynths.decodeScene(OGSynths.encode(scene))
        assertEquals(scene, back)
    }

    @Test
    fun scene_prompt_contains_schema() {
        val p = OGSynths.scenePrompt("a haunted house atmosphere")
        assertTrue(p.contains("layers") && p.contains("tremoloRate") && p.contains("frequencyEnd"))
        assertTrue(p.contains("haunted house"))
    }

    // ── OGSynthAuthoring ──────────────────────────────────────────────────────

    @Test
    fun authoring_promptFor_includes_instruction() {
        val p = OGSynthAuthoring.promptFor("a raging thunderstorm")
        assertTrue(p.contains("layers") && p.contains("frequencyEnd"))
        assertTrue(p.contains("raging thunderstorm"))
    }

    @Test
    fun authoring_fromReply_decodes_valid_json() {
        val json = """{"name":"boom","layers":[{"waveform":"NOISE","frequency":200,"amplitude":0.6,"durationMs":500}]}"""
        val scene = OGSynthAuthoring.fromReply(json)
        assertNotNull(scene)
        assertEquals("boom", scene.name)
        assertEquals(1, scene.layers.size)
    }

    @Test
    fun authoring_fromReply_returns_null_for_junk() {
        assertNull(OGSynthAuthoring.fromReply("not json at all"))
    }

    @Test
    fun authoring_fromReply_returns_null_for_empty_layers() {
        assertNull(OGSynthAuthoring.fromReply("""{"name":"empty","layers":[]}"""))
    }

    @Test
    fun authoring_modelAuthor_uses_model_reply() = runTest {
        val fakeModel = OGSynthModel { _ ->
            """{"name":"custom","layers":[{"waveform":"SINE","frequency":660,"amplitude":0.5,"durationMs":400}]}"""
        }
        val author = OGSynthAuthoring.modelAuthor(fakeModel)
        
        val result = author.author("a custom sound")
        assertEquals("custom", result.name)
    }

    @Test
    fun authoring_resilient_falls_back_on_bad_model() = runTest {
        val badModel = OGSynthModel { _ -> "not json at all" }
        val author = OGSynthAuthoring.resilient(badModel, OGOfflineSynthAuthor())
        
        val result = author.author("explosion")
        assertTrue(result.layers.isNotEmpty(), "resilient should fall back to offline scene")
    }

    @Test
    fun authoring_resilient_falls_back_on_throwing_model() = runTest {
        val throwingModel = OGSynthModel { _ -> throw RuntimeException("network error") }
        val author = OGSynthAuthoring.resilient(throwingModel, OGOfflineSynthAuthor())
        
        val result = author.author("fire")
        assertTrue(result.layers.isNotEmpty())
    }

    // ── OGOfflineSynthAuthor ──────────────────────────────────────────────────

    @Test
    fun offline_author_rain() {
        val scene = OGOfflineSynthAuthor().direct("heavy rain shower")
        assertEquals("rain", scene.name)
        assertTrue(scene.layers.isNotEmpty())
    }

    @Test
    fun offline_author_thunder() {
        val scene = OGOfflineSynthAuthor().direct("a thunderclap overhead")
        assertEquals("thunder", scene.name)
    }

    @Test
    fun offline_author_fire() {
        val scene = OGOfflineSynthAuthor().direct("crackling fire in the hearth")
        assertEquals("fire", scene.name)
    }

    @Test
    fun offline_author_hurricane() {
        val scene = OGOfflineSynthAuthor().direct("hurricane wind")
        assertEquals("hurricane", scene.name)
    }

    @Test
    fun offline_author_explosion() {
        val scene = OGOfflineSynthAuthor().direct("a massive explosion")
        assertEquals("explosion", scene.name)
    }

    @Test
    fun offline_author_magic() {
        val scene = OGOfflineSynthAuthor().direct("mystical magic spell")
        assertEquals("magic", scene.name)
    }

    @Test
    fun offline_author_powerup() {
        val scene = OGOfflineSynthAuthor().direct("player power-up boost")
        assertEquals("powerup_full", scene.name)
    }

    @Test
    fun offline_author_glass_shatter() {
        val scene = OGOfflineSynthAuthor().direct("glass shatter")
        assertEquals("glass_shatter", scene.name)
    }

    @Test
    fun offline_author_sword() {
        val scene = OGOfflineSynthAuthor().direct("sword slash")
        assertEquals("sword_swing", scene.name)
        assertEquals(1, scene.layers.size)
    }

    @Test
    fun offline_author_unknown_produces_ambient_fallback() {
        val scene = OGOfflineSynthAuthor().direct("some completely unknown event xyzzy")
        assertTrue(scene.layers.isNotEmpty(), "unknown instruction must still produce a scene")
        // fallback is an ambient noise loop
        assertEquals(0f, scene.layers[0].durationMs, "fallback should be a loop (durationMs=0)")
    }

    @Test
    fun offline_author_is_deterministic() {
        val a = OGOfflineSynthAuthor().direct("heavy rain shower")
        val b = OGOfflineSynthAuthor().direct("heavy rain shower")
        assertEquals(a, b, "same instruction must yield identical scene")
    }

    // ── OGSynthNote / OGSynthNotes ────────────────────────────────────────────

    @Test
    fun note_frequencies_are_in_expected_range() {
        assertTrue(OGSynthNotes.A4 in 439f..441f, "A4 should be ~440Hz (got ${OGSynthNotes.A4})")
        assertTrue(OGSynthNotes.C4 in 261f..262f, "C4 should be ~261.63Hz (got ${OGSynthNotes.C4})")
        assertTrue(OGSynthNotes.C5 > OGSynthNotes.C4, "C5 should be an octave above C4")
        assertTrue(OGSynthNotes.C5 / OGSynthNotes.C4 in 1.99f..2.01f, "octave ratio should be 2.0")
    }

    // ── OGSynthTrack ──────────────────────────────────────────────────────────

    @Test
    fun track_renders_notes_in_sequence() {
        val track = OGSynthTrack(
            waveform = OGWaveform.SINE, amplitude = 0.6f,
            attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 1f,
            notes = listOf(
                OGSynthNote(440f, 100f),
                OGSynthNote(880f, 100f),
            ),
            sampleRate = 44100,
        )
        val samples = track.render()
        val expected = (200f * 44100 / 1000f).toInt()
        assertEquals(expected, samples.size, "track render should concatenate all note lengths")
    }

    @Test
    fun track_rest_produces_silence() {
        val track = OGSynthTrack(
            notes = listOf(OGSynthNote(0f, 100f)),
            sampleRate = 44100,
        )
        val samples = track.render()
        assertTrue(samples.all { it == 0f }, "rest note should produce silence")
    }

    @Test
    fun track_total_duration_matches_sum_of_notes() {
        val track = OGSynthTrack(
            notes = listOf(OGSynthNote(440f, 100f), OGSynthNote(0f, 50f), OGSynthNote(880f, 200f))
        )
        assertEquals(350f, track.totalDurationMs(), 0.001f, "totalDurationMs should be sum of notes")
    }

    @Test
    fun track_renders_nonzero_energy() {
        val track = OGSynthTrack(
            waveform = OGWaveform.SINE, amplitude = 0.6f,
            notes = listOf(OGSynthNote(440f, 200f)),
        )
        val samples = track.render()
        val rms = samples.map { it * it }.average()
        assertTrue(rms > 0.01, "rendered track should have non-zero energy")
    }

    // ── OGSynthSong ───────────────────────────────────────────────────────────

    @Test
    fun song_mixes_tracks() {
        val song = OGSynthSong(
            tracks = listOf(
                OGSynthTrack(waveform = OGWaveform.SINE, amplitude = 0.4f,
                    attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 1f,
                    notes = listOf(OGSynthNote(440f, 200f))),
                OGSynthTrack(waveform = OGWaveform.SINE, amplitude = 0.4f,
                    attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 1f,
                    notes = listOf(OGSynthNote(880f, 200f))),
            )
        )
        val samples = song.render()
        assertTrue(samples.isNotEmpty(), "song render should produce samples")
        assertTrue(samples.any { abs(it) > 0.01f }, "mixed output should have energy")
    }

    @Test
    fun song_render_length_matches_longest_track() {
        val song = OGSynthSong(
            tracks = listOf(
                OGSynthTrack(notes = listOf(OGSynthNote(440f, 100f))),
                OGSynthTrack(notes = listOf(OGSynthNote(880f, 300f))),
            )
        )
        val expected = (300f * song.sampleRate / 1000f).toInt()
        assertEquals(expected, song.render().size, "song length should match the longest track")
    }

    @Test
    fun song_player_isDone_after_reading_all() {
        val song = OGSynthSong(tracks = listOf(
            OGSynthTrack(notes = listOf(OGSynthNote(440f, 10f)), sampleRate = 44100)
        ))
        val player = OGSynthSong.Player(song)
        player.read(FloatArray(10000))
        assertTrue(player.isDone, "song player should be done after reading all samples")
    }

    @Test
    fun song_player_reset_replays() {
        val song = OGSynthSong(tracks = listOf(
            OGSynthTrack(waveform = OGWaveform.SINE,
                notes = listOf(OGSynthNote(440f, 100f)))
        ))
        val player = OGSynthSong.Player(song)
        val first = FloatArray(1024).also { player.read(it) }
        player.reset()
        val again = FloatArray(1024).also { player.read(it) }
        assertTrue(first.contentEquals(again), "reset should replay identical samples")
    }

    // ── Song codec & presets ──────────────────────────────────────────────────

    @Test
    fun song_codec_round_trips() {
        val song = OGSynths.song("victory_fanfare")!!
        val back = OGSynths.decodeSong(OGSynths.encode(song))
        assertEquals(song, back)
    }

    @Test
    fun all_song_presets_exist_and_render() {
        val names = listOf("victory_fanfare", "game_over", "item_pickup", "creepy_theme", "boss_intro")
        for (name in names) {
            val song = OGSynths.song(name)
            assertNotNull(song, "song preset '$name' should exist")
            assertTrue(song.tracks.isNotEmpty(), "song '$name' should have at least one track")
            val samples = song.render()
            assertTrue(samples.isNotEmpty(), "song '$name' should render non-empty audio")
        }
    }

    @Test
    fun song_prompt_teaches_note_names_and_beats() {
        val p = OGSynths.songPrompt("a cheerful melody")
        assertTrue(p.contains("\"note\"") && p.contains("\"beats\"") && p.contains("\"bpm\""))
        // the worked example inside the prompt must itself decode into a valid song
        val example = p.substringAfter("Example").substringAfter("\n").substringBefore("\n\n")
        val song = OGSynthAuthoring.songFromReply(example)
        assertNotNull(song, "prompt example should decode: $example")
        assertTrue(p.contains("tracks") && p.contains("notes"))
        assertTrue(p.contains("cheerful melody"))
    }

    @Test
    fun unknown_song_preset_is_null() {
        assertNull(OGSynths.song("definitely_not_a_song"))
    }

    // ── OGOfflineSynthAuthor — song ───────────────────────────────────────────

    @Test
    fun offline_song_victory() {
        val song = OGOfflineSynthAuthor().directSong("victory fanfare!")
        assertEquals("victory_fanfare", song.name)
    }

    @Test
    fun offline_song_game_over() {
        val song = OGOfflineSynthAuthor().directSong("game over")
        assertEquals("game_over", song.name)
    }

    @Test
    fun offline_song_item_pickup() {
        val song = OGOfflineSynthAuthor().directSong("coin pickup")
        assertEquals("item_pickup", song.name)
    }

    @Test
    fun offline_song_boss() {
        val song = OGOfflineSynthAuthor().directSong("boss enters the arena")
        assertEquals("boss_intro", song.name)
    }

    @Test
    fun offline_song_unknown_produces_fallback() {
        val song = OGOfflineSynthAuthor().directSong("completely unknown xyzzy event")
        assertTrue(song.tracks.isNotEmpty(), "unknown instruction must still produce a song")
    }

    @Test
    fun offline_song_as_author_interface_works() = runTest {
        val author = OGOfflineSynthAuthor().asSongAuthor()
        
        val result = author.author("victory fanfare!")
        assertEquals("victory_fanfare", result.name)
    }

    @Test
    fun authoring_resilient_song_uses_model() = runTest {
        val fakeModel = OGSynthModel { _ ->
            """{"name":"test","tracks":[{"waveform":"SINE","amplitude":0.4,"notes":[{"frequency":440,"durationMs":200}]}]}"""
        }
        val author = OGSynthAuthoring.resilientSong(fakeModel)
        
        val result = author.author("any sound")
        assertEquals("test", result.name)
    }

    @Test
    fun authoring_resilient_song_falls_back_on_bad_model() = runTest {
        val badModel = OGSynthModel { _ -> "not json" }
        val author = OGSynthAuthoring.resilientSong(badModel)
        
        val result = author.author("victory")
        assertTrue(result.tracks.isNotEmpty())
    }

    // ── Fable review fixes ────────────────────────────────────────────────────

    private fun zeroCrossingsOf(buf: FloatArray): Int =
        (1 until buf.size).count { (buf[it - 1] < 0f) != (buf[it] < 0f) }

    private fun rms(buf: FloatArray): Float = sqrt(buf.sumOf { (it * it).toDouble() } / buf.size).toFloat()

    private fun sustainedNoise(cutoff: Float): FloatArray {
        val buf = FloatArray(44100)
        OGSynth(OGSynthSpec(waveform = OGWaveform.NOISE, frequency = cutoff, amplitude = 1f,
            attackMs = 1f, decayMs = 0f, sustain = 1f, durationMs = 0f)).read(buf)
        return buf
    }

    @Test
    fun noise_frequency_sets_its_colour() {
        val dark = sustainedNoise(80f)
        val bright = sustainedNoise(8000f)
        assertTrue(zeroCrossingsOf(dark) * 5 < zeroCrossingsOf(bright),
            "80 Hz noise should cross zero far less often than 8 kHz noise")
    }

    @Test
    fun noise_loudness_does_not_collapse_at_low_cutoff() {
        val dark = rms(sustainedNoise(60f))
        val bright = rms(sustainedNoise(10000f))
        assertTrue(dark > bright * 0.5f && dark < bright * 2f, "rms dark=$dark bright=$bright")
    }

    private class Constant(private val v: Float) : OGAudioSource {
        override fun read(out: FloatArray): Int { out.fill(v); return out.size }
    }

    @Test
    fun mixer_sums_plainly_and_leaves_limiting_to_the_master() {
        fun mix(vararg v: Float) = FloatArray(4).also { OGSynthMixer(v.map { Constant(it) }).read(it) }[0]
        assertEquals(0.8f, mix(0.8f, 0.8f, -0.8f), 1e-5f)
        assertEquals(0.8f, mix(-0.8f, 0.8f, 0.8f), 1e-5f)
        assertEquals(1.6f, mix(0.8f, 0.8f), 1e-5f, "no stacked limiting inside a scene/song")
    }

    @Test
    fun resilient_rethrows_cancellation() = runTest {
        val cancelled = OGSynthModel { _ -> throw CancellationException("cancelled") }
        assertFailsWith<CancellationException> {
            OGSynthAuthoring.resilient(cancelled).author("rain")
        }
        assertFailsWith<CancellationException> {
            OGSynthAuthoring.resilientSong(cancelled).author("victory")
        }
    }

    @Test
    fun short_sound_still_fades_out_instead_of_cutting_mid_attack() {
        val samples = OGSynth(OGSynthSpec(waveform = OGWaveform.SINE, amplitude = 1f,
            attackMs = 50f, decayMs = 0f, releaseMs = 100f, durationMs = 20f)).render()
        assertTrue(rms(samples) > 0.01f, "sound should be audible")
        assertTrue(abs(samples.last()) < 0.02f, "tail should be released, got ${samples.last()}")
    }

    @Test
    fun noteOff_releases_an_infinite_spec_from_its_current_level() {
        val synth = OGSynth(OGSynthSpec(waveform = OGWaveform.SINE, amplitude = 1f,
            attackMs = 5f, decayMs = 0f, sustain = 1f, releaseMs = 50f, durationMs = 0f))
        synth.read(FloatArray(4410))
        assertFalse(synth.isDone)
        synth.noteOff()
        val tail = FloatArray(10_000)
        val n = synth.read(tail)
        assertEquals((50f * 44100 / 1000f).toInt(), n, "release length")
        assertTrue(synth.isDone)
        assertTrue(tail.take(200).maxOf { abs(it) } > 0.8f, "release starts from the sustained level")
        assertTrue(abs(tail[n - 1]) < 0.01f, "ends at silence")
    }

    @Test
    fun scene_render_fades_looping_layers_at_the_end() {
        val scene = OGSynthScene(layers = listOf(
            OGSynthSpec(waveform = OGWaveform.SINE, amplitude = 0.5f, releaseMs = 100f, durationMs = 0f),
            OGSynthSpec(waveform = OGWaveform.SINE, frequency = 660f, amplitude = 0.3f, durationMs = 400f),
        ))
        val samples = scene.render()
        assertEquals((400f * 44100 / 1000f).toInt(), samples.size)
        assertTrue(abs(samples.last()) < 0.02f, "looping layer should be released, got ${samples.last()}")
    }

    @Test
    fun mixed_sample_rates_are_rejected() {
        val scene = OGSynthScene(layers = listOf(OGSynthSpec(sampleRate = 44100), OGSynthSpec(sampleRate = 22050)))
        assertFailsWith<IllegalArgumentException> { OGSynthScene.Player(scene) }
        assertNull(OGSynthAuthoring.fromReply(OGSynths.encode(scene)))
        val song = OGSynthSong(tracks = listOf(
            OGSynthTrack(notes = listOf(OGSynthNote()), sampleRate = 44100),
            OGSynthTrack(notes = listOf(OGSynthNote()), sampleRate = 48000),
        ))
        assertFailsWith<IllegalArgumentException> { OGSynthSong.Player(song) }
        assertNull(OGSynthAuthoring.songFromReply(OGSynths.encode(song)))
    }

    @Test
    fun note_names_resolve_to_equal_temperament() {
        assertEquals(440f, OGSynthNotes.frequencyOf("A4"), 0.01f)
        assertEquals(OGSynthNotes.Cs4, OGSynthNotes.frequencyOf("C#4"), 0.01f)
        assertEquals(OGSynthNotes.Cs4, OGSynthNotes.frequencyOf("Db4"), 0.01f)
        assertEquals(OGSynthNotes.Cs4, OGSynthNotes.frequencyOf("Cs4"), 0.01f)
        assertEquals(OGSynthNotes.Bb3, OGSynthNotes.frequencyOf("Bb3"), 0.01f)
        assertEquals(OGSynthNotes.C6, OGSynthNotes.frequencyOf("c6"), 0.01f)
        assertEquals(0f, OGSynthNotes.frequencyOf("rest"))
        assertFailsWith<IllegalArgumentException> { OGSynthNotes.frequencyOf("H4") }
        assertEquals(OGSynthNotes.E4, OGSynthNote(frequency = 1f, note = "E4").resolvedFrequency(), 0.01f)
    }

    @Test
    fun beats_resolve_against_bpm_and_tracks_end_on_the_same_sample() {
        val song = OGSynthSong(bpm = 120f, tracks = listOf(
            OGSynthTrack(notes = List(3) { OGSynthNote(note = "C4", beats = 1f / 3f) }),
            OGSynthTrack(notes = listOf(OGSynthNote(note = "C3", beats = 1f))),
        ))
        assertEquals(500f, song.totalDurationMs, 0.01f)
        val players = song.tracks.map { OGSynthTrack.Player(it, song.bpm) }
        assertEquals(players[0].totalSamples, players[1].totalSamples)
        assertEquals(22050, song.render().size)
    }

    @Test
    fun beats_without_bpm_or_bad_note_names_are_not_playable() {
        val noBpm = """{"tracks":[{"notes":[{"note":"C4","beats":1}]}]}"""
        assertNull(OGSynthAuthoring.songFromReply(noBpm))
        val badName = """{"bpm":120,"tracks":[{"notes":[{"note":"X9","beats":1}]}]}"""
        assertNull(OGSynthAuthoring.songFromReply(badName))
    }

    @Test
    fun song_player_streams_in_small_chunks_same_as_render() {
        val song = OGSynths.song("victory_fanfare")!!
        val whole = song.render()
        val player = OGSynthSong.Player(song)
        val streamed = FloatArray(whole.size)
        val chunk = FloatArray(333)
        var off = 0
        while (true) {
            val n = player.read(chunk)
            if (n == 0) break
            chunk.copyInto(streamed, off, 0, n)
            off += n
        }
        assertEquals(whole.size, off)
        // render() soft-limits the finished mix once; the stream is the raw sum.
        for (i in whole.indices) assertEquals(whole[i], ogSoftClip(streamed[i]), 1e-6f)
    }

    @Test
    fun wav_header_and_size() {
        val wav = OGWav.encode(FloatArray(10) { 0.5f }, 22050)
        assertEquals(44 + 20, wav.size)
        assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
        assertEquals("WAVE", wav.copyOfRange(8, 12).decodeToString())
        val rate = (wav[24].toInt() and 0xff) or ((wav[25].toInt() and 0xff) shl 8) or
            ((wav[26].toInt() and 0xff) shl 16)
        assertEquals(22050, rate)
        assertEquals(0, OGWav.encode(FloatArray(0), 44100).size)
    }

    // ── Streaming engine (A7) ─────────────────────────────────────────────────

    private fun blip(ms: Float = 50f) = OGSynth(OGSynthSpec(waveform = OGWaveform.SINE, amplitude = 0.5f,
        attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 5f, durationMs = ms))

    /** Render [frames] frames of interleaved stereo. */
    private fun OGSynthEngine.stereo(frames: Int) = FloatArray(frames * 2).also { render(it, frames) }

    private fun OGSynthEngine.pump(samples: Int) {
        val block = FloatArray(512 * 2)
        repeat(samples / 512 + 1) { render(block) }
    }

    private fun FloatArray.channel(c: Int) = FloatArray(size / 2) { this[2 * it + c] }

    @Test
    fun engine_plays_voices_concurrently() {
        val engine = OGSynthEngine()
        val a = engine.start(blip(), 44100)
        val b = engine.start(blip(), 44100)
        val block = engine.stereo(512)
        assertEquals(2, engine.activeVoices)
        assertTrue(a.isPlaying && b.isPlaying, "second sound must not cut the first")
        val single = OGSynthEngine().apply { start(blip(), 44100) }.stereo(512)
        assertTrue(rms(block) > rms(single) * 1.5f, "two voices should be louder than one")
    }

    @Test
    fun centre_pan_plays_the_mono_source_unchanged_in_both_channels() {
        val engine = OGSynthEngine().apply { start(blip(), 44100) }
        val lat = engine.latencyFrames
        val out = engine.stereo(1000 + lat)
        val mono = FloatArray(1000).also { blip().read(it) }
        for (i in 0 until lat) assertEquals(0f, out[2 * i], "limiter look-ahead delay is silent")
        for (i in 0 until 1000) {
            assertEquals(mono[i], out[2 * (i + lat)], 1e-6f)
            assertEquals(mono[i], out[2 * (i + lat) + 1], 1e-6f)
        }
    }

    @Test
    fun pan_and_volume_shape_the_channels() {
        val left = OGSynthEngine().apply { start(blip(), 44100, pan = -1f) }.stereo(512)
        assertTrue(rms(left.channel(0)) > 0.1f)
        assertEquals(0f, rms(left.channel(1)), 1e-6f)
        val quiet = OGSynthEngine().apply { start(blip(), 44100, volume = 0.5f) }.stereo(512)
        val full = OGSynthEngine().apply { start(blip(), 44100) }.stereo(512)
        assertEquals(rms(full.channel(0)) * 0.5f, rms(quiet.channel(0)), 1e-3f)
    }

    @Test
    fun live_pan_change_ramps_without_a_jump() {
        val engine = OGSynthEngine()
        val loop = engine.start(OGSynth(OGSynthSpec(amplitude = 0.5f, sustain = 1f, durationMs = 0f)), 44100)
        engine.pump(4410)
        loop.pan = 1f
        val l = engine.stereo(OGSynthEngine.BLOCK_FRAMES * 2).channel(0)
        // A 440 Hz sine at 0.5 moves < 0.032 per sample; a hard gain switch would jump far more.
        var maxStep = 0f
        for (i in 1 until l.size) maxStep = maxOf(maxStep, abs(l[i] - l[i - 1]))
        assertTrue(maxStep < 0.04f, "left channel should ramp, max step $maxStep")
        val after = engine.stereo(OGSynthEngine.BLOCK_FRAMES).channel(0)
        assertEquals(0f, rms(after), 1e-6f)
    }

    @Test
    fun master_limiter_keeps_a_pile_of_loud_voices_under_the_ceiling() {
        val engine = OGSynthEngine()
        repeat(12) { engine.start(OGSynth(OGSynthSpec(frequency = 200f + it * 37f, amplitude = 1f, sustain = 1f, durationMs = 0f)), 44100) }
        val out = engine.stereo(44100 / 2)
        assertTrue(out.all { abs(it) <= 0.97f + 1e-6f }, "peak ${out.maxOf { abs(it) }}")
        assertTrue(rms(out) > 0.2f, "limited, not silenced")
    }

    @Test
    fun reverb_send_leaves_a_tail_after_the_sound_ends() {
        fun tail(reverb: Float): Float {
            val engine = OGSynthEngine()
            engine.start(blip(50f), 44100, reverb = reverb)
            engine.stereo(44100 / 10)                     // the blip plays and ends
            return rms(engine.stereo(44100 / 10))         // the next 100 ms
        }
        assertEquals(0f, tail(0f), 1e-7f)
        assertTrue(tail(1f) > 1e-3f, "wet tail ${tail(1f)}")
    }

    @Test
    fun bus_volumes_and_ducking_shape_the_mix() {
        fun loop(amp: Float) = OGSynth(OGSynthSpec(amplitude = amp, sustain = 1f, durationMs = 0f))
        fun level(setup: OGSynthEngine.() -> Unit): Float {
            val engine = OGSynthEngine()
            engine.setup()
            engine.stereo(4410)
            return rms(engine.stereo(4410))
        }
        val musicOnly = level { start(loop(0.3f), 44100, bus = OGSynthBus.MUSIC) }
        assertEquals(0f, level { musicVolume = 0f; start(loop(0.3f), 44100, bus = OGSynthBus.MUSIC) }, 1e-6f)
        assertEquals(musicOnly, level { sfxVolume = 0f; start(loop(0.3f), 44100, bus = OGSynthBus.MUSIC) }, 1e-4f)
        // A loud SFX over the music: with ducking the total drops because the music is pushed down.
        val plain = level { start(loop(0.3f), 44100, bus = OGSynthBus.MUSIC); start(loop(0.5f), 44100) }
        val ducked = level { ducking = 1f; start(loop(0.3f), 44100, bus = OGSynthBus.MUSIC); start(loop(0.5f), 44100) }
        assertTrue(ducked < plain * 0.9f, "ducked $ducked vs plain $plain")
    }

    @Test
    fun any_platform_block_size_matches_one_big_render() {
        fun make() = OGSynthEngine().apply { start(blip(200f), 44100) }
        val whole = make().stereo(3000)
        val engine = make()
        val pieces = FloatArray(6000)
        var f = 0
        for (n in intArrayOf(1, 471, 512, 37, 1024, 955)) {
            val buf = FloatArray(n * 2)
            engine.render(buf, n)
            buf.copyInto(pieces, 2 * f)
            f += n
        }
        assertEquals(3000, f)
        assertTrue(whole.contentEquals(pieces), "odd block sizes must give the same stream")
    }

    @Test
    fun engine_drops_finished_voices() {
        val engine = OGSynthEngine()
        val v = engine.start(blip(20f), 44100)
        engine.pump(2000)
        assertFalse(v.isPlaying)
        assertEquals(0, engine.activeVoices)
    }

    @Test
    fun engine_stays_busy_until_the_reverb_tail_has_rung_out() {
        val engine = OGSynthEngine()
        engine.start(blip(20f), 44100, reverb = 1f)
        engine.pump(2000)
        assertEquals(0, engine.activeVoices)
        assertFalse(engine.isIdle, "the reverb tail is still sounding after the voice ended")
        assertTrue(rms(engine.stereo(4096)) > 1e-5f, "the tail is audible, so the output must keep pulling")
        engine.pump(6 * 44100)
        assertTrue(engine.isIdle)
        assertEquals(0f, rms(engine.stereo(4096)), 1e-7f, "once idle the reverb lines are cleared, nothing resurfaces")
    }

    @Test
    fun dry_engine_goes_idle_right_after_the_limiter_flushes() {
        val engine = OGSynthEngine()
        assertTrue(engine.isIdle)
        engine.start(blip(20f), 44100)
        assertFalse(engine.isIdle)
        engine.pump(2000)
        assertTrue(engine.isIdle, "no reverb: idle once the voice and the look-ahead are done")
    }

    @Test
    fun infinite_voice_runs_until_released_then_fades() {
        val engine = OGSynthEngine()
        val loop = engine.start(OGSynth(OGSynthSpec(amplitude = 0.5f, sustain = 1f, releaseMs = 50f, durationMs = 0f)), 44100)
        engine.pump(44100)
        assertTrue(loop.isPlaying)
        loop.release()
        assertTrue(rms(engine.stereo(512)) > 0.05f, "release fades rather than cutting")
        engine.pump(44100 / 10)
        assertFalse(loop.isPlaying)
        assertEquals(0, engine.activeVoices)
    }

    @Test
    fun stop_fades_out_within_a_block() {
        val engine = OGSynthEngine()
        val loop = engine.start(OGSynth(OGSynthSpec(amplitude = 0.5f, sustain = 1f, durationMs = 0f)), 44100)
        engine.pump(4410)
        loop.stop()
        val l = engine.stereo(1024).channel(0)
        assertFalse(loop.isPlaying)
        val lat = engine.latencyFrames
        assertTrue(rms(l.copyOfRange(lat, lat + 64)) > rms(l.copyOfRange(lat + 192, lat + 256)), "de-click ramp")
        assertEquals(0f, rms(l.copyOfRange(lat + 256, l.size)), 1e-7f, "silent after the de-click fade")
    }

    @Test
    fun song_voice_release_stops_further_notes() {
        val engine = OGSynthEngine()
        val voice = engine.start(OGSynthSong.Player(OGSynths.song("game_over")!!), 44100)
        engine.pump(4410)
        voice.release()
        engine.pump(44100 / 2)
        assertFalse(voice.isPlaying, "song should end after its current note releases")
    }

    @Test
    fun song_player_reuses_note_engines_identically_after_reset() {
        val player = OGSynthSong.Player(OGSynths.song("victory_fanfare")!!)
        val first = FloatArray(player.totalSamples.toInt()).also { player.read(it) }
        player.reset()
        val second = FloatArray(player.totalSamples.toInt()).also { player.read(it) }
        assertTrue(first.contentEquals(second))
    }

    @Test
    fun engine_steals_oldest_voice_past_the_cap() {
        val engine = OGSynthEngine(maxVoices = 2)
        val loop = { OGSynth(OGSynthSpec(amplitude = 0.1f, durationMs = 0f)) }
        val first = engine.start(loop(), 44100)
        engine.start(loop(), 44100)
        engine.start(loop(), 44100)
        engine.pump(1024)
        assertFalse(first.isPlaying, "oldest voice is stolen")
        assertEquals(2, engine.activeVoices)
    }

    @Test
    fun pitch_helpers_transpose_and_vary_within_bounds() {
        val spec = OGSynthSpec(frequency = 440f, frequencyEnd = 220f, cutoff = 1000f)
        val up = spec.pitched(2f)
        assertEquals(880f, up.frequency); assertEquals(440f, up.frequencyEnd); assertEquals(2000f, up.cutoff)
        assertEquals(-1f, spec.copy(frequencyEnd = -1f).pitched(2f).frequencyEnd)
        assertEquals(spec, spec.pitched(1f))
        assertEquals(1f, ogVariedPitch(1f, 0f))
        val rnd = kotlin.random.Random(3)
        repeat(200) {
            val p = ogVariedPitch(1f, 1f, rnd)
            assertTrue(p in 0.9438f..1.0595f, "±1 semitone, was $p")
            val v = ogVariedVolume(1f, 0.3f, rnd)
            assertTrue(v in 0.7f..1f, "volume variation, was $v")
        }
        assertEquals(48000, spec.atSampleRate(48000).sampleRate)
        assertEquals(48000, OGSynths.song("victory_fanfare")!!.atSampleRate(48000).sampleRate)
    }

    @Test
    fun engine_rejects_other_sample_rates() {
        assertFailsWith<IllegalArgumentException> {
            OGSynthEngine(44100).start(OGSynth(OGSynthSpec(sampleRate = 22050)), 22050)
        }
    }

    @Test
    fun polyblep_saw_softens_the_reset_edge() {
        val samples = OGSynth(OGSynthSpec(waveform = OGWaveform.SAW, frequency = 3000f, amplitude = 1f,
            attackMs = 1f, decayMs = 0f, sustain = 1f, durationMs = 200f)).render()
        val maxStep = (1001 until 7000).maxOf { abs(samples[it] - samples[it - 1]) }
        assertTrue(maxStep < 1.6f, "band-limited saw should not jump the full 2.0 at the reset (max step $maxStep)")
    }

    @Test
    fun wordstorm_presets_carry_low_end() {
        fun lowestHz(scene: OGSynthScene) = scene.layers.minOf { minOf(it.frequency, if (it.frequencyEnd > 0f) it.frequencyEnd else it.frequency) }
        assertTrue(lowestHz(OGSynths.scene("thunder")!!) < 50f)
        assertTrue(lowestHz(OGSynths.scene("powerup_full")!!) <= 55f)
        for (name in listOf("thunder", "powerup_full")) {
            val pcm = OGSynths.scene(name)!!.render()
            assertTrue(pcm.count { abs(it) >= 1f } < pcm.size / 100, "$name should not clip heavily")
        }
        for (name in listOf("item_pickup", "victory_fanfare", "game_over")) {
            val song = OGSynths.song(name)!!
            val lowest = song.tracks.flatMap { it.notes }.map { it.resolvedFrequency() }.filter { it > 0f }.min()
            assertTrue(lowest < 120f, "$name should have a bass voice (lowest $lowest Hz)")
            val pcm = song.render()
            assertTrue(pcm.count { abs(it) >= 1f } < pcm.size / 100, "$name should not clip heavily")
        }
    }

    // ── 1.63.0 sound-quality batch ────────────────────────────────────────────

    private fun hf(buf: FloatArray): Float = rms(FloatArray(buf.size - 1) { buf[it + 1] - buf[it] })

    private fun tone(spec: OGSynthSpec = OGSynthSpec()) = OGSynth(spec.copy(attackMs = 1f, decayMs = 0f, sustain = 1f,
        durationMs = 500f, amplitude = 0.7f)).render()

    @Test
    fun soft_clip_is_identity_below_knee_and_never_reaches_one() {
        for (x in listOf(0f, 0.3f, -0.5f, 0.8f, -0.8f)) assertEquals(x, ogSoftClip(x))
        for (x in listOf(0.81f, 1f, 2f, 50f)) {
            val y = ogSoftClip(x)
            assertTrue(y > 0.8f && y <= 1f, "softClip($x)=$y")
            assertEquals(-y, ogSoftClip(-x))
        }
        assertTrue(ogSoftClip(1.2f) > ogSoftClip(1.0f), "monotonic")
    }

    @Test
    fun delay_inserts_silence_and_extends_the_scene() {
        val spec = OGSynthSpec(waveform = OGWaveform.SINE, delayMs = 100f, durationMs = 200f, attackMs = 1f)
        val pcm = OGSynth(spec).render()
        assertEquals(13230, pcm.size)
        assertTrue((0 until 4410).all { pcm[it] == 0f }, "first 100 ms silent")
        assertTrue(rms(pcm.copyOfRange(4410, pcm.size)) > 0.1f)
        val scene = OGSynthScene(layers = listOf(OGSynthSpec(durationMs = 300f), spec.copy(delayMs = 250f)))
        assertEquals(450f, scene.finiteDurationMs)
        assertEquals(19845, scene.render().size)
    }

    @Test
    fun note_off_during_delay_ends_silently() {
        val synth = OGSynth(OGSynthSpec(delayMs = 1000f, durationMs = 0f))
        synth.read(FloatArray(100))
        synth.noteOff()
        assertTrue(synth.isDone)
        assertEquals(0, synth.read(FloatArray(100)))
    }

    @Test
    fun scene_noise_layers_are_decorrelated() {
        val layer = OGSynthSpec(waveform = OGWaveform.NOISE, frequency = 8000f, amplitude = 0.4f, durationMs = 300f)
        val a = OGSynth(layer, seedSalt = 0).render()
        val b = OGSynth(layer, seedSalt = 1).render()
        val corr = a.indices.sumOf { (a[it] * b[it]).toDouble() } / (a.size * rms(a) * rms(b))
        assertTrue(abs(corr) < 0.05, "independent noise expected, correlation $corr")
        val same = OGSynth(layer).render()
        assertTrue(a.contentEquals(same), "seed 0 keeps the original sequence")
        val seeded = OGSynth(layer.copy(noiseSeed = 7)).render()
        assertFalse(a.contentEquals(seeded))
    }

    @Test
    fun lowpass_darkens_a_saw_and_highpass_brightens_noise() {
        val saw = OGSynthSpec(waveform = OGWaveform.SAW, frequency = 220f)
        val open = tone(saw)
        val closed = tone(saw.copy(filter = OGSynthFilter.LOWPASS, cutoff = 300f))
        assertTrue(hf(closed) < hf(open) * 0.5f, "lowpass hf=${hf(closed)} open=${hf(open)}")
        val noise = OGSynthSpec(waveform = OGWaveform.NOISE)
        val low = tone(noise.copy(filter = OGSynthFilter.LOWPASS, cutoff = 300f))
        val high = tone(noise.copy(filter = OGSynthFilter.HIGHPASS, cutoff = 5000f))
        val band = tone(noise.copy(filter = OGSynthFilter.BANDPASS, cutoff = 1000f, resonance = 0.8f))
        assertTrue(hf(high) > hf(low) * 4f, "highpass should be much brighter")
        for ((name, pcm) in listOf("low" to low, "high" to high, "band" to band)) {
            val r = rms(pcm)
            assertTrue(r > 0.1f && r < 0.5f, "filtered noise $name should stay level-normalised, rms=$r")
        }
    }

    @Test
    fun resonant_filter_sweep_and_lfo_stay_finite() {
        val pcm = OGSynth(OGSynthSpec(waveform = OGWaveform.SAW, frequency = 110f, filter = OGSynthFilter.LOWPASS,
            cutoff = 200f, cutoffEnd = 8000f, resonance = 1f, filterLfoRate = 3f, filterLfoDepth = 1f,
            sweepCurve = OGSynthCurve.EXP, durationMs = 1000f)).render()
        assertTrue(pcm.all { it.isFinite() && abs(it) <= 1f })
        assertTrue(rms(pcm) > 0.05f)
    }

    @Test
    fun exp_sweep_with_sweep_ms_reaches_and_holds_the_target() {
        val pcm = OGSynth(OGSynthSpec(waveform = OGWaveform.SINE, frequency = 1000f, frequencyEnd = 100f,
            sweepCurve = OGSynthCurve.EXP, sweepMs = 50f, attackMs = 1f, decayMs = 0f, sustain = 1f,
            durationMs = 1000f)).render()
        // 200..700 ms held at 100 Hz → about 100 crossings (2 per cycle × 0.5 s × 100 Hz)
        val crossings = zeroCrossingsOf(pcm.copyOfRange(8820, 30870))
        assertTrue(crossings in 90..110, "crossings $crossings")
    }

    @Test
    fun exp_envelope_decays_faster_than_linear() {
        fun level(curve: OGSynthCurve): Float {
            val pcm = OGSynth(OGSynthSpec(waveform = OGWaveform.SINE, frequency = 1000f, attackMs = 1f,
                decayMs = 400f, sustain = 0f, releaseMs = 10f, durationMs = 500f, envCurve = curve)).render()
            return rms(pcm.copyOfRange(8820, 9261))   // around 200 ms, half-way through the decay
        }
        val lin = level(OGSynthCurve.LINEAR)
        val exp = level(OGSynthCurve.EXP)
        assertTrue(exp < lin * 0.4f, "exp=$exp lin=$lin")
    }

    @Test
    fun fm_and_drive_add_overtones() {
        val pure = tone(OGSynthSpec(waveform = OGWaveform.SINE, frequency = 200f))
        val fm = tone(OGSynthSpec(waveform = OGWaveform.SINE, frequency = 200f, fmRatio = 3.5f, fmIndex = 4f))
        val driven = tone(OGSynthSpec(waveform = OGWaveform.SINE, frequency = 200f, drive = 0.8f))
        assertTrue(hf(fm) > hf(pure) * 2f, "fm hf=${hf(fm)} pure=${hf(pure)}")
        assertTrue(hf(driven) > hf(pure) * 1.1f, "drive hf=${hf(driven)} pure=${hf(pure)}")
        assertTrue(rms(driven) > rms(pure), "drive should raise loudness")
    }

    @Test
    fun track_instrument_replaces_the_plain_voice() {
        val notes = listOf(OGSynthNote(note = "A4", beats = 1f), OGSynthNote(note = "rest", beats = 1f))
        val plain = OGSynthSong(bpm = 120f, tracks = listOf(OGSynthTrack(notes = notes))).render()
        val bell = OGSynthSong(bpm = 120f, tracks = listOf(OGSynthTrack(notes = notes,
            instrument = OGSynthSpec(waveform = OGWaveform.SINE, fmRatio = 3.5f, fmIndex = 4f, amplitude = 0.5f)))).render()
        assertEquals(plain.size, bell.size)
        assertTrue(hf(bell) > hf(plain) * 1.5f)
        assertTrue(rms(bell.copyOfRange(bell.size / 2 + 100, bell.size)) == 0f, "rest stays silent")
    }

    @Test
    fun new_fields_decode_case_insensitively_and_default_off() {
        val spec = OGSynths.decodeSpec("""{"waveform":"noise","filter":"bandpass","cutoff":900,"resonance":0.7,
            "sweepCurve":"exp","envCurve":"exp","delayMs":120,"fmRatio":2,"drive":0.4,"noiseSeed":3}""")
        assertEquals(OGSynthFilter.BANDPASS, spec.filter)
        assertEquals(OGSynthCurve.EXP, spec.sweepCurve)
        assertEquals(120f, spec.delayMs)
        val old = OGSynths.decodeSpec("""{"waveform":"SINE","frequency":440}""")
        assertEquals(OGSynthFilter.NONE, old.filter)
        assertEquals(0f, old.drive)
        val song = OGSynths.decodeSong("""{"bpm":120,"tracks":[{"instrument":{"waveform":"saw","filter":"lowpass"},
            "notes":[{"note":"C3","beats":1}]}]}""")
        assertEquals(OGSynthFilter.LOWPASS, song.tracks[0].instrument?.filter)
    }

    // ── Music engine: loop, ring-out tails, intensity stems ─────────────────────────────────────

    private fun twoNotes(ringOut: Boolean, intensity: Float = 0f) = OGSynthTrack(
        amplitude = 0.5f, attackMs = 1f, decayMs = 0f, sustain = 1f, releaseMs = 200f,
        notes = listOf(OGSynthNote(frequency = 440f, durationMs = 300f), OGSynthNote(frequency = 0f, durationMs = 300f)),
        ringOut = ringOut, intensity = intensity,
    )

    @Test
    fun ringOut_note_keeps_sounding_past_its_boundary() {
        fun afterBoundary(ringOut: Boolean): Float {
            val out = OGSynthSong(tracks = listOf(twoNotes(ringOut))).render()
            val b = 44100 * 300 / 1000
            return rms(out.copyOfRange(b + 441, b + 4410))   // 10..100 ms into the rest
        }
        assertEquals(0f, afterBoundary(false), 1e-6f)
        assertTrue(afterBoundary(true) > 0.05f, "tail rings into the rest")
    }

    @Test
    fun looping_song_keeps_playing_past_its_length_until_released() {
        val song = OGSynthSong(tracks = listOf(twoNotes(false)), loop = true)
        val player = OGSynthSong.Player(song)
        val buf = FloatArray(4410)
        repeat(30) { player.read(buf) }                      // 3 s = five passes of 600 ms
        assertFalse(player.isDone)
        // At 3.0 s we are 0 ms into a pass → the 440 Hz note is sounding again.
        assertTrue(rms(FloatArray(4410).also { player.read(it) }) > 0.1f, "second+ pass plays the note")
        player.noteOff()
        repeat(10) { player.read(buf) }
        assertTrue(player.isDone)
    }

    @Test
    fun intensity_stems_fade_in_and_out() {
        val song = OGSynthSong(tracks = listOf(twoNotes(false).copy(notes = listOf(OGSynthNote(frequency = 440f, durationMs = 10_000f))).copy(intensity = 0.5f)))
        val player = OGSynthSong.Player(song)
        val buf = FloatArray(4410)
        player.read(buf)
        assertEquals(0f, rms(buf), 1e-6f, "stem above the current intensity is silent")
        player.intensity = 0.7f
        repeat(8) { player.read(buf) }                       // > 0.6 s fade
        assertTrue(rms(buf) > 0.3f, "stem faded in, ${rms(buf)}")
        player.intensity = 0f
        repeat(8) { player.read(buf) }
        assertEquals(0f, rms(buf), 1e-6f, "stem faded back out")
    }

    @Test
    fun ringOut_tail_of_the_last_note_is_rendered_past_the_song_end() {
        val track = twoNotes(true).copy(notes = listOf(OGSynthNote(frequency = 440f, durationMs = 300f)))
        val out = OGSynthSong(tracks = listOf(track)).render()
        assertEquals(44100 * 500 / 1000, out.size, "300 ms note + 200 ms tail")
        assertTrue(rms(out.copyOfRange(44100 * 320 / 1000, 44100 * 400 / 1000)) > 0.05f)
    }
}
