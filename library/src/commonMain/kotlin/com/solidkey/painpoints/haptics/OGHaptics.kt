package com.solidkey.painpoints.haptics

import androidx.compose.runtime.Composable

/**
 * The four game-feedback haptics, from lightest to heaviest feel.
 *
 * - [TICK]: light texture tick (drag step, hover, countdown second).
 * - [SUCCESS]: a single crisp click (valid move, word accepted).
 * - [THUD]: a heavy click (tile drop, impact, big moment).
 * - [REJECT]: a double click (invalid move, "that didn't work").
 */
enum class OGHaptic { TICK, SUCCESS, THUD, REJECT }

/**
 * Plays [OGHaptic] feedback through the platform's own system haptics.
 *
 * No permission is needed on any platform: Android uses `View.performHapticFeedback`
 * (no `VIBRATE`), iOS the UIKit feedback generators, web `navigator.vibrate`. The user's
 * system touch-feedback setting is respected on Android and iOS, and OEMs may tune the feel.
 *
 * Known gaps: Android below 11 (API 30) has no double-click constant, so [OGHaptic.REJECT]
 * plays nothing there. Web vibration only exists on Android browsers (no-op on iOS Safari).
 */
fun interface OGHaptics {
    fun perform(haptic: OGHaptic)
}

/** The platform [OGHaptics] for the current composition. */
@Composable
expect fun rememberOGHaptics(): OGHaptics
