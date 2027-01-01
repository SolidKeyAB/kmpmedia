package com.solidkey.painpoints.control

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.solidkey.painpoints.ai.LocalOGColorRoles
import com.solidkey.painpoints.motion.OGSpringSpec
import com.solidkey.painpoints.motion.OGSpringValue
import kotlin.math.abs

/** Where an [OGPopover] prefers to open relative to its anchor. It flips when there is no room. */
enum class OGPopoverPlacement { Below, Above }

/**
 * A **popover on an inked balloon**: the content sits in an [OGBalloonSpec] frame whose tail points at
 * the anchor, and it springs open from the tail tip. A lib-drawn replacement for a dropdown menu, a
 * tooltip or a small banner.
 *
 * Like a dropdown menu it anchors to its **parent layout**: put it in the same `Box` as the trigger.
 * ```
 * Box {
 *     OGControl(onClick = { open = true }, contentDescription = "Menu", spec = OGControlSpec().round()) {
 *         OGInkIcon(OGInkGlyph.Menu, contentDescription = null, color = Color.White)
 *     }
 *     OGPopover(expanded = open, onDismissRequest = { open = false }) {
 *         Column { /* menu rows */ }
 *     }
 * }
 * ```
 * It opens on the [placement] side, flips to the other when it would leave the window, and is kept
 * inside the window horizontally; the tail follows the anchor's centre. It is built on the common
 * `Popup`, so a tap outside or back dismisses it (`onDismissRequest`) where the platform supports it.
 *
 * ### Cost
 * The open / close spring runs on the frame clock only while it moves and stops when settled; the
 * scale and fade are applied in the draw phase (a `graphicsLayer` lambda), so opening never recomposes
 * the content. The balloon outline is built once per size.
 *
 * @param expanded whether the popover is open; closing plays the spring back before it is removed.
 * @param onDismissRequest called on a tap outside or back.
 * @param spec the balloon frame. Its tail edge and position are set by the popover to point at the
 *   anchor; its length, width and everything else are yours. A `null` tail gives a tail-less panel.
 * @param placement the preferred side.
 * @param gap the space between the anchor and the tail tip.
 * @param spring the open / close feel (`dampingRatio < 1` overshoots a little).
 */
@Composable
fun OGPopover(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    spec: OGBalloonSpec = OGBalloonSpec(),
    placement: OGPopoverPlacement = OGPopoverPlacement.Below,
    gap: Dp = 4.dp,
    spring: OGSpringSpec = OGSpringSpec(stiffness = 520f, dampingRatio = 0.62f),
    content: @Composable () -> Unit,
) {
    val progress = remember { OGSpringValue(0f) }
    var shown by remember { mutableStateOf(expanded) }
    // The draw-phase copy of the spring value (written each frame, read only in graphicsLayer).
    val drawn = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(expanded) {
        if (expanded) shown = true
        val target = if (expanded) 1f else 0f
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            progress.update(target, (now - last) / 1e9f, spring)
            last = now
            drawn.floatValue = progress.value
            if (abs(progress.value - target) < 1e-3f && abs(progress.velocity) < 1e-2f) {
                progress.snapTo(target)
                drawn.floatValue = target
                break
            }
        }
        if (!expanded) shown = false
    }
    if (!shown) return

    val gapPx = with(LocalDensity.current) { gap.roundToPx() }
    // Where the popup actually landed, so the tail can point back at the anchor.
    var aim by remember { mutableStateOf(PopoverAim(OGBalloonEdge.Top, 0.5f)) }
    val provider = remember(placement, gapPx) {
        OGPopoverPositionProvider(placement, gapPx) { if (it != aim) aim = it }
    }
    val roles = LocalOGColorRoles.current
    val placed = spec.tail?.let { spec.copy(tail = it.copy(edge = aim.edge, position = aim.position)) } ?: spec
    val origin = TransformOrigin(aim.position, if (aim.edge == OGBalloonEdge.Top) 0f else 1f)

    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Box(
            modifier
                .graphicsLayer {
                    val p = drawn.floatValue
                    val scale = 0.6f + 0.4f * p
                    scaleX = scale
                    scaleY = scale
                    alpha = p.coerceIn(0f, 1f)
                    transformOrigin = origin
                }
                .ogBalloon(placed, roles),
        ) { content() }
    }
}

/** Which edge the tail sits on and where along it (0..1 of the popup width). */
internal data class PopoverAim(val edge: OGBalloonEdge, val position: Float)

/**
 * Places the popup below (or above) its anchor, flips when it would leave the window, keeps it inside
 * the window horizontally, and reports where the anchor's centre falls along the popup's edge.
 */
internal class OGPopoverPositionProvider(
    private val placement: OGPopoverPlacement,
    private val gap: Int,
    private val onAim: (PopoverAim) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val (offset, aim) = placeOGPopover(anchorBounds, windowSize, popupContentSize, placement, gap)
        onAim(aim)
        return offset
    }
}

/** The pure placement maths behind [OGPopoverPositionProvider]. */
internal fun placeOGPopover(
    anchor: IntRect,
    window: IntSize,
    popup: IntSize,
    placement: OGPopoverPlacement,
    gap: Int,
): Pair<IntOffset, PopoverAim> {
    val below = anchor.bottom + gap
    val above = anchor.top - gap - popup.height
    val fitsBelow = below + popup.height <= window.height
    val fitsAbove = above >= 0
    val goBelow = when (placement) {
        OGPopoverPlacement.Below -> fitsBelow || !fitsAbove
        OGPopoverPlacement.Above -> !fitsAbove && fitsBelow
    }
    val y = if (goBelow) below else above
    val cx = anchor.left + anchor.width / 2
    val x = (cx - popup.width / 2).coerceIn(0, (window.width - popup.width).coerceAtLeast(0))
    val position = if (popup.width > 0) ((cx - x).toFloat() / popup.width).coerceIn(0f, 1f) else 0.5f
    return IntOffset(x, y) to PopoverAim(if (goBelow) OGBalloonEdge.Top else OGBalloonEdge.Bottom, position)
}
