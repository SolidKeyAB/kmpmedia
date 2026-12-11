package com.solidkey.painpoints.audio.synth

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

actual class OGSynthPlayer {

    private var track: AudioTrack? = null

    actual companion object {
        @Composable
        actual fun create(): OGSynthPlayer = remember { OGSynthPlayer() }
    }

    actual fun play(spec: OGSynthSpec) =
        playPcm(OGSynth(spec).render(), spec.sampleRate, AudioAttributes.CONTENT_TYPE_SONIFICATION)

    actual fun playScene(scene: OGSynthScene) =
        playPcm(scene.render(), scene.sampleRate, AudioAttributes.CONTENT_TYPE_SONIFICATION)

    actual fun playSong(song: OGSynthSong) =
        playPcm(song.render(), song.sampleRate, AudioAttributes.CONTENT_TYPE_MUSIC)

    actual fun stop() {
        track?.let {
            if (it.state == AudioTrack.STATE_INITIALIZED) it.stop()
            it.release()
        }
        track = null
    }

    actual fun release() = stop()

    private fun playPcm(samples: FloatArray, sampleRate: Int, contentType: Int) {
        if (samples.isEmpty()) return
        stop()
        val newTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(contentType)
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
}
