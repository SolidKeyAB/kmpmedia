package com.solidkey.painpoints.image.loading

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.painter.Painter

@Composable
actual fun loadImageFromUrl(url: String, onError: ((String) -> Unit)?, onLoaded: (Painter) -> Unit) {
    onError?.invoke("loadImageFromUrl not yet implemented on web")
}

@Composable
actual fun loadImageFromPath(path: String, onError: ((String) -> Unit)?, onLoaded: (Painter) -> Unit) {
    onError?.invoke("loadImageFromPath not supported on web — use loadImageFromUrl")
}

@Composable
actual fun loadImageFromResource(resource: String, onError: ((String) -> Unit)?, onLoaded: (Painter) -> Unit) {
    onError?.invoke("loadImageFromResource not supported on web — use loadImageFromUrl")
}

@Composable
actual fun getDefaultImagePath(imageName: String): String = imageName

actual fun isSupported(format: OGImageFormat): Boolean = when (format) {
    OGImageFormat.PNG, OGImageFormat.JPG, OGImageFormat.JPEG,
    OGImageFormat.GIF, OGImageFormat.WEBP, OGImageFormat.SVG -> true
    else -> false
}
