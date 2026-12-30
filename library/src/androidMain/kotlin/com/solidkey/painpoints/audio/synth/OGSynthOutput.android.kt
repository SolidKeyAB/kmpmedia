package com.solidkey.painpoints.audio.synth

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process

/**
 * Streams the engine through a stereo float `AudioTrack` (MODE_STREAM) from a dedicated thread. The blocking
 * `write` paces the loop; when the engine is idle (or [pause]d) the track pauses and the thread sleeps until [wake] / [resume].
 */
internal actual class OGSynthOutput actual constructor(private val engine: OGSynthEngine) {

    private val lock = Object()
    private var thread: Thread? = null
    private var running = false
    private var wakeRequested = false
    @Volatile private var paused = false

    actual fun wake(): Boolean {
        synchronized(lock) {
            wakeRequested = true
            if (thread == null) {
                val track = try { buildTrack() } catch (e: Exception) { return false }
                if (track.state != AudioTrack.STATE_INITIALIZED) { track.release(); return false }
                running = true
                thread = Thread({ loop(track) }, "OGSynthOutput").apply {
                    isDaemon = true
                    start()
                }
            }
            lock.notifyAll()
        }
        return true
    }

    actual fun pause() {
        synchronized(lock) { paused = true }
    }

    actual fun resume() {
        synchronized(lock) { paused = false }
        wake()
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
        // Audio scheduling class for this thread. Android's Process docs say the THREAD_PRIORITY_*
        // levels go through Process.setThreadPriority on the calling thread, not java.lang.Thread
        // priorities (which do not map to it).
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val block = FloatArray(BLOCK_FRAMES * 2)
        try {
            track.play()
            while (true) {
                if ((paused || engine.isIdle) && !sleepUntilWoken(track)) break
                engine.render(block)
                track.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING)
            }
        } finally {
            if (track.state == AudioTrack.STATE_INITIALIZED) track.stop()
            track.release()
        }
    }

    /** Pause the track until a voice arrives (and not paused); `false` when the output was closed instead. */
    private fun sleepUntilWoken(track: AudioTrack): Boolean {
        synchronized(lock) {
            if (paused || !wakeRequested) {
                track.pause()
                while (running && (paused || !wakeRequested)) lock.wait()
                if (running) track.play()
            }
            wakeRequested = false
            return running
        }
    }

    private fun buildTrack(): AudioTrack {
        val minBytes = AudioTrack.getMinBufferSize(
            engine.sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT,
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
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBytes, 2 * BLOCK_FRAMES * 2 * Float.SIZE_BYTES))
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        return builder.build()
    }

    private companion object {
        const val BLOCK_FRAMES = 512   // ≈ 11 ms at 48 kHz
    }
}

/**
 * The device's native output rate (commonly 48 kHz). Rendering at it lets the low-latency path run
 * without a resampler. Falls back to 44.1 kHz if the platform reports nothing usable.
 */
internal actual fun ogDefaultOutputSampleRate(): Int =
    AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC).takeIf { it in 8_000..192_000 } ?: 44_100
