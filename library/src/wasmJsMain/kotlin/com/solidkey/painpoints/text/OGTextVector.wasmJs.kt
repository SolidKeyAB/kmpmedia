package com.solidkey.painpoints.text

import com.solidkey.painpoints.shape.OGPoint

actual fun ogVectorizeText(text: String, font: OGTextFont, quality: Int): OGTextOutline {
    // Web text vectorization requires Canvas 2D font path extraction — not yet implemented.
    // Returns Empty so callers degrade gracefully rather than crash.
    return OGTextOutline.Empty
}
