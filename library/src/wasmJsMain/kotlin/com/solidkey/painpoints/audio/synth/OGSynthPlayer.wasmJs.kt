package com.solidkey.painpoints.audio.synth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

actual class OGSynthPlayer {
    actual companion object {
        @Composable
        actual fun create(): OGSynthPlayer = remember { OGSynthPlayer() }
    }

    actual fun play(spec: OGSynthSpec) {}
    actual fun playScene(scene: OGSynthScene) {}
    actual fun playSong(song: OGSynthSong) {}
    actual fun stop() {}
    actual fun release() {}
}
