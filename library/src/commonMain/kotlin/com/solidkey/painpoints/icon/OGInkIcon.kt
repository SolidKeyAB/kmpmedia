package com.solidkey.painpoints.icon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A **hand-inked icon**: an [OGInkGlyph] stroked with round caps and a per-[seed] rough edge, so it
 * reads as drawn with the same pen as the library's sketched controls. Drop it into a round
 * [com.solidkey.painpoints.control.OGControl] for an icon button.
 *
 * ### Cost
 * The roughened path is built once per size / glyph / seed in `drawWithCache`; a frame only strokes
 * it. Nothing animates, so an idle icon costs no frames.
 *
 * @param glyph what to draw, e.g. [OGInkGlyph.Back] or your own glyph.
 * @param contentDescription spoken label; `null` when the icon is decorative or sits inside a control
 *   that already has one.
 * @param size the icon box (square).
 * @param color the ink colour.
 * @param strokeWidth the pen width; [Dp.Unspecified] (default) = 9% of [size].
 * @param roughness how shaky the hand is, as a fraction of [size] (`0` = clean geometry).
 * @param seed varies the rough edge so repeated icons don't look stamped.
 */
@Composable
fun OGInkIcon(
    glyph: OGInkGlyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = Color.Black,
    strokeWidth: Dp = Dp.Unspecified,
    roughness: Float = OGInkGlyph.DEFAULT_ROUGHNESS,
    seed: Int = 0,
) {
    val semantics = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    } else {
        Modifier
    }
    Box(
        modifier
            .then(semantics)
            .size(size)
            .drawWithCache {
                val pen = if (strokeWidth == Dp.Unspecified) this.size.minDimension * 0.09f else strokeWidth.toPx()
                // Inset by half the pen so round caps stay inside the box.
                val inset = pen / 2f
                val path = glyph.toPath(this.size.width - pen, this.size.height - pen, roughness, seed, inset, inset)
                val stroke = Stroke(width = pen, cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind { drawPath(path, color, style = stroke) }
            },
    )
}

/**
 * The glyph [inked] into a [width] × [height] box and offset by ([dx], [dy]), as one stroke-ready
 * [Path]. Build it once and cache it (it allocates); stroke it with round caps.
 */
fun OGInkGlyph.toPath(
    width: Float,
    height: Float,
    roughness: Float = OGInkGlyph.DEFAULT_ROUGHNESS,
    seed: Int = 0,
    dx: Float = 0f,
    dy: Float = 0f,
): Path = Path().apply {
    for (stroke in inked(width, height, roughness, seed)) {
        val pts = stroke.points
        if (pts.isEmpty()) continue
        moveTo(pts[0].x + dx, pts[0].y + dy)
        for (i in 1 until pts.size) lineTo(pts[i].x + dx, pts[i].y + dy)
        if (stroke.closed) close()
    }
}
