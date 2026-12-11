package com.solidkey.painpoints.audio.synth

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

actual class OGSynthPlayer {

    private var track: AudioTrack? = null

    actual companion object {
        @Composable
        actual fun create(): OGSynthPlayer = remember { OGSynthPlayer() }
    }

    actual fun play(spec: OGSynthSpec) {
        if (spec.durationMs <= 0f) return

        val samples = OGSynth(spec).render()
        if (samples.isEmpty()) return

        stop()

        val newTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(spec.sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * 4)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        newTrack.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        newTrack.play()
        track = newTrack
    }

    actual fun playScene(scene: OGSynthScene) {
        val sampleRate = scene.layers.firstOrNull()?.sampleRate ?: 44100
        val player = OGSynthScene.Player(scene)
        val totalSamples = scene.layers.filter { it.durationMs > 0f }
            .maxOfOrNull { (it.durationMs * sampleRate / 1000f).toInt() } ?: return
        val samples = FloatArray(totalSamples)
        player.read(samples)
        if (samples.isEmpty()) return
        stop()
        val newTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * 4)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        newTrack.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        newTrack.play()
        track = newTrack
    }

    actual fun playSong(song: OGSynthSong) {
        val samples = song.render()
        if (samples.isEmpty()) return
        stop()
        val sampleRate = song.sampleRate
        val newTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * 4)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        newTrack.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        newTrack.play()
        track = newTrack
    }

    actual fun stop() {
        track?.let {
            if (it.state == AudioTrack.STATE_INITIALIZED) it.stop()
            it.release()
        }
        track = null
    }

    actual fun release() = stop()
}
