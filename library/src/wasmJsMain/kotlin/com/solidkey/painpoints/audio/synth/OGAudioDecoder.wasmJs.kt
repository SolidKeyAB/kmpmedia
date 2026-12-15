package com.solidkey.painpoints.audio.synth

import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * Decode with the browser's `decodeAudioData` (on a throwaway `OfflineAudioContext`, which needs no
 * user gesture). Channels are averaged to mono at the file's own rate.
 */
internal actual suspend fun ogPlatformDecodeAudio(bytes: ByteArray): OGPcm? {
    val input = ogNewBytes(bytes.size)
    for (i in bytes.indices) ogSetByte(input, i, bytes[i].toInt())
    val decoded: JsAny? = suspendCoroutine { cont ->
        ogDecodeAudioData(input, { result -> cont.resume(result) }, { cont.resume(null) })
    }
    val d = decoded ?: return null
    val n = ogDecodedLength(d)
    if (n <= 0) return null
    return OGPcm(FloatArray(n) { ogDecodedSample(d, it) }, ogDecodedRate(d))
}

@JsFun("(n) => new Uint8Array(n)")
private external fun ogNewBytes(n: Int): JsAny

@JsFun("(a, i, v) => { a[i] = v & 255; }")
private external fun ogSetByte(a: JsAny, i: Int, v: Int)

/** Decode, then pre-mix to one Float32Array; resolves `{ mono, rate }`. */
@JsFun("""
(bytes, onOk, onErr) => {
    try {
        const ctx = new OfflineAudioContext(1, 1, 44100);
        ctx.decodeAudioData(bytes.buffer).then((buf) => {
            const n = buf.length, ch = buf.numberOfChannels, mono = new Float32Array(n);
            for (let c = 0; c < ch; c++) { const d = buf.getChannelData(c); for (let i = 0; i < n; i++) mono[i] += d[i] / ch; }
            onOk({ mono: mono, rate: buf.sampleRate });
        }, () => onErr());
    } catch (e) { onErr(); }
}
""")
private external fun ogDecodeAudioData(bytes: JsAny, onOk: (JsAny) -> Unit, onErr: () -> Unit)

@JsFun("(d) => d.mono.length")
private external fun ogDecodedLength(d: JsAny): Int

@JsFun("(d, i) => d.mono[i]")
private external fun ogDecodedSample(d: JsAny, i: Int): Float

@JsFun("(d) => d.rate")
private external fun ogDecodedRate(d: JsAny): Int
