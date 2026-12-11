package com.solidkey.painpoints.audio.synth

import androidx.compose.runtime.Composable

/**
 * Plays synthesized sounds (mono) — Android via `AudioTrack`, iOS via `AVAudioPlayer` on an
 * [OGWav]-encoded buffer, wasmJs is a silent stub. Create one instance and reuse it — it is
 * monophonic: calling [play] while a sound is running stops the previous one.
 *
 * ```kotlin
 * val synth = OGSynthPlayer.create()
 * // fire on impact:
 * synth.play(OGSynths.preset("thud")!!)
 * // or describe your own:
 * synth.play(OGSynthSpec(waveform = OGWaveform.SINE, frequency = 660f, durationMs = 200f))
 * ```
 *
 * For audio-reactive visuals driven by synthesized audio, use [OGSynth] directly (it implements
 * [com.solidkey.painpoints.audio.reactive.OGAudioSource]) — no hardware required.
 */
expect class OGSynthPlayer {
    companion object {
        /** Create a player. Must be called inside a Composable to stay alive across recompositions. */
        @Composable
        fun create(): OGSynthPlayer
    }

    /**
     * Render [spec] to PCM samples (on the calling thread) and play them through the platform's audio
     * output. Any currently playing sound is stopped first. For infinite [OGSynthSpec.durationMs]
     * specs this is a no-op — stream those through [OGSynth] instead.
     */
    fun play(spec: OGSynthSpec)

    /**
     * Render [scene] via [OGSynthScene.render] and play it. Looping layers fade out at the end of the
     * longest finite layer. Any currently playing sound is stopped first. Scenes where every layer
     * is infinite are a no-op.
     */
    fun playScene(scene: OGSynthScene)

    /**
     * Render [song] via [OGSynthSong.render] (on the calling thread) and play it. Any currently
     * playing sound is stopped first.
     */
    fun playSong(song: OGSynthSong)

    /** Stop the currently playing sound immediately. */
    fun stop()

    /** Release native audio resources. Call when the player is no longer needed. */
    fun release()
}
