package com.solidkey.painpoints.audio.playing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.solidkey.painpoints.source.OGSource

/**
 * Web: one `HTMLAudioElement`. Only [OGSource.Url] can be loaded (there is no file system or bundle
 * on the web). The element buffers on its own, so a [play] right after [load] simply starts when it
 * can; a play the browser blocks (no user gesture yet) is reported through `onError`.
 */
actual class OGAudioPlayer {
    private var audio: JsAny? = null
    private var onError: ((String) -> Unit)? = null
    private var delayTimer = -1

    actual companion object {
        @Composable
        actual fun create(): OGAudioPlayer {
            val player = remember { OGAudioPlayer() }
            DisposableEffect(player) { onDispose { player.reset() } }
            return player
        }
    }

    actual fun load(source: OGSource, config: OGAudioPlaybackConfig, onError: ((String) -> Unit)?) {
        reset()
        val url = (source as? OGSource.Url)?.url ?: run {
            onError?.invoke("OGAudioPlayer on web plays URL sources only (got $source)")
            return
        }
        this.onError = onError
        val a = ogAudioCreate(url, config.autoRepeat, config.volume.coerceIn(0f, 1f).toDouble()) { message ->
            this.onError?.invoke(message)
        }
        audio = a
        if (config.autoStart) {
            if (config.startDelay > 0) delayTimer = ogAudioSetTimeout(config.startDelay.toInt()) { delayTimer = -1; play() }
            else play()
        }
    }

    actual fun play() {
        val a = audio ?: return
        ogAudioPlay(a) { message -> onError?.invoke("Playback blocked: $message") }
    }

    actual fun pause() {
        cancelDelayedPlay()
        audio?.let { ogAudioPause(it, rewind = false) }
    }

    actual fun stop() {
        cancelDelayedPlay()
        audio?.let { ogAudioPause(it, rewind = true) }
    }

    actual fun isPlaying(): Boolean = audio?.let { ogAudioIsPlaying(it) } ?: false

    actual fun setVolume(volume: Float) {
        audio?.let { ogAudioSetVolume(it, volume.coerceIn(0f, 1f).toDouble()) }
    }

    actual fun reset() {
        cancelDelayedPlay()
        audio?.let { ogAudioRelease(it) }
        audio = null
        onError = null
    }

    private fun cancelDelayedPlay() {
        if (delayTimer >= 0) ogAudioClearTimeout(delayTimer)
        delayTimer = -1
    }
}

@JsFun("""
(url, loop, volume, onError) => {
    const a = new Audio();
    a.preload = 'auto';
    a.loop = loop;
    a.volume = volume;
    a.onerror = () => onError('audio error ' + (a.error ? a.error.code : '?') + ' for ' + url);
    a.src = url;
    return a;
}
""")
private external fun ogAudioCreate(url: String, loop: Boolean, volume: Double, onError: (String) -> Unit): JsAny

// AbortError = the play was interrupted by pause()/stop() — expected, not a failure.
@JsFun("(a, onError) => { a.play().catch((e) => { if (!e || e.name !== 'AbortError') onError(String(e && e.message || e)); }); }")
private external fun ogAudioPlay(a: JsAny, onError: (String) -> Unit)

@JsFun("(a, rewind) => { a.pause(); if (rewind) a.currentTime = 0; }")
private external fun ogAudioPause(a: JsAny, rewind: Boolean)

@JsFun("(a) => !a.paused && !a.ended")
private external fun ogAudioIsPlaying(a: JsAny): Boolean

@JsFun("(a, v) => { a.volume = v; }")
private external fun ogAudioSetVolume(a: JsAny, v: Double)

@JsFun("(a) => { a.onerror = null; a.pause(); a.removeAttribute('src'); a.load(); }")
private external fun ogAudioRelease(a: JsAny)

@JsFun("(ms, cb) => setTimeout(cb, ms)")
private external fun ogAudioSetTimeout(ms: Int, cb: () -> Unit): Int

@JsFun("(id) => clearTimeout(id)")
private external fun ogAudioClearTimeout(id: Int)
