package com.solidkey.painpoints.stage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import com.solidkey.painpoints.ai.OGSceneSpec
import com.solidkey.painpoints.ai.animatedAt
import com.solidkey.painpoints.ai.expanded
import com.solidkey.painpoints.ai.isLive
import com.solidkey.painpoints.ai.toSpecColor
import com.solidkey.painpoints.audio.synth.OGSynthPlayer
import com.solidkey.painpoints.fx.OGAuroraView
import com.solidkey.painpoints.fx.OGCrackView
import com.solidkey.painpoints.fx.OGFireflyView
import com.solidkey.painpoints.fx.OGLightningView
import com.solidkey.painpoints.fx.OGRippleView
import com.solidkey.painpoints.fx.OGShockwaveView
import com.solidkey.painpoints.fx.OGSlashView
import com.solidkey.painpoints.fx.OGSpeedLinesView
import com.solidkey.painpoints.fx.OGWaveView
import com.solidkey.painpoints.image.loading.loadImageFromResource
import com.solidkey.painpoints.look.OGLookSpec
import com.solidkey.painpoints.particle.OGParticleView
import kotlinx.coroutines.isActive

/**
 * Live, on-screen player for an [OGStage] — the "play" half of the engine. It runs the stage's
 * timeline on Compose's frame clock (so it holds 60fps), fits the fixed [OGStage.width] ×
 * [OGStage.height] canvas into the available space (keeping its aspect), paints the [OGStage.background]
 * base coat, then draws each visible layer back-to-front: its content transformed by one shared
 * timeline clock and graded by its [OGLookSpec] / [com.solidkey.painpoints.look.OGBlendMode].
 *
 * Two modes, mirroring [com.solidkey.painpoints.compositor.OGCompositionView]:
 * - **Playing** (default, [positionMs] `= null`): advances on its own, looping when [loop] is true,
 *   reporting the current time via [onProgress]. Toggle [isPlaying] to pause/resume in place.
 * - **Controlled** ([positionMs] set): shows exactly that instant and ignores the internal clock —
 *   wire a slider straight to it for a scrubber.
 *
 * While playing, the stage's [OGStage.cues] fire as the clock passes them — a built-in synth sound
 * and/or a haptic tap — unless [playSound] is `false`. Scrubbing ([positionMs]) never fires cues.
 * Pass the app's [synth] so cue sounds share its mix (bus volumes, mute, ducking); without one the
 * view makes its own player for a stage that has cues.
 *
 * With [loop] `false` the clock stops at the end: [onFinished] fires once and the frame loop ends —
 * use it to dismiss a one-shot reel instead of guessing its length.
 *
 * Every layer's **transform** (the keyframe tracks) and every **scene** layer are closed-form
 * t-addressable, so they scrub exactly. A **particle** layer runs its own stateful, seeded simulation
 * and plays live; while controlled it freezes in place (the live preview does not retro-address it to an
 * arbitrary t — the off-screen exporter, [OGStage.exportGif], re-simulates it deterministically instead).
 *
 * Performance: the clock is read only in the draw phase (layer transforms, opacity, grades and the
 * time-driven content all draw from it), so a playing stage redraws every frame but recomposes only
 * when a layer enters or leaves (or a cutout swaps frame). A tappable layer's hit area follows where
 * it is drawn, transform and tap reaction included.
 */
