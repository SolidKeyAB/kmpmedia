package com.solidkey.painpoints.audio.synth

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build

/**
 * Streams the engine through a float `AudioTrack` (MODE_STREAM) from a dedicated thread. The blocking
 * `write` paces the loop; when no voice is sounding the track pauses and the thread sleeps until [wake].
 */
internal actual class OGSynthOutput actual constructor(private val engine: OGSynthEngine) {

    private val lock = Object()
    private var thread: Thread? = null
    private var running = false
    private var wakeRequested = false

    actual fun wake(): Boolean {
        synchronized(lock) {
            wakeRequested = true
            if (thread == null) {
                val track = try { buildTrack() } catch (e: Exception) { return false }
                if (track.state != AudioTrack.STATE_INITIALIZED) { track.release(); return false }
                running = true
                thread = Thread({ loop(track) }, "OGSynthOutput").apply {
                    priority = Thread.MAX_PRIORITY
                    isDaemon = true
                    start()
                }
            }
            lock.notifyAll()
        }
        return true
    }

    actual fun close() {
        val t = synchronized(lock) {
            running = false
            lock.notifyAll()
            thread.also { thread = null }
        }
        t?.join(500)
    }

    private fun loop(track: AudioTrack) {
        val block = FloatArray(BLOCK_FRAMES)
        try {
            track.play()
            while (true) {
                if (engine.activeVoices == 0 && !sleepUntilWoken(track)) break
                engine.render(block)
                track.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING)
            }
        } finally {
            if (track.state == AudioTrack.STATE_INITIALIZED) track.stop()
            track.release()
        }
    }

    /** Pause the track until a voice arrives; `false` when the output was closed instead. */
    private fun sleepUntilWoken(track: AudioTrack): Boolean {
        synchronized(lock) {
            if (!wakeRequested) {
                track.pause()
                while (running && !wakeRequested) lock.wait()
                if (running) track.play()
            }
            wakeRequested = false
            return running
        }
    }

    private fun buildTrack(): AudioTrack {
        val minBytes = AudioTrack.getMinBufferSize(
            engine.sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT,
        )
        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(engine.sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBytes, 2 * BLOCK_FRAMES * Float.SIZE_BYTES))
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        return builder.build()
    }

    private companion object {
        const val BLOCK_FRAMES = 512   // ≈ 12 ms at 44.1 kHz
    }
}
