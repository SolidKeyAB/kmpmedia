package com.solidkey.painpoints.haptics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** Vibration Web API; absent on iOS Safari, where this does nothing. */
private fun vibrate(pattern: String): Unit =
    js("{ if (navigator.vibrate) navigator.vibrate(JSON.parse(pattern)); }")

/** Milliseconds on/off per haptic, approximating the Android click effects. */
internal fun webVibrationPattern(haptic: OGHaptic): String = when (haptic) {
    OGHaptic.TICK -> "[8]"
    OGHaptic.SUCCESS -> "[20]"
    OGHaptic.THUD -> "[40]"
    OGHaptic.REJECT -> "[20,80,20]"
}

@Composable
actual fun rememberOGHaptics(): OGHaptics = remember {
    OGHaptics { haptic -> vibrate(webVibrationPattern(haptic)) }
}
