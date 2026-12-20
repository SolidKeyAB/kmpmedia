package com.solidkey.painpoints.haptics

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

@Composable
actual fun rememberOGHaptics(): OGHaptics {
    val view = LocalView.current
    return remember(view) {
        OGHaptics { haptic ->
            androidHapticConstant(haptic, Build.VERSION.SDK_INT)?.let(view::performHapticFeedback)
        }
    }
}

/**
 * AOSP effect per constant (PhoneWindowManager / HapticFeedbackVibrationProvider, API 27+):
 * CLOCK_TICK → texture tick, VIRTUAL_KEY and CONFIRM → click, LONG_PRESS → heavy click,
 * REJECT → double click. Below API 30 [OGHaptic.SUCCESS] uses VIRTUAL_KEY (the same click)
 * and [OGHaptic.REJECT] has no equivalent, so it returns null (no haptic).
 */
internal fun androidHapticConstant(haptic: OGHaptic, sdkInt: Int): Int? = when (haptic) {
    OGHaptic.TICK -> HapticFeedbackConstants.CLOCK_TICK
    OGHaptic.THUD -> HapticFeedbackConstants.LONG_PRESS
    OGHaptic.SUCCESS ->
        if (sdkInt >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.VIRTUAL_KEY
    OGHaptic.REJECT ->
        if (sdkInt >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else null
}
