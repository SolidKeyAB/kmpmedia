package com.solidkey.painpoints.stage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.solidkey.painpoints.audio.synth.OGSynthPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.solidkey.painpoints.fx.OGAuroraView
import com.solidkey.painpoints.fx.OGCrackView
import com.solidkey.painpoints.fx.OGFireflyView
import com.solidkey.painpoints.fx.OGRippleView
import com.solidkey.painpoints.fx.OGShockwaveView
import com.solidkey.painpoints.fx.OGWaveView
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import com.solidkey.painpoints.image.loading.loadImageFromResource
import com.solidkey.painpoints.ai.OGPlacedShapeSpec
import com.solidkey.painpoints.ai.OGSceneSpec
import com.solidkey.painpoints.ai.animatedAt
import com.solidkey.painpoints.ai.drawOGGlow
import com.solidkey.painpoints.ai.drawOGTexture
import com.solidkey.painpoints.ai.expanded
import com.solidkey.painpoints.ai.isLive
import com.solidkey.painpoints.ai.toSpecColor
import com.solidkey.painpoints.fx.OGLightningView
import com.solidkey.painpoints.fx.OGSlashView
import com.solidkey.painpoints.fx.OGSpeedLinesView
import com.solidkey.painpoints.look.OGBlendMode
import com.solidkey.painpoints.look.OGLookSpec
import com.solidkey.painpoints.look.ogLook
import com.solidkey.painpoints.particle.OGParticleView
import kotlinx.coroutines.isActive

/**
 * Live, on-screen player for an [OGStage] — the "play" half of the engine. It runs the stage's
 * timeline on Compose's frame clock (so it holds 60fps), fits the fixed [OGStage.width] ×
 * [OGStage.height] canvas into the available space (keeping its aspect), paints the [OGStage.background]
 * base coat, then draws each visible layer back-to-front: its content transformed by one shared
 * timeline clock and graded by its [OGLookSpec] / [OGBlendMode].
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
    var clockMs by remember(stage) { mutableStateOf(0L) }
    // Sound/haptic cues: the app's player if given, else one of our own only for a stage that has cues.
    val cueSynth = synth ?: if (playSound && stage.cues.isNotEmpty()) OGSynthPlayer.create() else null
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnFinished by rememberUpdatedState(onFinished)
    val haptics = LocalHapticFeedback.current
    // A tap on a PLAY_PAUSE layer toggles this; it ANDs with isPlaying so the host's flag still wins.
    var userPaused by remember(stage) { mutableStateOf(false) }
    // Active tap reactions, keyed by layer id (re-tapping a layer restarts its reaction). Each carries
    // how long it has been settling; the ticker below advances them and drops them when they reach rest.
    val reactions = remember(stage) { mutableStateMapOf<String, Reaction>() }
    var reactionsLive by remember(stage) { mutableStateOf(false) }
    val controlled = positionMs != null

    LaunchedEffect(stage, isPlaying, loop, controlled, userPaused, playSound, cueSynth) {
        if (controlled || !isPlaying || userPaused) return@LaunchedEffect
        val duration = stage.durationMs.coerceAtLeast(1L)
        if (!loop && clockMs >= duration) return@LaunchedEffect   // already finished
        var last = withFrameMillis { it }
        var finished = false
        while (isActive && !finished) {
            withFrameMillis { now ->
                val dt = now - last
                last = now
                if (playSound) {
                    stage.forEachCuePassed(clockMs, dt, loop) { cue ->
                        cue.sound?.let { cueSynth?.playNamed(it, cue.volume, cue.pan, cue.reverb) }
                        if (cue.haptic) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                var t = clockMs + dt
                if (t >= duration) {
                    if (loop) t %= duration else { t = duration; finished = true }
                }
                clockMs = t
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
                clockMs = (trig.seekMs ?: 0L).coerceIn(0L, stage.durationMs.coerceAtLeast(0L))
                onProgress?.invoke(clockMs)
            }
            OGTapAction.PLAY_PAUSE -> if (!controlled) userPaused = !userPaused
            else -> {
                reactions[layerId] = Reaction(trig.action, trig.strength, trig.durationMs.coerceAtLeast(1L), 0L)
                reactionsLive = true
            }
        }
    }

    val timeMs = positionMs ?: clockMs
    val livePlay = isPlaying && !controlled && !userPaused
    val bg = stage.background?.toSpecColor()

    Box(modifier, contentAlignment = Alignment.Center) {
        val stageBox = Modifier
            .fillMaxSize()
            .aspectRatio(stage.aspect)
            .clipToBounds()
            .then(if (bg != null) Modifier.background(bg) else Modifier)
        Box(stageBox) {
            for (layer in stage.layers) {
                if (!layer.isVisibleAt(timeMs, stage.durationMs)) continue
                val trigger = layer.onTap
                key(layer.id) {
                    StageLayerBox(
                        r = layer.resolveAt(timeMs),
                        reaction = reactions[layer.id],
                        tappable = trigger != null,
                        onTap = { if (trigger != null) onLayerTap(layer.id, trigger) },
                        livePlay = livePlay,
                    )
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

/**
 * One resolved layer: transform via a [graphicsLayer] (the keyframed transform PLUS any in-flight tap
 * [reaction]), grade/blend via [ogLook], then its content. When [tappable], a tap gesture on the
 * layer's (transformed) box fires [onTap] — the hit area is the layer box, and because the
 * [pointerInput] sits after the [graphicsLayer] it tracks the layer wherever its transform/reaction
 * moves it. A non-tappable layer adds no pointer handler, so taps fall through it to any interactive
 * layer behind.
 */
