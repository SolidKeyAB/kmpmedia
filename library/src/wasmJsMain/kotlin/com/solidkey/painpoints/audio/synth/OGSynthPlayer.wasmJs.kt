package com.solidkey.painpoints.audio.synth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

actual class OGSynthPlayer {
    actual companion object {
        @Composable
        actual fun create(): OGSynthPlayer = remember { OGSynthPlayer() }
    }

    actual fun play(spec: OGSynthSpec) {
        // Web Audio API synthesis — not yet implemented for web target.
    }

    actual fun stop() {}
    actual fun release() {}
}
