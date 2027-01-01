package com.solidkey.painpoints.icon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A **hand-inked icon**: an [OGInkGlyph] drawn with an [OGInkPenSpec] and a per-[seed] rough edge, so
 * it reads as drawn with the same pen as the library's sketched controls. `pen = OGInkPenSpec.Bold` (or
 * any `body > 0`) gives the strokes a filled, inked body that matches bold filled lettering such as
 * `OGStyledText`. Drop it into a round [com.solidkey.painpoints.control.OGControl] for an icon button.
 *
 * ### Cost
 * The inked outline is built once per size / glyph / pen / seed in `drawWithCache`; a frame only fills
 * it. Nothing animates, so an idle icon costs no frames.
 *
 * @param glyph what to draw, e.g. [OGInkGlyph.Back] or your own glyph.
 * @param contentDescription spoken label; `null` when the icon is decorative or sits inside a control
 *   that already has one.
 * @param size the icon box (square).
 * @param color the ink colour.
 * @param pen the pen: width and roughness as fractions of [size], and the ink [OGInkPenSpec.body].
 * @param seed varies the rough edge so repeated icons don't look stamped.
 */
@Composable
fun OGInkIcon(
    glyph: OGInkGlyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = Color.Black,
    pen: OGInkPenSpec = OGInkPenSpec(),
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
                val penPx = pen.width * this.size.minDimension
                // Inset by the widest nib so round ends stay inside the box.
                val inset = penPx / 2f * pen.maxSwell()
                val path = glyph.toInkPath(
                    this.size.width - 2f * inset, this.size.height - 2f * inset, penPx, pen, seed, inset, inset,
                )
                onDrawBehind { drawPath(path, color) }
            },
    )
}

/**
 * The glyph [inked] into a [width] × [height] box and offset by ([dx], [dy]), as one stroke-ready
 * centre-line [Path] for your own canvas. Build it once and cache it (it allocates); stroke it with round
 * caps. For the filled, inked look [OGInkIcon] draws, use [toInkPath].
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
