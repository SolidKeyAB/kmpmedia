package com.solidkey.painpoints.audio.synth

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.get
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPCMBuffer
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.dataWithBytes
import platform.Foundation.writeToFile

/**
 * Decode through `AVAudioFile` (it reads from a URL, so the bytes go to a temp file first). The
 * processing format is deinterleaved float; channels are averaged to mono.
 */
@OptIn(ExperimentalForeignApi::class)
internal actual suspend fun ogPlatformDecodeAudio(bytes: ByteArray): OGPcm? = withContext(Dispatchers.IO) {
    val path = NSTemporaryDirectory() + "ogdecode-" + NSUUID().UUIDString
    try {
        val data = bytes.usePinned { NSData.dataWithBytes(it.addressOf(0), bytes.size.toULong()) }
        if (!data.writeToFile(path, atomically = false)) return@withContext null
        val file = AVAudioFile(forReading = NSURL.fileURLWithPath(path), error = null)
        val frames = file.length.toInt()
        if (frames <= 0) return@withContext null
        val buffer = AVAudioPCMBuffer(pCMFormat = file.processingFormat, frameCapacity = frames.toUInt()) ?: return@withContext null
        if (!file.readIntoBuffer(buffer, error = null)) return@withContext null
        val channels = file.processingFormat.channelCount.toInt()
        val n = buffer.frameLength.toInt()
        val chData = buffer.floatChannelData ?: return@withContext null
        val out = FloatArray(n)
        for (c in 0 until channels) {
            val ch = chData[c] ?: continue
            for (i in 0 until n) out[i] += ch[i] / channels
        }
        OGPcm(out, file.processingFormat.sampleRate.toInt())
    } catch (e: Throwable) {
        null
    } finally {
        NSFileManager.defaultManager.removeItemAtPath(path, error = null)
    }
}
