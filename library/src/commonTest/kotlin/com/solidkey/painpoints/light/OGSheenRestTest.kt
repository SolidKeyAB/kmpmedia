package com.solidkey.painpoints.light

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** ogSheen sleeps through the rest part of its period: [OGSheenSpec.restMsAt] says for how long. */
class OGSheenRestTest {

    @Test
    fun restMs_isZeroWhileSweeping_andTheTimeToTheNextSweepWhileResting() {
        val s = OGSheenSpec(periodMs = 1000f, dutyCycle = 0.4f, seed = 0)
        assertEquals(0f, s.restMsAt(0f))
        assertEquals(0f, s.restMsAt(399f))
        assertEquals(300f, s.restMsAt(700f), 1e-2f)
        assertEquals(300f, s.restMsAt(1700f), 1e-2f)
    }

    @Test
    fun restMs_agreesWithProgressAt() {
        val s = OGLight.GLINT.copy(seed = 5)
        var t = 0f
        while (t < 3 * s.periodMs) {
            val rest = s.restMsAt(t)
            if (rest > 0f) {
                assertNull(s.progressAt(t), "resting at $t")
                assertNull(s.progressAt(t + rest - 1f), "still resting just before the next sweep")
                assertNotNull(s.progressAt(t + rest + 1f), "sweeping right after the rest at $t")
            } else {
                assertNotNull(s.progressAt(t), "sweeping at $t")
            }
            t += 37f
        }
    }
}
