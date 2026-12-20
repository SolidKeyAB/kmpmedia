package com.solidkey.painpoints.haptics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UISelectionFeedbackGenerator

@Composable
actual fun rememberOGHaptics(): OGHaptics = remember {
    val selection = UISelectionFeedbackGenerator()
    val heavy = UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy)
    val notification = UINotificationFeedbackGenerator()
    OGHaptics { haptic ->
        when (haptic) {
            OGHaptic.TICK -> selection.selectionChanged()
            OGHaptic.THUD -> heavy.impactOccurred()
            OGHaptic.SUCCESS ->
                notification.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
            OGHaptic.REJECT ->
                notification.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeError)
        }
    }
}
