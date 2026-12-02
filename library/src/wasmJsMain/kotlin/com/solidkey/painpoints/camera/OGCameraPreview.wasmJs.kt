package com.solidkey.painpoints.camera

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape

@Composable
actual fun OGCameraPreview(
    modifier: Modifier,
    shape: Shape,
    facing: OGCameraFacing,
    mirror: Boolean,
    rotationOverride: Int?,
    onError: ((String) -> Unit)?
) {
    onError?.invoke("OGCameraPreview not supported on web")
}