@Composable
fun OGStageView(
    stage: OGStage,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    loop: Boolean = true,
    positionMs: Long? = null,
    onProgress: ((timeMs: Long) -> Unit)? = null,
    playSound: Boolean = true,
    onFinished: (() -> Unit)? = null,
    synth: OGSynthPlayer? = null,
) {
    // The play clock. It is read only in draw lambdas, layer hit tests and derived states, never directly
    // in composition, so a playing stage redraws each frame without recomposing.
    val clock = remember(stage) { mutableLongStateOf(0L) }
    val position = rememberUpdatedState(positionMs)
    val timeNow: () -> Long = remember(stage) { { position.value ?: clock.longValue } }
    // Sound/haptic cues: the app's player if given, else one of our own only for a stage that has cues.
    val cueSynth = synth ?: if (playSound && stage.cues.isNotEmpty()) OGSynthPlayer.create() else null
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnFinished by rememberUpdatedState(onFinished)
    val haptics = LocalHapticFeedback.current
    // A tap on a PLAY_PAUSE layer toggles this; it ANDs with isPlaying so the host's flag still wins.
    var userPaused by remember(stage) { mutableStateOf(false) }
    // Active tap reactions, keyed by layer id (re-tapping a layer restarts its reaction). Each carries
    // how long it has been settling; the ticker below advances them and drops them when they reach rest.
    // Read only in the draw phase and the hit test, like the clock.
    val reactions = remember(stage) { mutableStateMapOf<String, Reaction>() }
    var reactionsLive by remember(stage) { mutableStateOf(false) }
    val controlled = positionMs != null

    LaunchedEffect(stage, isPlaying, loop, controlled, userPaused, playSound, cueSynth) {
        if (controlled || !isPlaying || userPaused) return@LaunchedEffect
        val duration = stage.durationMs.coerceAtLeast(1L)
        if (!loop && clock.longValue >= duration) return@LaunchedEffect   // already finished
        var last = withFrameMillis { it }
        var finished = false
        while (isActive && !finished) {
            withFrameMillis { now ->
                val dt = now - last
                last = now
                val from = clock.longValue
                if (playSound) {
                    stage.forEachCuePassed(from, dt, loop) { cue ->
                        cue.sound?.let { cueSynth?.playNamed(it, cue.volume, cue.pan, cue.reverb) }
                        if (cue.haptic) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                var t = from + dt
                if (t >= duration) {
                    if (loop) t %= duration else { t = duration; finished = true }
                }
                clock.longValue = t
                currentOnProgress?.invoke(t)
            }
        }
        if (finished) currentOnFinished?.invoke()
    }

    // Reaction ticker — runs ONLY while a tap reaction is settling (gated on [reactionsLive]), so an idle
    // or paused stage adds no frame loop of its own. It advances each live reaction on the frame clock
    // and removes it once it reaches rest; when the last one finishes it flips [reactionsLive] off and
    // suspends. This is independent of the play clock, so a reaction animates even while paused / scrubbed.
    LaunchedEffect(stage, reactionsLive) {
        if (!reactionsLive) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (isActive) {
            var anyLeft = false
            withFrameMillis { now ->
                val dt = (now - last).coerceAtLeast(0L)
                last = now
                for ((id, r) in reactions.entries.toList()) {
                    val e = r.elapsedMs + dt
                    if (e >= r.durationMs) reactions.remove(id)
                    else {
                        reactions[id] = r.copy(elapsedMs = e)
                        anyLeft = true
                    }
                }
            }
            if (!anyLeft) {
                reactionsLive = false
                break
            }
        }
    }

    // Dispatch a layer's tap: a visual reaction starts/restarts its spring; a navigation action drives
    // the player's own clock (only when this view owns it — a controlled/scrubbed view leaves the clock
    // to its host, so seek / play-pause are no-ops there).
    val onLayerTap: (String, OGStageTrigger) -> Unit = tap@{ layerId, trig ->
        when (trig.action) {
            OGTapAction.SEEK -> if (!controlled) {
                clock.longValue = (trig.seekMs ?: 0L).coerceIn(0L, stage.durationMs.coerceAtLeast(0L))
                onProgress?.invoke(clock.longValue)
            }
            OGTapAction.PLAY_PAUSE -> if (!controlled) userPaused = !userPaused
            else -> {
                reactions[layerId] = Reaction(trig.action, trig.strength, trig.durationMs.coerceAtLeast(1L), 0L)
                reactionsLive = true
            }
        }
    }

    // Which layers are on screen only changes at their start/end times: recompose then, not every frame.
    val visibility = remember(stage) { OGStageVisibility(stage.layers, stage.durationMs) }
    val visible by remember(visibility) { derivedStateOf { visibility.visibleAt(timeNow()) } }
    val livePlay = isPlaying && !controlled && !userPaused
    val bg = stage.background?.toSpecColor()

    // One tap handler for every tappable layer (they are transformed in the draw phase, which Compose's
    // own hit testing cannot see); none at all when nothing on the stage is tappable, as before.
    val currentOnLayerTap by rememberUpdatedState(onLayerTap)
    val taps = remember(stage) {
        if (stage.layers.none { it.onTap != null }) null
        else StageTaps(stage, visibility, timeNow, reactions) { layer ->
            layer.onTap?.let { currentOnLayerTap(layer.id, it) }
        }
    }

    Box(if (taps != null) modifier.ogStageTaps(taps) else modifier, contentAlignment = Alignment.Center) {
        val stageBox = Modifier
            .fillMaxSize()
            .aspectRatio(stage.aspect)
            .clipToBounds()
            .then(if (bg != null) Modifier.background(bg) else Modifier)
            .then(if (taps != null) Modifier.onPlaced { taps.stageCoordinates = it } else Modifier)
        Box(stageBox) {
            for (i in visible) {
                val layer = stage.layers[i]
                key(layer.id) {
                    StageLayerBox(layer = layer, timeNow = timeNow, reactions = reactions, livePlay = livePlay)
                }
            }
        }
    }
}

/** A tap reaction in flight: which [action] it is, its [strength] / [durationMs], and how long it has
 *  been settling ([elapsedMs]). The ticker in [OGStageView] advances [elapsedMs] each frame. */
private data class Reaction(
    val action: OGTapAction,
    val strength: Float,
    val durationMs: Long,
    val elapsedMs: Long,
)

/** The transform this in-flight reaction adds right now ([OGReactionTransform.IDENTITY] when none). */
private fun Reaction?.transform(): OGReactionTransform =
    this?.let { reactionTransformAt(it.action, it.strength, it.durationMs, it.elapsedMs) }
        ?: OGReactionTransform.IDENTITY

/**
 * Which layers are visible at a time, without allocating per frame. Visibility changes only at the
 * layers' start / end times, so the time line is cut at those boundaries: every time with the same
 * position among them (strictly between two, or exactly on one, since `endMs` is inclusive) sees the
 * same set. Each span's index list is built once and then reused, so a derived state over it only
 * changes (and recomposes) when the set really changes.
 */
internal class OGStageVisibility(private val layers: List<OGStageLayer>, private val durationMs: Long) {
    private val bounds: LongArray =
        layers.flatMap { listOf(it.startMs, it.endMs ?: durationMs) }.distinct().sorted().toLongArray()
    private val spans = arrayOfNulls<List<Int>>(2 * bounds.size + 1)

    /** The span [timeMs] falls in: `2k` = strictly before boundary `k`, `2k + 1` = exactly on it. */
    fun spanAt(timeMs: Long): Int {
        // k = how many boundaries lie strictly before timeMs (binary search; LongArray has none in common).
        var lo = 0
        var hi = bounds.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (bounds[mid] < timeMs) lo = mid + 1 else hi = mid
        }
        return if (lo < bounds.size && bounds[lo] == timeMs) 2 * lo + 1 else 2 * lo
    }

    /** Indices into the layers visible at [timeMs], back to front. The same instance for the same span. */
    fun visibleAt(timeMs: Long): List<Int> {
        val span = spanAt(timeMs)
        return spans[span] ?: layers.indices.filter { layers[it].isVisibleAt(timeMs, durationMs) }
            .also { spans[span] = it }
    }
}

/** The player's [OGStageTapTarget]: hit-tests against the live clock and reactions. */
private class StageTaps(
    private val stage: OGStage,
    private val visibility: OGStageVisibility,
    private val timeNow: () -> Long,
    private val reactions: Map<String, Reaction>,
    private val onTap: (OGStageLayer) -> Unit,
) : OGStageTapTarget {
    override var stageCoordinates: LayoutCoordinates? = null

    override fun layerAt(x: Float, y: Float, stageSize: IntSize): Int {
        val t = timeNow()
        return stageTopmostTappable(
            stage.layers, visibility.visibleAt(t), t,
            stageSize.width.toFloat(), stageSize.height.toFloat(), x, y,
        ) { id -> reactions[id].transform() }
    }

    override fun outside(index: Int, x: Float, y: Float, stageSize: IntSize): Boolean {
        val layer = stage.layers[index]
        return stageLayerOutOfBounds(
            layer, timeNow(), reactions[layer.id].transform(),
            stageSize.width.toFloat(), stageSize.height.toFloat(), x, y,
        )
    }

    override fun tap(index: Int) = onTap(stage.layers[index])
}

/**
 * One layer: its keyframed transform (PLUS any in-flight tap reaction), opacity and grade/blend, all
 * applied in the DRAW phase from the live clock, then its content. Nothing here changes per frame in
 * composition or in a node's layer parameters: a per-frame `graphicsLayer` makes Compose report a
 * layout change every frame (and, with an accessibility service on, re-walk the semantics tree).
 *
 * The content is recorded into the `opacity` layer (a `graphicsLayer` alpha: the same offscreen-group
 * semantics) around the `look` layer (the grade + blend, what `ogLook` does), nested in that order as
 * before. A static `graphicsLayer()` under them keeps the content's own redraws from re-recording its
 * siblings. Taps are handled by the player ([OGStageTapTarget]), which maps them through this same
 * transform ([stageLayerPose]).
 */
@Composable
private fun StageLayerBox(
    layer: OGStageLayer,
    timeNow: () -> Long,
    reactions: Map<String, Reaction>,
    livePlay: Boolean,
) {
    val opacity = rememberGraphicsLayer()
    val look = rememberGraphicsLayer()
    val localTime: () -> Long = remember(layer, timeNow) { { (timeNow() - layer.startMs).coerceAtLeast(0L) } }
    val blend = remember(layer.blend) { layer.blend.toBlendMode() }
    val scene = (layer.content as? OGStageContent.Scene)?.scene

    val m = Modifier
        .fillMaxSize()
        .drawWithContent {
            val t = timeNow()
            // A scene's OWN live grade (its day->night) wins over the layer's static look. Read the look
            // channel DIRECTLY (motion.lookAt, falling back to the scene's base look) — never via
            // sceneFrameAt(), which would re-sanitize + re-expand every region each frame for one grade.
            val effLook: OGLookSpec? = if (scene != null) {
                scene.motion?.lookAt((t - layer.startMs).coerceAtLeast(0L) / 1000f) ?: scene.look ?: layer.look
            } else {
                layer.look
            }
            val graded = (effLook != null && !effLook.isIdentity) || blend != BlendMode.SrcOver
            if (graded) {
                look.record { this@drawWithContent.drawContent() }
                look.colorFilter = (effLook ?: OGLookSpec.Identity).colorFilter
                look.blendMode = blend
            }
            opacity.record { if (graded) drawLayer(look) else this@drawWithContent.drawContent() }
            opacity.alpha = layer.opacity.valueAt(t).coerceIn(0f, 1f)
            stageLayerPose(layer, t, reactions[layer.id].transform(), size.width, size.height) { tx, ty, s, rot ->
                withTransform({
                    translate(tx, ty)
                    rotate(rot, center)
                    scale(s, s, center)
                }) { drawLayer(opacity) }
            }
        }
        .graphicsLayer()

    Box(m) {
        when (val c = layer.content) {
            is OGStageContent.Solid -> {
                val col = c.color.toSpecColor()
                if (col != null) Box(Modifier.fillMaxSize().background(col))
            }

            is OGStageContent.Particles ->
                OGParticleView(c.particles, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Slash ->
                OGSlashView(c.slash, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Lightning ->
                OGLightningView(c.lightning, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.SpeedLines ->
                OGSpeedLinesView(c.speedLines, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Scene ->
                SceneLayerCanvas(c.scene, localTime, Modifier.fillMaxSize())

            is OGStageContent.Text ->
                TextLayerCanvas(c, localTime, Modifier.fillMaxSize())

            is OGStageContent.Image ->
                ImageLayerBox(c, localTime, Modifier.fillMaxSize())

            is OGStageContent.Cloth ->
                ClothLayerCanvas(c, localTime, Modifier.fillMaxSize())

            is OGStageContent.Wave ->
                OGWaveView(c.wave, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Crack -> CrackLayer(c, localTime)

            is OGStageContent.Shockwave -> ShockwaveLayer(c, localTime)

            is OGStageContent.Aurora ->
                OGAuroraView(c.aurora, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Ripple ->
                OGRippleView(c.ripple, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Firefly ->
                OGFireflyView(c.firefly, Modifier.fillMaxSize(), playing = livePlay)
        }
    }
}

/** A crack layer. The view takes its progress as a plain value, so only this small scope recomposes
 *  while the progress track moves (and never for a constant one). */
@Composable
private fun CrackLayer(c: OGStageContent.Crack, localTime: () -> Long) {
    val progress by remember(c, localTime) { derivedStateOf { c.progress.valueAt(localTime()) } }
    OGCrackView(c.crack, Modifier.fillMaxSize(), originX = c.originX, originY = c.originY, progress = progress)
}

/** A shockwave layer; see [CrackLayer]. */
@Composable
private fun ShockwaveLayer(c: OGStageContent.Shockwave, localTime: () -> Long) {
    val progress by remember(c, localTime) { derivedStateOf { c.progress.valueAt(localTime()) } }
    OGShockwaveView(c.shockwave, Modifier.fillMaxSize(), cx = c.originX, cy = c.originY, progress = progress)
}

/** A wind-blown cloth/hair strip at its layer-local time — drawn through the SAME deterministic
 *  [drawOGStageClothFrame] the export uses, so preview and exported frames match exactly. */
@Composable
private fun ClothLayerCanvas(c: OGStageContent.Cloth, localTime: () -> Long, modifier: Modifier) {
    Canvas(modifier) {
        drawOGStageClothFrame(c, localTime() / 1000f)
    }
}

/**
 * Draw a **raster-cutout** layer: every [frames][OGStageContent.Image.frames] resource is loaded once
 * (the shared loader caches by name, so a blink re-shows frames with no re-decode or flicker), and the
 * frame for the layer-local time is picked and drawn — centred and fit within the content's
 * `widthFrac × heightFrac` of the box. Only a frame change recomposes. The layer's transform / grade /
 * blend / opacity are applied by the caller ([StageLayerBox]), so this draws the pixels straight (the
 * same split as the other kinds). Transparent until the first decode arrives (no placeholder box), so a
 * cutout composites cleanly.
 */
@Composable
private fun ImageLayerBox(c: OGStageContent.Image, localTime: () -> Long, modifier: Modifier) {
    val loaded = remember(c.frames) { mutableStateMapOf<String, Painter>() }
    for (f in c.frames) {
        loadImageFromResource(f.resource) { p -> loaded[f.resource] = p }
    }
    val frame by remember(c, localTime) { derivedStateOf { c.frameIndexAt(localTime()) } }
    val current = c.frames.getOrNull(frame)?.resource
    val painter = current?.let { loaded[it] }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (painter != null) {
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(c.widthFrac.coerceIn(0f, 1f))
                    .fillMaxHeight(c.heightFrac.coerceIn(0f, 1f)),
            )
        }
    }
}

/**
 * Draw a styled-text layer centred in the box at its layer-local time. The glyph vectorization +
 * style compile are cached ([OGStageTextResources]); only the cheap per-frame styling + fill runs each
 * frame, and only for an animated style (a static one never reads the clock, so it never redraws with
 * it). The layer's grade / blend / opacity are applied by the caller ([StageLayerBox]), so this draws
 * with identity — the same split as [SceneLayerCanvas] (and matched by the exporter's shared draw path).
 */
@Composable
private fun TextLayerCanvas(c: OGStageContent.Text, localTime: () -> Long, modifier: Modifier) {
    val res = remember(c) { OGStageTextResources.of(c) }
    val animated = res.style?.isAnimated == true
    Canvas(modifier) {
        drawOGStageTextFrame(res, c.size, size.width, size.height, if (animated) localTime() else 0L)
    }
}

/**
 * Draw a vector [scene] at its layer-local time. The scene is sanitized + expanded ONCE (scatter
 * stamped into regions) and each region's paint (colours, gradient, glow, texture strokes) resolved
 * once. A still scene builds its paths + brushes once per size and never redraws with the clock; a
 * live one re-evaluates each region with [animatedAt] per frame into one reused path. Fills +
 * gradients + opacity + motion are rendered; the scene's whole-frame grade is applied by the caller.
 */
@Composable
private fun SceneLayerCanvas(scene: OGSceneSpec, localTime: () -> Long, modifier: Modifier) {
    val expanded = remember(scene) { scene.sanitized().expanded() }
    val paints = remember(expanded) { expanded.shapes.map { OGSceneRegionPaint(it) } }
    val background = remember(scene) { scene.background?.toSpecColor() }
    val live = remember(scene) { scene.isLive }
    if (live) {
        val geometry = remember { OGSceneRegionGeometry() }
        Canvas(modifier) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val tSec = localTime() / 1000f
            val sceneBg = scene.motion?.backgroundAt(tSec) ?: background
            if (sceneBg != null) drawRect(sceneBg)
            val shapes = expanded.shapes
            for (i in shapes.indices) drawOGSceneRegion(geometry, shapes[i].animatedAt(tSec), paints[i], w, h)
        }
    } else {
        Spacer(
            modifier.drawWithCache {
                val w = size.width
                val h = size.height
                val sized = w > 0f && h > 0f
                val regions = if (!sized) emptyList() else expanded.shapes.mapIndexed { i, s ->
                    OGSceneRegionGeometry().apply { set(s.points, w, h, paints[i]) }
                }
                onDrawBehind {
                    if (!sized) return@onDrawBehind
                    if (background != null) drawRect(background)
                    for (i in regions.indices) drawOGSceneRegion(regions[i], paints[i], expanded.shapes[i].opacity)
                }
            },
        )
    }
}
