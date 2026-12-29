package com.solidkey.painpoints.text

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.solidkey.painpoints.shape.OGPoint
import com.solidkey.painpoints.style.OGStyle

/**
 * Run [style] over each glyph contour at [timeMs], returning the styled contours in em units — the
 * pure core behind [OGStyledText] (directly unit-testable without a platform text engine).
 */
fun OGTextOutline.styled(style: OGStyle, timeMs: Long): List<List<OGPoint>> =
    contours.map { style.apply(it, timeMs).outline }

/**
 * Fill [path] with this outline's contours run through [style] at [timeMs] (`null` = unstyled), in
 * pixels: an em is [emPx] px and the inked top sits at ([left], [top]). [path] is rewound first so
 * one instance can be reused across frames. Shared by [OGStyledText] and the stage text layer.
 */
internal fun OGTextOutline.buildFillPath(
    path: Path,
    style: OGStyle?,
    timeMs: Long,
    emPx: Float,
    left: Float = 0f,
    top: Float = 0f,
) {
    path.rewind()
    for (contour in contours) {
        val pts = style?.apply(contour, timeMs)?.outline ?: contour
        if (pts.size < 2) continue
        path.moveTo(left + pts[0].x * emPx, top + (pts[0].y - topEm) * emPx)
        for (i in 1 until pts.size) {
            path.lineTo(left + pts[i].x * emPx, top + (pts[i].y - topEm) * emPx)
        }
        path.close()
    }
}

/**
 * Draw [text] as **styled vector letters**: each glyph's outline is run through [style]
 * (`roughen` / `boil` / `smooth` / `wave` / …) so the letters themselves are hand-inked and — for a
 * time-varying style like boil or wave — alive. Perfect for a hand-drawn word-game tile.
 *
 * The vectorization is cached per `text` / `font` / `quality`, and the styled letter path is cached
 * too: it is rebuilt only when the size, style or colour changes, or, for an animated style
 * ([OGStyle.isAnimated]) with [animated] on, once per frame into the same reused path. A static style
 * runs no frame clock and costs nothing per frame, even while its parent recomposes or redraws. The
 * letters are filled (a terminal `pixelate` op is ignored here; its pre-pixelate outline is filled).
 *
 * @param style the drawing style applied to every glyph, e.g.
 *   `OGStyles.decode("""{"ops":[{"op":"roughen","amplitude":0.02,"detail":4},{"op":"boil","amplitude":0.012}]}""")`.
 * @param fontSize the em size; glyph em-units scale by this.
 * @param color the fill colour of the letters.
 * @param animated drive an animated style (`boil` / `wave`) on the frame clock; `false` = a static
 *   frame. Has no effect on a style that is not [OGStyle.isAnimated].
 */
@Composable
fun OGStyledText(
    text: String,
    style: OGStyle,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 48.sp,
    color: Color = Color.Black,
    font: OGTextFont = OGTextFont(),
    quality: Int = 64,
    animated: Boolean = true,
) {
    val outline = remember(text, font, quality) { ogVectorizeText(text, font, quality) }

    val clock = remember { mutableLongStateOf(0L) }
    if (animated && style.isAnimated) {
        LaunchedEffect(outline, style) {
            val start = withFrameMillis { it }
            while (true) withFrameMillis { clock.longValue = it - start }
        }
    }

    val density = LocalDensity.current
    val px = with(density) { fontSize.toPx() }
    val wDp = with(density) { (outline.widthEm * px).toDp() }
    val hDp = with(density) { (outline.heightEm * px).toDp() }

    // One reused Path. The cache block reads the clock state, so it re-runs only when the clock
    // ticks (animated style) or a key changes; a static style builds the path once.
    val path = remember { Path() }
    val draw = remember(outline, style, px, color) {
        Modifier.drawWithCache {
            outline.buildFillPath(path, style, clock.longValue, px)
            onDrawBehind { drawPath(path, color) }
        }
    }
    Spacer(modifier.size(wDp, hDp).then(draw))
}
