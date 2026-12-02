package com.solidkey.painpoints.ai

import androidx.compose.ui.graphics.ImageBitmap

actual fun ImageBitmap.toPngBytes(): ByteArray {
    // PNG encoding from ImageBitmap on web requires Canvas 2D — not yet implemented.
    throw NotImplementedError("toPngBytes not yet implemented on web")
}
