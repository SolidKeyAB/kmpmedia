package com.solidkey.painpoints.audio.playing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.solidkey.painpoints.source.OGSource

actual class OGAudioPlayer {
    actual companion object {
        @Composable
        actual fun create(): OGAudioPlayer = remember { OGAudioPlayer() }
    }

    actual fun load(source: OGSource, config: OGAudioPlaybackConfig, onError: ((String) -> Unit)?) {
        onError?.invoke("OGAudioPlayer not yet implemented on web")
    }

    actual fun play() {}
    actual fun pause() {}
    actual fun stop() {}
    actual fun isPlaying(): Boolean = false
    actual fun reset() {}
}