@Composable
private fun StageLayerBox(
    r: OGResolvedStageLayer,
    reaction: Reaction?,
    tappable: Boolean,
    onTap: () -> Unit,
    livePlay: Boolean,
) {
    // A scene's OWN live grade (its day->night) wins over the layer's static look. Read the look channel
    // DIRECTLY (motion.lookAt, falling back to the scene's base look) — never via sceneFrameAt(), which
    // would re-sanitize + re-expand every region of the scene each frame just to pull one grade.
    val effLook: OGLookSpec? = when (val c = r.content) {
        is OGStageContent.Scene -> c.scene.motion?.lookAt(r.localTimeMs / 1000f) ?: c.scene.look ?: r.look
        else -> r.look
    }

    // The transient tap reaction (a spring bounce/shake/spin), applied on top of the resolved transform.
    val rt = reaction?.let { reactionTransformAt(it.action, it.strength, it.durationMs, it.elapsedMs) }
        ?: OGReactionTransform.IDENTITY

    var m = Modifier
        .fillMaxSize()
        .graphicsLayer {
            translationX = (r.x + rt.txAdd) * size.width
            translationY = (r.y + rt.tyAdd) * size.height
            scaleX = r.scale * rt.scaleMul
            scaleY = r.scale * rt.scaleMul
            rotationZ = r.rotationDeg + rt.rotationAdd
            alpha = r.opacity
            transformOrigin = TransformOrigin.Center
        }
    if (tappable) {
        // pointerInput(Unit) is never restarted, so read the latest onTap rather than the first one.
        val currentOnTap by rememberUpdatedState(onTap)
        m = m.pointerInput(Unit) { detectTapGestures(onTap = { currentOnTap() }) }
    }
    if (effLook != null || r.blend != OGBlendMode.NORMAL) {
        m = m.ogLook(effLook ?: OGLookSpec.Identity, r.blend.toBlendMode())
    }

    Box(m) {
        when (val c = r.content) {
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
                SceneLayerCanvas(c.scene, r.localTimeMs, Modifier.fillMaxSize())

            is OGStageContent.Text ->
                TextLayerCanvas(c, r.localTimeMs, Modifier.fillMaxSize())

            is OGStageContent.Image ->
                ImageLayerBox(c, r.localTimeMs, Modifier.fillMaxSize())

            is OGStageContent.Cloth ->
                ClothLayerCanvas(c, r.localTimeMs, Modifier.fillMaxSize())

            is OGStageContent.Wave ->
                OGWaveView(c.wave, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Crack ->
                OGCrackView(c.crack, Modifier.fillMaxSize(), originX = c.originX, originY = c.originY, progress = c.progress.valueAt(r.localTimeMs))

            is OGStageContent.Shockwave ->
                OGShockwaveView(c.shockwave, Modifier.fillMaxSize(), cx = c.originX, cy = c.originY, progress = c.progress.valueAt(r.localTimeMs))

            is OGStageContent.Aurora ->
                OGAuroraView(c.aurora, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Ripple ->
                OGRippleView(c.ripple, Modifier.fillMaxSize(), playing = livePlay)

            is OGStageContent.Firefly ->
                OGFireflyView(c.firefly, Modifier.fillMaxSize(), playing = livePlay)
        }
    }
}

/** A wind-blown cloth/hair strip at its layer-local time — drawn through the SAME deterministic
 *  [drawOGStageClothFrame] the export uses, so preview and exported frames match exactly. */
@Composable
private fun ClothLayerCanvas(c: OGStageContent.Cloth, timeMs: Long, modifier: Modifier) {
    Canvas(modifier) {
        drawOGStageClothFrame(c, timeMs / 1000f)
    }
}

/**
 * Draw a **raster-cutout** layer: every [frames][OGStageContent.Image.frames] resource is loaded once
 * (the shared loader caches by name, so a blink re-shows frames with no re-decode or flicker), and the
 * frame for the layer-local [timeMs] is picked and drawn — centred and fit within the content's
 * `widthFrac × heightFrac` of the box. The layer's transform / grade / blend / opacity are applied by
 * the caller ([StageLayerBox]), so this draws the pixels straight (the same split as the other kinds).
 * Transparent until the first decode arrives (no placeholder box), so a cutout composites cleanly.
 */
@Composable
private fun ImageLayerBox(c: OGStageContent.Image, timeMs: Long, modifier: Modifier) {
    val loaded = remember(c.frames) { mutableStateMapOf<String, Painter>() }
    for (f in c.frames) {
        loadImageFromResource(f.resource) { p -> loaded[f.resource] = p }
    }
    val current = c.frames.getOrNull(c.frameIndexAt(timeMs))?.resource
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
 * Draw a styled-text layer centred in the box at its layer-local [timeMs]. The glyph vectorization +
 * style compile are cached ([OGStageTextResources]); only the cheap per-frame styling + fill runs each
 * frame, so a `boil` / `wave` style stays alive at 60fps. The layer's grade / blend / opacity are
 * applied by the caller ([StageLayerBox]'s `graphicsLayer` + `ogLook`), so this draws with identity —
 * the same split as [SceneLayerCanvas] (and matched by the exporter's shared draw path).
 */
@Composable
private fun TextLayerCanvas(c: OGStageContent.Text, timeMs: Long, modifier: Modifier) {
    val res = remember(c) { OGStageTextResources.of(c) }
    Canvas(modifier) {
        drawOGStageTextFrame(res, c.size, size.width, size.height, timeMs)
    }
}

/**
 * Draw a vector [scene] at its layer-local [timeMs]. The scene is sanitized + expanded ONCE (scatter
 * stamped into regions), and on each frame only the regions that actually move are re-evaluated with
 * [animatedAt] — the parse-once / lerp-per-frame budget. Fills + gradients + opacity + motion are
 * rendered; the scene's whole-frame grade is applied by the caller via [ogLook].
 */
@Composable
private fun SceneLayerCanvas(scene: OGSceneSpec, timeMs: Long, modifier: Modifier) {
    val expanded = remember(scene) { scene.sanitized().expanded() }
    val live = remember(scene) { scene.isLive }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val tSec = timeMs / 1000f
        val sceneBg = scene.motion?.backgroundAt(tSec) ?: scene.background?.toSpecColor()
        if (sceneBg != null) drawRect(sceneBg)
        val shapes = if (live) expanded.shapes.map { it.animatedAt(tSec) } else expanded.shapes
        val path = Path()
        for (s in shapes) drawOGSceneRegion(path, s, w, h)
    }
}

/** Fill one region: build its polygon path in pixel space and paint it with its gradient or fill.
 *  Shared by the stage player and the poke-to-deform view ([OGSceneRigView]) so both paint identically. */
internal fun DrawScope.drawOGSceneRegion(path: Path, s: OGPlacedShapeSpec, w: Float, h: Float) {
    val pts = s.points
    if (pts.size < 3) return
    path.reset()
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for (i in pts.indices) {
        val px = pts[i].x * w
        val py = pts[i].y * h
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        if (px < minX) minX = px
        if (px > maxX) maxX = px
        if (py < minY) minY = py
        if (py > maxY) maxY = py
    }
    path.close()
    val alpha = (s.opacity ?: 1f).coerceIn(0f, 1f)
    // Additive glow halo sits BEHIND the fill.
    s.glow?.let { drawOGGlow(path, it) }
    val g = s.gradient?.sanitized()
    if (g != null && g.isRenderable) {
        val brush = g.toBrush(minX, minY, (maxX - minX).coerceAtLeast(1e-3f), (maxY - minY).coerceAtLeast(1e-3f))
        drawPath(path, brush, alpha = alpha)
    } else {
        val col = s.fill?.toSpecColor() ?: Color.Transparent
        if (col.alpha > 0f) drawPath(path, col, alpha = alpha)
    }
    // Procedural texture (fur / grass / grain) sits OVER the fill, clipped to the region.
    s.texture?.let { tex ->
        clipPath(path) {
            drawOGTexture(tex, minX, minY, (maxX - minX).coerceAtLeast(1e-3f), (maxY - minY).coerceAtLeast(1e-3f))
        }
    }
}
