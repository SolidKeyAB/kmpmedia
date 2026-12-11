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

    actual fun play(spec: OGSynthSpec) {
        if (spec.durationMs <= 0f) return
        val samples = OGSynth(spec).render()
        if (samples.isEmpty()) return
        stop()
        playWav(buildWav(samples, spec.sampleRate))
    }

    actual fun playScene(scene: OGSynthScene) {
        val sampleRate = scene.layers.firstOrNull()?.sampleRate ?: 44100
        val totalSamples = scene.layers.filter { it.durationMs > 0f }
            .maxOfOrNull { (it.durationMs * sampleRate / 1000f).toInt() } ?: return
        val mixed = FloatArray(totalSamples)
        OGSynthScene.Player(scene).read(mixed)
        if (mixed.isEmpty()) return
        stop()
        playWav(buildWav(mixed, sampleRate))
    }

    actual fun playSong(song: OGSynthSong) {
        val samples = song.render()
        if (samples.isEmpty()) return
        stop()
        playWav(buildWav(samples, song.sampleRate))
    }

    actual fun stop() {
        player?.stop()
        player = null
    }

    actual fun release() = stop()

    // ── helpers ───────────────────────────────────────────────────────────────

    @OptIn(ExperimentalForeignApi::class)
    private fun playWav(wav: ByteArray) {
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

    private fun buildWav(pcm: FloatArray, sampleRate: Int): ByteArray {
        val dataSize = pcm.size * 2
        val buf = ByteArray(44 + dataSize)
        fun Int.le4(off: Int) {
            buf[off] = (this and 0xff).toByte()
            buf[off + 1] = ((this shr 8) and 0xff).toByte()
            buf[off + 2] = ((this shr 16) and 0xff).toByte()
            buf[off + 3] = ((this shr 24) and 0xff).toByte()
        }
        fun Int.le2(off: Int) {
            buf[off] = (this and 0xff).toByte()
            buf[off + 1] = ((this shr 8) and 0xff).toByte()
        }
        buf[0] = 'R'.code.toByte(); buf[1] = 'I'.code.toByte()
        buf[2] = 'F'.code.toByte(); buf[3] = 'F'.code.toByte()
        (36 + dataSize).le4(4)
        buf[8] = 'W'.code.toByte(); buf[9] = 'A'.code.toByte()
        buf[10] = 'V'.code.toByte(); buf[11] = 'E'.code.toByte()
        buf[12] = 'f'.code.toByte(); buf[13] = 'm'.code.toByte()
        buf[14] = 't'.code.toByte(); buf[15] = ' '.code.toByte()
        16.le4(16); 1.le2(20); 1.le2(22)
        sampleRate.le4(24); (sampleRate * 2).le4(28); 2.le2(32); 16.le2(34)
        buf[36] = 'd'.code.toByte(); buf[37] = 'a'.code.toByte()
        buf[38] = 't'.code.toByte(); buf[39] = 'a'.code.toByte()
        dataSize.le4(40)
        var off = 44
        for (s in pcm) {
            val v = (s.coerceIn(-1f, 1f) * 32767f).toInt()
            buf[off++] = (v and 0xff).toByte()
            buf[off++] = ((v shr 8) and 0xff).toByte()
        }
        return buf
    }
}
