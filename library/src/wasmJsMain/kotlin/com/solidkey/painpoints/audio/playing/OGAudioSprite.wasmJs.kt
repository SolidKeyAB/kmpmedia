package com.solidkey.painpoints.audio.playing

import androidx.compose.runtime.Composable
import com.solidkey.painpoints.source.OGSource

actual class OGAudioSprite {
    actual companion object {
        @Composable
        actual fun create(): OGAudioSprite = OGAudioSprite()
    }

    actual fun load(
        source: OGSource,
        clips: List<OGAudioClip>,
        config: OGAudioSpriteConfig,
        onError: ((String) -> Unit)?
    ) {
        onError?.invoke("OGAudioSprite not yet implemented on web")
    }

    actual fun play(clipId: String) {}
    actual fun stop(clipId: String) {}
    actual fun stopAll() {}
    actual fun setVolume(volume: Float) {}
    actual fun release() {}
    actual val clipIds: Set<String> get() = emptySet()
}
