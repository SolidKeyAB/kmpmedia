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
 * Streams the engine through an `AVAudioEngine` whose `AVAudioSourceNode` render callback pulls
 * blocks from [OGSynthEngine.render] on the Core Audio thread. Started on the first [wake]; restarted
 * if the system stopped it (e.g. a route change).
 */
@OptIn(ExperimentalForeignApi::class)
internal actual class OGSynthOutput actual constructor(private val engine: OGSynthEngine) {

    private var avEngine: AVAudioEngine? = null
    private var block = FloatArray(0)

    actual fun wake(): Boolean {
        val av = avEngine ?: build().also { avEngine = it }
        if (av.isRunning()) return true
        av.prepare()
        return av.startAndReturnError(null)
    }

    actual fun close() {
        avEngine?.stop()
        avEngine = null
    }

    private fun build(): AVAudioEngine {
        val format = AVAudioFormat(standardFormatWithSampleRate = engine.sampleRate.toDouble(), channels = 1u)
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
        if (block.size < frames) block = FloatArray(frames)
        engine.render(block, frames)
        val out = data?.pointed?.mBuffers?.get(0)?.mData?.reinterpret<FloatVar>() ?: return
        for (i in 0 until frames) out[i] = block[i]
        if (engine.activeVoices == 0) isSilence?.pointed?.value = true
    }
}
