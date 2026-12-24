package com.solidkey.painpoints.audio.synth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.math.pow
import kotlin.random.Random

/**
 * Polyphonic **stereo** synth playback. Every `play*` call adds a voice to a streaming
 * [OGSynthEngine] and returns immediately with an [OGSynthVoice] handle — sounds overlap (a second
 * coin does not cut the first), the DSP runs block by block on the platform audio thread (never on
 * the caller's), and infinite sounds (`durationMs = 0`) play until you [OGSynthVoice.release] them.
 *
 * Each play takes a `volume`, a stereo `pan` and a `reverb` send (all adjustable later on the voice)
 * and a [OGSynthBus]; specs and scenes also a `pitch` ratio plus random `pitchVariation`
 * (± semitones) / `volumeVariation` (`0..1`) so a repeated sound (a tile click, a footstep) never
 * plays twice exactly alike. Songs go to the MUSIC bus by default, everything else to SFX.
 *
 * Mix controls: [masterVolume], [sfxVolume], [musicVolume], [ducking] (loud SFX push the music
 * down), and the shared reverb's [reverbSize] / [reverbDamping]. The master runs through one
 * look-ahead limiter, so stacking many loud sounds turns them down instead of distorting them.
 *
 * Specs, scenes and songs are procedural, so the player re-targets them to its own [sampleRate]
 * (the device's native output rate by default — the rate the platform's fast path runs at). A raw
 * [OGAudioSource] must already be generated at [sampleRate].
 *
 * Output: Android `AudioTrack` (streaming, float, stereo) on a background thread that sleeps while
 * nothing plays; iOS `AVAudioEngine` with a stereo `AVAudioSourceNode`; web an `AudioWorklet` fed from
 * the main thread (it starts on the first play inside a user gesture, as browsers require).
 * When no output can run, `play*` returns an already-finished voice.
 *
 * ```kotlin
 * val synth = OGSynthPlayer.create()
 * synth.play(OGSynths.preset("ding")!!, pan = -0.6f, pitchVariation = 0.5f)  // left, slightly varied
 * val wind = synth.play(OGSynths.preset("wind_gust")!!)  // looping
 * wind.pan = 0.8f                                        // move it right while it plays
 * wind.release()                                         // fade it out later
 * ```
 *
 * For audio-reactive visuals driven by synthesized audio, feed [OGSynth] / [OGSynthScene.Player] /
 * [OGSynthSong.Player] to `rememberOGAudioReactive` directly — no hardware required.
 */
class OGSynthPlayer(val sampleRate: Int = ogDefaultOutputSampleRate()) {

    private val engine = OGSynthEngine(sampleRate)
    private val output = OGSynthOutput(engine)

    companion object {
        /** A player tied to the composition: created once, released when it leaves. */
        @Composable
        fun create(): OGSynthPlayer {
            val player = remember { OGSynthPlayer() }
            DisposableEffect(player) { onDispose { player.release() } }
            return player
        }
    }

    /** Number of voices currently sounding. */
    val activeVoices: Int get() = engine.activeVoices

    /** Overall output gain `0..2` (ramped, no click). */
    var masterVolume: Float by engine::masterVolume
    /** SFX bus gain `0..2`. */
    var sfxVolume: Float by engine::sfxVolume
    /** MUSIC bus gain `0..2`. */
    var musicVolume: Float by engine::musicVolume
    /** How far loud SFX duck the MUSIC bus: `0` = off (default) .. `1` = down to silence. `0.5` is a good start. */
    var ducking: Float by engine::ducking
    /** Shared reverb room size `0..1` (longer tail as it grows). */
    var reverbSize: Float by engine::reverbSize
    /** Shared reverb damping `0..1` (higher = darker, softer tail). */
    var reverbDamping: Float by engine::reverbDamping

    /** Play any [source] generated at [sampleRate]. Finite sources end on their own. */
    fun play(
        source: OGAudioSource,
        volume: Float = 1f,
        pan: Float = 0f,
        reverb: Float = 0f,
        bus: OGSynthBus = OGSynthBus.SFX,
    ): OGSynthVoice = playAt(source, volume, pan, reverb, bus)

    /**
     * Play one [spec] at [pitch] × its frequencies (± a random [pitchVariation] in semitones) and
     * [volume] (minus a random fraction up to [volumeVariation]). Infinite specs loop until
     * [OGSynthVoice.release] / [OGSynthVoice.stop].
     */
    fun play(
        spec: OGSynthSpec,
        volume: Float = 1f,
        pan: Float = 0f,
        pitch: Float = 1f,
        pitchVariation: Float = 0f,
        volumeVariation: Float = 0f,
        reverb: Float = 0f,
        bus: OGSynthBus = OGSynthBus.SFX,
    ): OGSynthVoice {
        val ratio = ogVariedPitch(pitch, pitchVariation)
        val source = OGSynth(spec.atSampleRate(sampleRate).pitched(ratio))
        return playAt(source, ogVariedVolume(volume, volumeVariation), pan, reverb, bus)
    }

