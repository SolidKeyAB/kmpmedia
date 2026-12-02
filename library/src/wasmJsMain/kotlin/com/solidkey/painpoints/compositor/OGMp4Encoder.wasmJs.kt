package com.solidkey.painpoints.compositor

internal actual class OGMp4Encoder actual constructor(
    width: Int, height: Int, fps: Int, bitRate: Int
) {
    actual fun encodeFrame(argb: IntArray) {
        throw NotImplementedError("MP4 encoding not supported on web")
    }

    actual fun finish(): ByteArray {
        throw NotImplementedError("MP4 encoding not supported on web")
    }

    actual fun abort() {}
}
