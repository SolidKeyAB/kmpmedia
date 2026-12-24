package com.solidkey.painpoints.depth

import androidx.compose.ui.geometry.Rect

/** Height of a sky cloud's box relative to its half-width `rw` (a 2.5:1 box). */
private const val SKY_CLOUD_HEIGHT = 0.8f

/** The box a sky cloud of half-width [rw] fills, centred on ([cx], [cy]). */
internal fun cloudRect(cx: Float, cy: Float, rw: Float): Rect {
    val half = rw * SKY_CLOUD_HEIGHT * 0.5f
    return Rect(cx - rw, cy - half, cx + rw, cy + half)
}
