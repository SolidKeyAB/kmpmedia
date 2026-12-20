package com.solidkey.painpoints.haptics

import android.view.HapticFeedbackConstants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OGHapticsAndroidTest {
    @Test
    fun api30PlusUsesConfirmAndReject() {
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, androidHapticConstant(OGHaptic.TICK, 30))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, androidHapticConstant(OGHaptic.THUD, 30))
        assertEquals(HapticFeedbackConstants.CONFIRM, androidHapticConstant(OGHaptic.SUCCESS, 30))
        assertEquals(HapticFeedbackConstants.REJECT, androidHapticConstant(OGHaptic.REJECT, 34))
    }

    @Test
    fun belowApi30SuccessIsVirtualKeyClickAndRejectIsSilent() {
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, androidHapticConstant(OGHaptic.SUCCESS, 29))
        assertNull(androidHapticConstant(OGHaptic.REJECT, 29))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, androidHapticConstant(OGHaptic.TICK, 24))
    }

    @Test
    fun fourHapticsAreDistinctOnApi30() {
        val constants = OGHaptic.entries.map { androidHapticConstant(it, 30) }
        assertEquals(constants.size, constants.toSet().size)
    }
}
