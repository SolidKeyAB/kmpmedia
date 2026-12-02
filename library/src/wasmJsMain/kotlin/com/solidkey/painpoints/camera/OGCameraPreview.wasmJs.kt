package com.solidkey.painpoints.camera

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.skia.Image as SkiaImage
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

// Starts the WebRTC camera feed, draws each frame to an offscreen canvas, encodes as JPEG and
// calls onFrame(base64) each RAF tick. Returns a JS cleanup function.
@JsFun("""
(facingStr, onFrame, onError) => {
    const facing = facingStr === 'FRONT' ? 'user' : 'environment';
    const video = document.createElement('video');
    video.autoplay = true; video.muted = true; video.playsInline = true;
    const canvas = document.createElement('canvas');
    const ctx = canvas.getContext('2d');
    let running = true;
    let rafId = 0;
    let stream = null;

    function loop() {
        if (!running) return;
        if (video.readyState >= 2 && canvas.width > 0) {
            ctx.drawImage(video, 0, 0);
            const dataUrl = canvas.toDataURL('image/jpeg', 0.55);
            onFrame(dataUrl.substring(dataUrl.indexOf(',') + 1));
        }
        rafId = requestAnimationFrame(loop);
    }

    navigator.mediaDevices.getUserMedia({ video: { facingMode: facing, width: 640, height: 480 } })
        .then(s => {
            stream = s;
            video.srcObject = s;
            video.onloadedmetadata = () => {
                canvas.width = video.videoWidth || 640;
                canvas.height = video.videoHeight || 480;
                video.play()
                    .then(() => { rafId = requestAnimationFrame(loop); })
                    .catch(e => onError(e.message || 'Play failed'));
            };
        })
        .catch(e => onError(e.message || 'Camera not available'));

    return () => {
        running = false;
        cancelAnimationFrame(rafId);
        if (stream) stream.getTracks().forEach(t => t.stop());
    };
}
""")
private external fun startWebCamera(facing: String, onFrame: (String) -> Unit, onError: (String) -> Unit): JsAny

@JsFun("(fn) => fn()")
private external fun invokeJsCleanup(fn: JsAny)

@OptIn(ExperimentalEncodingApi::class)
@Composable
actual fun OGCameraPreview(
    modifier: Modifier,
    shape: Shape,
    facing: OGCameraFacing,
    mirror: Boolean,
    rotationOverride: Int?,
    onError: ((String) -> Unit)?
) {
    var painter by remember { mutableStateOf<Painter?>(null) }

    DisposableEffect(facing) {
        val cleanup = startWebCamera(
            facing = facing.name,
            onFrame = { b64 ->
                try {
                    val bytes = Base64.decode(b64)
                    val bitmap = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
                    painter = BitmapPainter(bitmap)
                } catch (_: Exception) { /* drop frame on decode error */ }
            },
            onError = { err -> onError?.invoke(err) }
        )
        onDispose { invokeJsCleanup(cleanup) }
    }

    Box(modifier = modifier.clip(shape)) {
        painter?.let {
            Image(
                painter = it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}
