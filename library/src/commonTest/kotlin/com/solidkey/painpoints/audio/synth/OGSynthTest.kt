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
        val window = 512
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
    fun authoring_modelAuthor_uses_model_reply() {
        val fakeModel = OGSynthModel { _ ->
            """{"name":"custom","layers":[{"waveform":"SINE","frequency":660,"amplitude":0.5,"durationMs":400}]}"""
        }
        val author = OGSynthAuthoring.modelAuthor(fakeModel)
        var result: OGSynthScene? = null
        kotlinx.coroutines.runBlocking { result = author.author("a custom sound") }
        assertNotNull(result)
        assertEquals("custom", result!!.name)
    }

    @Test
    fun authoring_resilient_falls_back_on_bad_model() {
        val badModel = OGSynthModel { _ -> "not json at all" }
        val author = OGSynthAuthoring.resilient(badModel, OGOfflineSynthAuthor())
        var result: OGSynthScene? = null
        kotlinx.coroutines.runBlocking { result = author.author("explosion") }
        assertNotNull(result)
        assertTrue(result!!.layers.isNotEmpty(), "resilient should fall back to offline scene")
    }

    @Test
    fun authoring_resilient_falls_back_on_throwing_model() {
        val throwingModel = OGSynthModel { _ -> throw RuntimeException("network error") }
        val author = OGSynthAuthoring.resilient(throwingModel, OGOfflineSynthAuthor())
        var result: OGSynthScene? = null
        kotlinx.coroutines.runBlocking { result = author.author("fire") }
        assertNotNull(result)
        assertTrue(result!!.layers.isNotEmpty())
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
        assertEquals(350f, track.totalDurationMs, 0.001f, "totalDurationMs should be sum of notes")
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
    fun song_prompt_contains_note_frequencies() {
        val p = OGSynths.songPrompt("a cheerful melody")
        assertTrue(p.contains("440") && p.contains("261.63"), "song prompt should include note frequencies")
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
    fun offline_song_as_author_interface_works() {
        val author = OGOfflineSynthAuthor().asSongAuthor()
        var result: OGSynthSong? = null
        kotlinx.coroutines.runBlocking { result = author.author("victory fanfare!") }
        assertNotNull(result)
        assertEquals("victory_fanfare", result!!.name)
    }

    @Test
    fun authoring_resilient_song_uses_model() {
        val fakeModel = OGSynthModel { _ ->
            """{"name":"test","tracks":[{"waveform":"SINE","amplitude":0.4,"notes":[{"frequency":440,"durationMs":200}]}]}"""
        }
        val author = OGSynthAuthoring.resilientSong(fakeModel)
        var result: OGSynthSong? = null
        kotlinx.coroutines.runBlocking { result = author.author("any sound") }
        assertNotNull(result)
        assertEquals("test", result!!.name)
    }

    @Test
    fun authoring_resilient_song_falls_back_on_bad_model() {
        val badModel = OGSynthModel { _ -> "not json" }
        val author = OGSynthAuthoring.resilientSong(badModel)
        var result: OGSynthSong? = null
        kotlinx.coroutines.runBlocking { result = author.author("victory") }
        assertNotNull(result)
        assertTrue(result!!.tracks.isNotEmpty())
    }
}
