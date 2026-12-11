package com.solidkey.painpoints.audio.synth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.solidkey.painpoints.audio.reactive.OGAudioSource

/**
 * Polyphonic synth playback. Every `play*` call adds a voice to a streaming [OGSynthEngine] and
 * returns immediately with an [OGSynthVoice] handle — sounds overlap (a second coin does not cut the
 * first), the DSP runs block by block on the platform audio thread (never on the caller's), and
 * infinite sounds (`durationMs = 0`) play until you [OGSynthVoice.release] them.
 *
 * Output: Android `AudioTrack` (streaming, float, mono) on a background thread that sleeps while
 * nothing plays; iOS `AVAudioEngine` with an `AVAudioSourceNode`; wasmJs has no output yet. When no
 * output can run, `play*` returns an already-finished voice. All sounds must be authored at [sampleRate].
 *
 * ```kotlin
 * val synth = OGSynthPlayer.create()
 * synth.play(OGSynths.preset("ding")!!)              // fire and forget
 * val wind = synth.play(OGSynths.preset("wind_gust")!!) // looping
 * wind.release()                                     // fade it out later
 * ```
 *
 * For audio-reactive visuals driven by synthesized audio, feed [OGSynth] / [OGSynthScene.Player] /
 * [OGSynthSong.Player] to `rememberOGAudioReactive` directly — no hardware required.
 */
class OGSynthPlayer(val sampleRate: Int = 44100) {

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

    /** Play any [source] generated at [sampleRate]. Finite sources end on their own. */
    fun play(source: OGAudioSource): OGSynthVoice = playAt(source, sampleRate)

    /** Play one [spec]. Infinite specs loop until [OGSynthVoice.release] / [OGSynthVoice.stop]. */
    fun play(spec: OGSynthSpec): OGSynthVoice = playAt(OGSynth(spec), spec.sampleRate)

    /** Play every layer of [scene] together; looping layers run until the voice is released. */
    fun playScene(scene: OGSynthScene): OGSynthVoice = playAt(OGSynthScene.Player(scene), scene.sampleRate)

    /** Play [song]; [OGSynthVoice.release] lets the current notes ring out and stops the rest. */
    fun playSong(song: OGSynthSong): OGSynthVoice = playAt(OGSynthSong.Player(song), song.sampleRate)

    /** Stop every sound (short de-click fade). */
    fun stop() = engine.stopAll()

    /** Stop everything and free the native audio output. The player can not be used afterwards. */
    fun release() {
        output.close()
        engine.clear()
    }

    private fun playAt(source: OGAudioSource, rate: Int): OGSynthVoice {
        val voice = engine.start(source, rate)   // validates the rate on every platform
        // Without a running output nothing would ever consume the voice, so end it rather than
        // leave a handle that claims to be playing.
        if (!output.wake()) engine.clear()
        return voice
    }
}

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

    /** Stop the audio thread and release native resources. */
    fun close()
}
