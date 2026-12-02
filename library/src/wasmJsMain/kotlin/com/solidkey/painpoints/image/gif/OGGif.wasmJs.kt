package com.solidkey.painpoints.image.gif

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import com.solidkey.painpoints.source.OGSource

@Composable
actual fun rememberOGAnimatedPainter(
    source: OGSource,
    loop: Boolean,
    speed: Float,
    onError: ((String) -> Unit)?
): Painter? {
    onError?.invoke("OGAnimatedPainter (GIF) not yet implemented on web")
    return null
}
