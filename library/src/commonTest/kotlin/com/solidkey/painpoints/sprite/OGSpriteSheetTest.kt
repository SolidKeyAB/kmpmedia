package com.solidkey.painpoints.sprite

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class OGSpriteSheetTest {
    private val frame = IntSize(32, 48)

    @Test
    fun framesReadLeftToRightThenTopToBottom() {
        assertEquals(IntOffset(0, 0), spriteFrameOffset(0, columns = 4, frameCount = 10, frameSize = frame))
        assertEquals(IntOffset(96, 0), spriteFrameOffset(3, 4, 10, frame))
        assertEquals(IntOffset(0, 48), spriteFrameOffset(4, 4, 10, frame))
        assertEquals(IntOffset(32, 96), spriteFrameOffset(9, 4, 10, frame))
    }

    @Test
    fun indexWrapsIntoFrameCount() {
        assertEquals(spriteFrameOffset(0, 4, 10, frame), spriteFrameOffset(10, 4, 10, frame))
        assertEquals(spriteFrameOffset(9, 4, 10, frame), spriteFrameOffset(-1, 4, 10, frame))
    }

    @Test
    fun frameAtLoopsOrHolds() {
        assertEquals(0, spriteFrameAt(0f, fps = 12f, frameCount = 6, loop = true))
        assertEquals(5, spriteFrameAt(0.49f, 12f, 6, true))
        assertEquals(0, spriteFrameAt(0.5f, 12f, 6, true))
        assertEquals(5, spriteFrameAt(10f, 12f, 6, loop = false))
        assertEquals(0, spriteFrameAt(-1f, 12f, 6, true))
    }
}
