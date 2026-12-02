package com.solidkey.painpoints.image.loading

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jetbrains.skia.Image as SkiaImage
import kotlin.coroutines.resume
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

// JS bridge: fetch URL → ArrayBuffer, return as base64 string (one round-trip, no per-byte interop)
@JsFun("""
    (url, onSuccess, onError) => {
        fetch(url)
            .then(r => r.arrayBuffer())
            .then(ab => {
                const bytes = new Uint8Array(ab);
                let binary = '';
                for (let i = 0; i < bytes.byteLength; i++) binary += String.fromCharCode(bytes[i]);
                onSuccess(btoa(binary));
            })
            .catch(e => onError(e.message || 'fetch failed'));
    }
""")
private external fun fetchAsBase64Async(url: String, onSuccess: (String) -> Unit, onError: (String) -> Unit)

@OptIn(ExperimentalEncodingApi::class)
private suspend fun fetchImagePainter(url: String): ImageBitmap? = suspendCancellableCoroutine { cont ->
    fetchAsBase64Async(
        url = url,
        onSuccess = { b64 ->
            if (!cont.isActive) return@fetchAsBase64Async
            try {
                val bytes = Base64.decode(b64)
                val skiaImage = SkiaImage.makeFromEncoded(bytes)
                cont.resume(skiaImage.toComposeImageBitmap())
            } catch (e: Exception) {
                cont.resume(null)
            }
        },
        onError = { _ -> if (cont.isActive) cont.resume(null) }
    )
}

// Simple bounded LRU cache — avoids re-fetching the same URL within a session
private const val CACHE_MAX = 24
private val imageCache = mutableMapOf<String, ImageBitmap>()

private fun cachePut(key: String, bmp: ImageBitmap) {
    if (imageCache.size >= CACHE_MAX) imageCache.keys.firstOrNull()?.let { imageCache.remove(it) }
    imageCache[key] = bmp
}

@Composable
actual fun loadImageFromUrl(url: String, onError: ((String) -> Unit)?, onLoaded: (Painter) -> Unit) {
    LaunchedEffect(url) {
        imageCache[url]?.let { onLoaded(BitmapPainter(it)); return@LaunchedEffect }
        val bitmap = fetchImagePainter(url)
        if (bitmap != null) {
            cachePut(url, bitmap)
            onLoaded(BitmapPainter(bitmap))
        } else {
            onError?.invoke("Failed to load image from URL: $url")
            onLoaded(ColorPainter(Color.Transparent))
        }
    }
}

@Composable
actual fun loadImageFromPath(path: String, onError: ((String) -> Unit)?, onLoaded: (Painter) -> Unit) {
    // No local file system on web — if path is a URL, delegate to loadImageFromUrl
    if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("blob:")) {
        loadImageFromUrl(path, onError, onLoaded)
    } else {
        LaunchedEffect(path) {
            onError?.invoke("loadImageFromPath: no file system on web. Use a URL instead.")
            onLoaded(ColorPainter(Color.Transparent))
        }
    }
}

@Composable
actual fun loadImageFromResource(resource: String, onError: ((String) -> Unit)?, onLoaded: (Painter) -> Unit) {
    LaunchedEffect(resource) {
        onError?.invoke("loadImageFromResource not supported on web. Use loadImageFromUrl.")
        onLoaded(ColorPainter(Color.Transparent))
    }
}

@Composable
actual fun getDefaultImagePath(imageName: String): String = imageName

actual fun isSupported(format: OGImageFormat): Boolean = when (format) {
    OGImageFormat.PNG, OGImageFormat.JPG, OGImageFormat.JPEG,
    OGImageFormat.GIF, OGImageFormat.WEBP, OGImageFormat.SVG -> true
    else -> false
}
