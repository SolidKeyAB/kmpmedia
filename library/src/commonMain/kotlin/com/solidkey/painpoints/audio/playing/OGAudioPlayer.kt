package com.solidkey.painpoints.audio.playing

import androidx.compose.runtime.Composable
import com.solidkey.painpoints.source.OGSource

/**
 * Plays one audio file (music, ambience, voice-over) — load, then play / pause / stop.
 *
 * - [stop] pauses and rewinds; the file stays loaded, so a later [play] starts again from the top.
 * - [reset] releases the native player; call [load] again before the next [play].
 * - [play] before loading has finished is queued and starts once the file is ready; [pause] or
 *   [stop] cancels such a queued play.
 * - The player from [create] is released automatically when it leaves composition.
 *
 * Android: `MediaPlayer`. iOS: `AVPlayer`. Web: an `HTMLAudioElement` (URL sources only; browsers
 * start sound only after a user gesture, so an early [play] reports through `onError`).
 *
 * For pitch, looping slices or mixing with game sound effects, decode the file with
 * `OGAudioDecoder.decode` and play it through `OGSynthPlayer.playPcm` instead.
 */
expect class OGAudioPlayer {
    companion object {
        /** A player tied to the composition: created once, released when it leaves. */
        @Composable
        fun create(): OGAudioPlayer
    }

    fun load(
        source: OGSource,
        config: OGAudioPlaybackConfig = OGAudioPlaybackConfig(),
        onError: ((String) -> Unit)? = null // ✅ Surface load/playback failures to the caller
    )
    fun play()
    fun pause()
    /** Pause and rewind to the start; the file stays loaded. */
    fun stop()
    fun isPlaying(): Boolean
    /** Set the gain `0f..1f` (coerced) of the loaded file; the next [load] uses its config's volume. */
    fun setVolume(volume: Float)
    /** Release the native player. [load] again before the next [play]. */
    fun reset()
}
