package com.solidkey.painpoints.image.processing

import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Density

actual enum class OGColorFilter {
    GRAYSCALE,
    SEPIA,
    INVERT
}

actual class OGPlatformBitmap

actual fun extractBitmap(painter: Painter, density: Density?): OGPlatformBitmap? = null

actual class OGImageProcessor {
    actual companion object {
        actual fun create(): OGImageProcessor = OGImageProcessor()
    }

    actual fun applyTransformations(
        image: Painter,
        density: Density?,
        transformations: List<OGImageTransformation>
    ): Painter = image // TODO: implement via Canvas API
}
