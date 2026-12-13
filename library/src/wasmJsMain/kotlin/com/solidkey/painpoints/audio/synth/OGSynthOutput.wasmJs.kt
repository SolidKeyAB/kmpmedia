package com.solidkey.painpoints.audio.synth

/** No web audio output yet: [wake] reports `false`, so the player returns finished voices. */
internal actual class OGSynthOutput actual constructor(engine: OGSynthEngine) {
    actual fun wake(): Boolean = false
    actual fun close() {}
}

internal actual fun ogDefaultOutputSampleRate(): Int = 44_100
