package com.solidkey.painpoints.audio.synth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.set
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSData
import platform.Foundation.create

actual class OGSynthPlayer {

    private var player: AVAudioPlayer? = null

    actual companion object {
        @Composable
        actual fun create(): OGSynthPlayer = remember { OGSynthPlayer() }
    }

    @OptIn(ExperimentalForeignApi::class)
    actual fun play(spec: OGSynthSpec) {
        if (spec.durationMs <= 0f) return

        val wav = OGSynth(spec).renderWav()
        if (wav.isEmpty()) return

        stop()

        val data = memScoped {
            val nativeBytes = allocArray<ByteVar>(wav.size)
            wav.forEachIndexed { i, b -> nativeBytes[i] = b }
            NSData.create(bytes = nativeBytes, length = wav.size.toULong())
        } ?: return

        val p = AVAudioPlayer(data = data, error = null) ?: return
        p.prepareToPlay()
        p.play()
        player = p
    }

    actual fun stop() {
        player?.stop()
        player = null
    }

    actual fun release() = stop()
}