    /** Play every layer of [scene] together (same pitch/variation knobs as [play]); looping layers run until released. */
    fun playScene(
        scene: OGSynthScene,
        volume: Float = 1f,
        pan: Float = 0f,
        pitch: Float = 1f,
        pitchVariation: Float = 0f,
        volumeVariation: Float = 0f,
        reverb: Float = 0f,
        bus: OGSynthBus = OGSynthBus.SFX,
    ): OGSynthVoice {
        val ratio = ogVariedPitch(pitch, pitchVariation)
        val retuned = scene.copy(layers = scene.layers.map { it.atSampleRate(sampleRate).pitched(ratio) })
        return playAt(OGSynthScene.Player(retuned), ogVariedVolume(volume, volumeVariation), pan, reverb, bus)
    }

    /**
     * Play [song] (MUSIC bus by default); [OGSynthVoice.release] lets the current notes ring out and
     * stops the rest. The returned [OGSongVoice] also drives adaptive stems: raise its
     * [OGSongVoice.intensity] as the game heats up and tracks with an [OGSynthTrack.intensity] fade in.
     */
    fun playSong(
        song: OGSynthSong,
        volume: Float = 1f,
        pan: Float = 0f,
        reverb: Float = 0f,
        bus: OGSynthBus = OGSynthBus.MUSIC,
    ): OGSongVoice = wakeFor(
        engine.start(OGSongVoice(OGSynthSong.Player(song.atSampleRate(sampleRate)), volume, pan, bus, reverb), sampleRate),
    )

    /**
     * Play a decoded clip ([OGAudioDecoder.decode]) through the mixer with the same knobs as [play]:
     * [pitch] (resampled; also changes length), random variation, [pan], [reverb], [bus]. A [loop]
     * clip plays until [OGSynthVoice.release] lets the current pass finish (or [OGSynthVoice.stop]).
     */
    fun playPcm(
        pcm: OGPcm,
        volume: Float = 1f,
        pan: Float = 0f,
        pitch: Float = 1f,
        pitchVariation: Float = 0f,
        volumeVariation: Float = 0f,
        reverb: Float = 0f,
        bus: OGSynthBus = OGSynthBus.SFX,
        loop: Boolean = false,
    ): OGSynthVoice {
        val source = OGPcmSource(pcm, sampleRate, ogVariedPitch(pitch, pitchVariation), loop)
        return playAt(source, ogVariedVolume(volume, volumeVariation), pan, reverb, bus)
    }

    /**
     * Play a built-in sound by [name] — an [OGSynths] scene, else a preset, else a song (case-insensitive).
     * Returns `null` when no built-in sound has that name.
     */
    fun playNamed(name: String, volume: Float = 1f, pan: Float = 0f, reverb: Float = 0f): OGSynthVoice? =
        OGSynths.scene(name)?.let { playScene(it, volume = volume, pan = pan, reverb = reverb) }
            ?: OGSynths.preset(name)?.let { play(it, volume = volume, pan = pan, reverb = reverb) }
            ?: OGSynths.song(name)?.let { playSong(it, volume = volume, pan = pan, reverb = reverb) }

    /** Stop every sound (short de-click fade). */
    fun stop() = engine.stopAll()

    /**
     * Freeze all sound where it is — e.g. when the app goes to the background — and let the audio
     * thread sleep. Voices keep their place (a song resumes mid-bar); sounds played while paused
     * wait. [resume] continues.
     */
    fun pause() = output.pause()

    /** Continue after [pause]. */
    fun resume() = output.resume()

    /** Stop everything and free the native audio output. The player can not be used afterwards. */
    fun release() {
        output.close()
        engine.clear()
    }

    private fun playAt(source: OGAudioSource, volume: Float, pan: Float, reverb: Float, bus: OGSynthBus): OGSynthVoice =
        wakeFor(engine.start(source, sampleRate, volume, pan, bus, reverb))

    /**
     * Wake the output for a just-started [voice]. Without a running output nothing would ever consume
     * the voice, so end it rather than leave a handle that claims to be playing.
     */
    private fun <V : OGSynthVoice> wakeFor(voice: V): V {
        if (!output.wake()) engine.clear()
        return voice
    }
}

/** [pitch] multiplied by a uniformly random ± [semitones] detune (`0` = exactly [pitch]). */
internal fun ogVariedPitch(pitch: Float, semitones: Float, random: Random = Random.Default): Float {
    val base = pitch.coerceIn(0.05f, 20f)
    if (semitones <= 0f) return base
    return base * 2f.pow(semitones * (random.nextFloat() * 2f - 1f) / 12f)
}

/** [volume] reduced by a uniformly random fraction up to [variation] (`0..1`; `0` = exactly [volume]). */
internal fun ogVariedVolume(volume: Float, variation: Float, random: Random = Random.Default): Float {
    val v = variation.coerceIn(0f, 1f)
    if (v == 0f) return volume
    return volume * (1f - v * random.nextFloat())
}

/** The rate a player runs at by default: the platform output's native rate where it can be read. */
internal expect fun ogDefaultOutputSampleRate(): Int

/**
 * Platform audio output that pulls mixed blocks from an [OGSynthEngine] via [OGSynthEngine.render]
 * on its own audio thread.
 */
internal expect class OGSynthOutput(engine: OGSynthEngine) {
    /**
     * A voice was added — make sure the output is running. Returns `false` when no audio output
     * could be started (no device, or no output on this platform yet).
     */
    fun wake(): Boolean

    /** Hold all output (the engine is not pulled) until [resume]; [wake] does not restart it meanwhile. */
    fun pause()

    /** End a [pause] and continue pulling the engine. */
    fun resume()

    /** Stop the audio thread and release native resources. */
    fun close()
}
