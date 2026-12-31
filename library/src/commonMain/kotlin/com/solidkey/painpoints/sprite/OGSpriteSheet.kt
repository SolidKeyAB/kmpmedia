package com.solidkey.painpoints.sprite

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A **sprite sheet** (flipbook): one [image] holding equal-size frames on a grid of [columns] x [rows],
 * read left to right, top to bottom. [frameCount] may be less than `columns * rows` when the last
 * row is partly empty. Only even grids are supported (no per-frame atlas rectangles, no padding).
 *
 * Draw a frame with [OGSpriteView] or [drawFrame]; pick it from time with [frameAt]. Size the view
 * with [frameSize] (e.g. `Modifier.aspectRatio(sheet.frameSize.width / sheet.frameSize.height.toFloat())`).
 */
@Immutable
class OGSpriteSheet(
    val image: ImageBitmap,
    val columns: Int,
    val rows: Int,
    val frameCount: Int = columns * rows,
) {
    init {
        require(columns >= 1 && rows >= 1) { "columns and rows must be at least 1 (got $columns x $rows)" }
        require(frameCount in 1..columns * rows) { "frameCount must be in 1..${columns * rows} (got $frameCount)" }
    }

    /** The pixel size of one frame. */
    val frameSize: IntSize = IntSize(image.width / columns, image.height / rows)

    /** The top-left pixel of frame [index] in [image] (wrapped into `0 until frameCount`). */
    fun frameOffset(index: Int): IntOffset = spriteFrameOffset(index, columns, frameCount, frameSize)

    /**
     * The frame shown at [timeSec] when playing at [fps]: loops by default; with [loop] `false` it
     * holds the last frame once the run is over. Pure, so it is safe in the draw phase.
     */
    fun frameAt(timeSec: Float, fps: Float, loop: Boolean = true): Int = spriteFrameAt(timeSec, fps, frameCount, loop)
}

/** Pure grid maths behind [OGSpriteSheet.frameOffset] (no bitmap needed, so it is unit-testable). */
internal fun spriteFrameOffset(index: Int, columns: Int, frameCount: Int, frameSize: IntSize): IntOffset {
    val i = index.mod(frameCount)
    return IntOffset((i % columns) * frameSize.width, (i / columns) * frameSize.height)
}

/** Pure timing maths behind [OGSpriteSheet.frameAt]. */
internal fun spriteFrameAt(timeSec: Float, fps: Float, frameCount: Int, loop: Boolean): Int {
    val raw = floor(timeSec.coerceAtLeast(0f) * fps).toInt()
    return if (loop) raw.mod(frameCount) else raw.coerceIn(0, frameCount - 1)
}

/**
 * Draws frame [index] of [sheet] stretched over this scope's whole size. [filterQuality] defaults to
 * [FilterQuality.None] (crisp pixel art); use `Low`/`Medium` for painted sprites that get scaled.
 */
fun DrawScope.drawFrame(sheet: OGSpriteSheet, index: Int, filterQuality: FilterQuality = FilterQuality.None) {
    drawImage(
        image = sheet.image,
        srcOffset = sheet.frameOffset(index),
        srcSize = sheet.frameSize,
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        filterQuality = filterQuality,
    )
}

/**
 * Shows one frame of [sheet], filling the view's size (give it a size or aspect ratio through
 * [modifier]). [frame] is read in the draw phase, so animating it only redraws: drive it from a clock,
 * for example `val t = rememberOGFrameTime(); OGSpriteView(sheet, frame = { sheet.frameAt(t(), 12f) })`.
 * One `drawImage` per frame, nothing allocated.
 */
@Composable
fun OGSpriteView(
    sheet: OGSpriteSheet,
    frame: () -> Int,
    modifier: Modifier = Modifier,
    filterQuality: FilterQuality = FilterQuality.None,
) {
    Spacer(modifier.drawBehind { drawFrame(sheet, frame(), filterQuality) })
}
