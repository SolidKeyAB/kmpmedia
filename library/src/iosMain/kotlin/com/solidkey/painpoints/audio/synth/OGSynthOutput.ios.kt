package com.solidkey.painpoints.audio.synth

import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.get
import kotlinx.cinterop.pointed
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.value
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioSourceNode
import platform.CoreAudioTypes.AudioBufferList

/**
 * Streams the engine through an `AVAudioEngine` whose stereo `AVAudioSourceNode` render callback pulls
 * blocks from [OGSynthEngine.render] on the Core Audio thread. Started on the first [wake]; restarted
 * if the system stopped it (e.g. a route change).
 */
@OptIn(ExperimentalForeignApi::class)
internal actual class OGSynthOutput actual constructor(private val engine: OGSynthEngine) {

    private var avEngine: AVAudioEngine? = null
    // Interleaved stereo scratch, sized for the largest common Core Audio slice so the render
    // callback never allocates (it only grows if the system ever asks for more).
    private var block = FloatArray(4096 * 2)
    private var paused = false

    actual fun wake(): Boolean {
        if (paused) return true   // the voice waits; resume() starts the engine
        val av = avEngine ?: build().also { avEngine = it }
        if (av.isRunning()) return true
        av.prepare()
        return av.startAndReturnError(null)
    }

    actual fun pause() {
        paused = true
        avEngine?.pause()
    }

    actual fun resume() {
        paused = false
        if (avEngine != null) wake()
    }

    actual fun close() {
        avEngine?.stop()
        avEngine = null
    }

    private fun build(): AVAudioEngine {
        val format = AVAudioFormat(standardFormatWithSampleRate = engine.sampleRate.toDouble(), channels = 2u)
        val node = AVAudioSourceNode(format = format) { isSilence, _, frameCount, outputData ->
            render(isSilence, frameCount.toInt(), outputData)
            0
        }
        return AVAudioEngine().apply {
            attachNode(node)
            connect(node, to = mainMixerNode, format = format)
        }
    }

    private fun render(isSilence: CPointer<BooleanVar>?, frames: Int, data: CPointer<AudioBufferList>?) {
        if (block.size < frames * 2) block = FloatArray(frames * 2)
        engine.render(block, frames)
        // The standard format is deinterleaved: buffer 0 = left, buffer 1 = right.
        val list = data?.pointed ?: return
        val left = list.mBuffers.get(0).mData?.reinterpret<FloatVar>() ?: return
        val right = if (list.mNumberBuffers >= 2u) list.mBuffers.get(1).mData?.reinterpret<FloatVar>() else null
        for (i in 0 until frames) {
            left[i] = block[2 * i]
            right?.set(i, block[2 * i + 1])
        }
        if (engine.isIdle) isSilence?.pointed?.value = true
    }
}

/** 44.1 kHz: `AVAudioEngine`'s mixer converts to the hardware rate. */
internal actual fun ogDefaultOutputSampleRate(): Int = 44_100
