package com.solidkey.painpoints.image.svg

import androidx.compose.runtime.Composable

private fun devicePixelRatio(): String = js("String(window.devicePixelRatio)")

@Composable
actual fun getScreenDensity(): Float = devicePixelRatio().toFloatOrNull() ?: 1f
