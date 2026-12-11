package com.solidkey.painpoints.audio.synth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSData
import platform.Foundation.create

actual class OGSynthPlayer {

    private var player: AVAudioPlayer? = null

    actual companion object {
        @Composable
        actual fun create(): OGSynthPlayer = remember { OGSynthPlayer() }
    }

    actual fun play(spec: OGSynthSpec) = playPcm(OGSynth(spec).render(), spec.sampleRate)

    actual fun playScene(scene: OGSynthScene) = playPcm(scene.render(), scene.sampleRate)

    actual fun playSong(song: OGSynthSong) = playPcm(song.render(), song.sampleRate)

    actual fun stop() {
        player?.stop()
        player = null
    }

    actual fun release() = stop()

    @OptIn(ExperimentalForeignApi::class)
    private fun playPcm(samples: FloatArray, sampleRate: Int) {
        if (samples.isEmpty()) return
        stop()
        val wav = OGWav.encode(samples, sampleRate)
        val data = wav.usePinned { NSData.create(bytes = it.addressOf(0), length = wav.size.toULong()) }
        val p = AVAudioPlayer(data = data, error = null) ?: return
        p.prepareToPlay()
        p.play()
        player = p
    }
}
