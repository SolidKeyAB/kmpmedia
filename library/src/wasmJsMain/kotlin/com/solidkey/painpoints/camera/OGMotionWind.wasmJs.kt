package com.solidkey.painpoints.camera

import androidx.compose.runtime.Composable

@Composable
internal actual fun OGMotionWindCameraEffect(
    spec: OGMotionWindSpec,
    enabled: Boolean,
    onLumaFrame: (luma: ByteArray, timestampNanos: Long) -> Unit,
    onError: ((String) -> Unit)?
) {
    onError?.invoke("OGMotionWind camera not supported on web")
}
