package com.solidkey.painpoints.fx

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.solidkey.painpoints.ai.OGFillSpec
import com.solidkey.painpoints.ai.OGPlacedShapeSpec
import com.solidkey.painpoints.ai.OGPointSpec
import com.solidkey.painpoints.ai.OGSceneSpec
import com.solidkey.painpoints.ai.OGStopSpec
import com.solidkey.painpoints.compositor.OGEasing
import com.solidkey.painpoints.look.OGBlendMode
import com.solidkey.painpoints.motion.OGSpring
import com.solidkey.painpoints.motion.OGSpringSpec
import com.solidkey.painpoints.particle.OGParticleColumn
import com.solidkey.painpoints.particle.OGParticleSpec
import com.solidkey.painpoints.particle.OGParticleView
import com.solidkey.painpoints.particle.OGParticles
import com.solidkey.painpoints.stage.OGStage
import com.solidkey.painpoints.stage.OGStageCue
import com.solidkey.painpoints.stage.OGStageLayer
import com.solidkey.painpoints.stage.OGStages
import com.solidkey.painpoints.style.OGStyleOp
import com.solidkey.painpoints.style.OGStyleSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * **Cinematic Natural Disaster & Action Event Suite**
 *
 * Provides ready-to-run, anime-grade composable views and multi-layered [OGStage] movies for the
 * three quintessential dramatic natural events:
 * 1. **Thunder (落雷 / 雷雨)** — Screen flash strobe, forked fractal lightning bolt, airburst shockwave,
 *    ground sparks, driving rain, and camera jolt.
 * 2. **Earthquake (地震 / 地割れ)** — Dual-phase seismic tremor (P-wave rumble + S-wave surface jolt),
 *    propagating tectonic ground chasm, 2:1 ground-roll shockwave, and rising rock dust motes.
 * 3. **Flood (激流 / 氾濫)** — Surging multi-tiered Gerstner waves with rising inundation waterline,
 *    wind-whipped foam spray droplets, and surface impact ripples.
 */
object OGEvents {

    /**
     * Map a grid tile coordinate ([col], [row] in a grid of [gridCols] x [gridRows]) to normalized
     * target center ([targetX], [targetY]) for effortless drop-in use in [Thunder], [Earthquake], and [Flood].
     *
     * Example:
     * ```kotlin
     * val (tx, ty) = OGEvents.gridTarget(col = 2, row = 3, gridCols = 5, gridRows = 5)
     * OGEvents.Thunder(targetX = tx, targetY = ty, tileWidth = 0.16f, tileHeight = 0.16f)
     * ```
     */
    fun gridTarget(
        col: Int,
        row: Int,
        gridCols: Int,
        gridRows: Int,
        paddingFraction: Float = 0.05f,
    ): Pair<Float, Float> {
        val usableW = (1f - 2f * paddingFraction).coerceAtLeast(0.1f)
        val usableH = (1f - 2f * paddingFraction).coerceAtLeast(0.1f)
        val cx = paddingFraction + (col + 0.5f) * (usableW / gridCols.coerceAtLeast(1))
        val cy = paddingFraction + (row + 0.5f) * (usableH / gridRows.coerceAtLeast(1))
        return cx to cy
    }

    /**
     * Build an anime-grade **Thunder & Lightning Storm** movie stage.
     */
    fun thunderStage(
        width: Int = 1600,
        height: Int = 900,
        durationMs: Long = 5000L,
        fps: Int = 30,
    ): OGStage {
        val layers = ArrayList<OGStageLayer>(8)

        // Seismic camera trauma track on strike (650ms)
        val thunderShakeX = OGStages.track(
            0L to 0f, 600L to 0f,
            650L to 0.016f, 700L to -0.014f, 750L to 0.011f,
            810L to -0.008f, 880L to 0.005f, 960L to -0.003f, 1050L to 0f,
        )
        val thunderShakeY = OGStages.track(
            0L to 0f, 600L to 0f,
            650L to -0.020f, 710L to 0.016f, 760L to -0.012f,
            820L to 0.007f, 890L to -0.004f, 980L to 0f,
        )

        // 1. Storm sky backdrop
        val skyScene = OGSceneSpec(
            shapes = listOf(
                OGPlacedShapeSpec(
                    points = listOf(OGPointSpec(0f, 0f), OGPointSpec(1f, 0f), OGPointSpec(1f, 1f), OGPointSpec(0f, 1f)),
                    label = "tempest_sky",
                    gradient = OGFillSpec(
                        type = "linear",
                        from = OGPointSpec(0.5f, 0f),
                        to = OGPointSpec(0.5f, 1f),
                        stops = listOf(OGStopSpec(0f, "#020409"), OGStopSpec(0.65f, "#081024"), OGStopSpec(1f, "#122040")),
                    ),
                ),
            ),
            background = "#020409",
            version = 4,
        )
        layers += OGStages.scene(
            id = "sky",
            scene = skyScene,
            x = thunderShakeX,
            y = thunderShakeY,
            scale = OGStages.eased(OGEasing.EASE_OUT, 0L to 1f, durationMs to 1.05f),
        )

        // 2. Ambient Sky Flash (Impact Frame) - strobes bright white-cyan on strike
        layers += OGStages.solid(
            id = "sky_flash",
            color = "#E1F5FE",
            opacity = OGStages.track(
                0L to 0f, 600L to 0f,
                650L to 0.95f, 720L to 0.20f,
                760L to 0.85f, 980L to 0f,
            ),
        )

        // 3. Main Forked Lightning Bolt (strikes at 650ms)
        layers += OGStages.lightning(
            id = "bolt",
            spec = OGLightningSpec(
                x1 = 0.62f, y1 = 0.02f, x2 = 0.50f, y2 = 0.68f,
                width = 0.015f, jaggedness = 0.18f, detail = 7, branches = 6, branchLength = 0.42f,
                color = "#90CAF9", coreColor = "#FFFFFF", glow = 1f,
                strikeMs = 120f, decayMs = 380f, gapMs = 2800f, loop = true, seed = 42,
            ),
            blend = OGBlendMode.PLUS,
        ).copy(
            startMs = 600L,
            x = thunderShakeX,
            y = thunderShakeY,
            opacity = OGStages.track(600L to 0f, 650L to 1f, 1200L to 1f, 1400L to 0f),
        )

        // 4. Ground Contact Sparks
        layers += OGStages.particles(
            id = "sparks",
            spec = OGParticles.SPARKS.copy(
                maxParticles = 120, burst = 80, emissionRate = 0f,
                x = 0.50f, y = 0.68f, speed = 0.65f, speedJitter = 0.6f,
                gravityY = 0.55f, lifetimeMs = 900f,
            ),
            startMs = 650L,
            blend = OGBlendMode.PLUS,
        ).copy(x = thunderShakeX, y = thunderShakeY)

        // 5. Airburst Ground Shockwave
        layers += OGStages.shockwave(
            id = "shockwave",
            spec = OGShockwave.AIRBURST.copy(maxRadius = 0.42f, ringWidth = 0.024f),
            originX = 0.50f, originY = 0.68f,
            progress = OGStages.eased(OGEasing.EASE_OUT, 650L to 0f, 1350L to 1f),
            startMs = 650L,
            x = thunderShakeX,
            y = thunderShakeY,
            opacity = OGStages.track(650L to 0.95f, 1350L to 0f),
        )

        // 6. Torrential Driving Rain
        layers += OGStages.particles(
            id = "rain",
            spec = OGParticles.RAIN.copy(
                maxParticles = 500, emissionRate = 320f, speed = 1.6f, gravityY = 1.1f,
                angleDeg = 105f, spreadDeg = 8f, startColor = "#B0BEC5", startAlpha = 0.8f,
            ),
            opacity = OGStages.eased(OGEasing.EASE_OUT, 0L to 0f, 400L to 0.85f),
        )

        // 7. Styled Title Card: THUNDER
        layers += OGStages.text(
            id = "title",
            text = "THUNDER",
            size = 0.22f,
            color = "#E3F2FD",
            bold = true,
            style = OGStyleSpec(
                ops = listOf(
                    OGStyleOp(op = "subdivide", detail = 4),
                    OGStyleOp(op = "boil", amplitude = 0.02f, boilFps = 10f),
                ),
            ),
            opacity = OGStages.track(
                0L to 0f, 700L to 0f, 850L to 1f,
                (durationMs - 600L) to 1f, durationMs to 0f,
            ),
            x = thunderShakeX,
            y = thunderShakeY,
            scale = OGStages.eased(OGEasing.EASE_OUT, 700L to 1.18f, 950L to 1f),
        )

        return OGStage.of(
            *layers.toTypedArray(),
            width = width,
            height = height,
            durationMs = durationMs,
            fps = fps,
            background = "#020409",
        ).copy(cues = listOf(OGStageCue(atMs = 620L, sound = "thunder", reverb = 0.35f, haptic = true)))
    }

    /**
     * Build an anime-grade **Earthquake Cataclysm** movie stage.
     */
    fun earthquakeStage(
        width: Int = 1600,
        height: Int = 900,
        durationMs: Long = 5000L,
        fps: Int = 30,
    ): OGStage {
        val layers = ArrayList<OGStageLayer>(12)

        // 1. Tectonic Canyon Backdrop
        val earthScene = OGSceneSpec(
            shapes = listOf(
                OGPlacedShapeSpec(
                    points = listOf(OGPointSpec(0f, 0f), OGPointSpec(1f, 0f), OGPointSpec(1f, 0.65f), OGPointSpec(0f, 0.65f)),
                    label = "sky",
                    gradient = OGFillSpec(
                        type = "linear",
                        from = OGPointSpec(0.5f, 0f),
                        to = OGPointSpec(0.5f, 0.65f),
                        stops = listOf(OGStopSpec(0f, "#120B08"), OGStopSpec(1f, "#3E2723")),
                    ),
                ),
                OGPlacedShapeSpec(
                    points = listOf(OGPointSpec(0f, 0.60f), OGPointSpec(0.35f, 0.52f), OGPointSpec(0.7f, 0.58f), OGPointSpec(1f, 0.50f), OGPointSpec(1f, 1f), OGPointSpec(0f, 1f)),
                    label = "far_ridge",
                    fill = "#2B1A14",
                    smoothing = 0.6f,
                ),
                OGPlacedShapeSpec(
                    points = listOf(OGPointSpec(0f, 0.72f), OGPointSpec(0.45f, 0.68f), OGPointSpec(0.8f, 0.74f), OGPointSpec(1f, 0.70f), OGPointSpec(1f, 1f), OGPointSpec(0f, 1f)),
                    label = "near_ground",
                    fill = "#1A0F0A",
                    smoothing = 0.5f,
                ),
            ),
            background = "#120B08",
            version = 4,
        )

        // Two-phase seismic shake: P-wave micro-jitter (100–400ms) then S-wave rupture (400–1800ms).
        // ALL layers use the same shake tracks so the entire frame moves together like a real camera.
        val shakeX = OGStages.track(
            0L to 0f,
            // P-wave: quick high-frequency tremor before the rupture
            100L to 0.004f, 140L to -0.004f, 180L to 0.005f, 220L to -0.004f,
            260L to 0.005f, 300L to -0.003f, 340L to 0.004f, 380L to -0.003f,
            // S-wave: violent low-frequency jolt
            400L to 0.012f, 480L to -0.015f, 560L to 0.018f,
            640L to -0.016f, 740L to 0.014f, 860L to -0.010f, 1050L to 0.007f,
            1350L to -0.004f, 1800L to 0f,
        )
        val shakeY = OGStages.track(
            0L to 0f,
            // P-wave
            110L to -0.003f, 150L to 0.003f, 190L to -0.004f, 230L to 0.003f,
            270L to -0.003f, 310L to 0.004f, 350L to -0.003f, 390L to 0.003f,
            // S-wave
            420L to -0.018f, 500L to 0.022f, 580L to -0.019f,
            660L to 0.015f, 760L to -0.012f, 880L to 0.008f, 1100L to -0.005f,
            1400L to 0f,
        )

        layers += OGStages.scene(
            id = "earth_backdrop",
            scene = earthScene,
            x = shakeX,
            y = shakeY,
            scale = OGStages.eased(OGEasing.EASE_OUT, 0L to 1f, durationMs to 1.06f),
        )

        // 2. Magma fissure thermal underglow — amber glow beneath the crack line
        layers += OGStages.solid(
            id = "magma_glow",
            color = "#BF360C",
            opacity = OGStages.track(0L to 0f, 400L to 0f, 700L to 0.18f, 2500L to 0.22f, durationMs to 0f),
        ).copy(blend = OGBlendMode.PLUS)

        // 3. Propagating Ground Fractures (crack arms grow 400ms→1400ms) — shakes with the camera
        layers += OGStages.crack(
            id = "cracks",
            spec = OGCrack.GROUND,
            originX = 0.50f, originY = 0.72f,
            progress = OGStages.eased(OGEasing.EASE_OUT, 400L to 0f, 1400L to 1f),
            startMs = 400L,
            x = shakeX,
            y = shakeY,
            opacity = OGStages.track(400L to 0f, 550L to 1f, 3500L to 1f, durationMs to 0f),
        )

        // 4. Ground-roll Shockwave Oval (expands 400ms→1200ms) — shakes with the camera
        layers += OGStages.shockwave(
            id = "ground_roll",
            spec = OGShockwave.GROUND,
            originX = 0.50f, originY = 0.72f,
            progress = OGStages.eased(OGEasing.EASE_OUT, 400L to 0f, 1200L to 1f),
            startMs = 400L,
            x = shakeX,
            y = shakeY,
            opacity = OGStages.track(400L to 0.9f, 1200L to 0f),
        )

        // 5. Heavy Stone Debris — large chunks falling down (gravityY positive = downward)
        val debrisSpec = OGParticleSpec(
            name = "stone_debris",
            shape = "square",
            maxParticles = 80,
            burst = 60, emissionRate = 20f,
            lifetimeMs = 1800f,
            x = 0.50f, y = 0.72f, spawnRadius = 0.30f,
            angleDeg = 280f, spreadDeg = 80f,
            speed = 0.55f, speedJitter = 0.7f,
            gravityY = 0.50f, drag = 0.10f,
            startSize = 0.022f, endSize = 0.010f, sizeJitter = 0.7f,
            startColor = "#6D4C41", endColor = "#1A0F0A",
            startAlpha = 0.95f, endAlpha = 0f, seed = 77,
        )
        layers += OGStages.particles(
            id = "debris",
            spec = debrisSpec,
            startMs = 400L,
            opacity = OGStages.track(400L to 0f, 500L to 1f, 2000L to 1f, durationMs to 0f),
        ).copy(x = shakeX, y = shakeY)

        // 6. Fine Rising Rock Dust — lighter motes float upward
        val dustSpec = OGParticleSpec(
            name = "earth_dust",
            shape = "circle",
            maxParticles = 180,
            emissionRate = 65f,
            lifetimeMs = 2800f,
            x = 0.50f, y = 0.82f, spawnRadius = 0.40f,
            angleDeg = 270f, spreadDeg = 75f,
            speed = 0.16f, speedJitter = 0.6f,
            gravityY = -0.035f, drag = 0.25f,
            startSize = 0.018f, endSize = 0.035f, sizeJitter = 0.6f,
            startColor = "#D7CCC8", endColor = "#5D4037",
            startAlpha = 0.75f, endAlpha = 0f, seed = 88,
        )
        layers += OGStages.particles(
            id = "dust",
            spec = dustSpec,
            startMs = 400L,
            opacity = OGStages.track(400L to 0f, 650L to 1f, 3200L to 1f, durationMs to 0f),
        ).copy(x = shakeX, y = shakeY)

        // 7. Styled Title Card: EARTHQUAKE — shakes with the camera
        layers += OGStages.text(
            id = "title",
            text = "EARTHQUAKE",
            size = 0.18f,
            color = "#FFE082",
            bold = true,
            style = OGStyleSpec(
                ops = listOf(
                    OGStyleOp(op = "roughen", amplitude = 0.03f, detail = 4),
                    OGStyleOp(op = "boil", amplitude = 0.02f, boilFps = 12f),
                ),
            ),
            opacity = OGStages.track(
                0L to 0f, 500L to 0f, 700L to 1f,
                (durationMs - 600L) to 1f, durationMs to 0f,
            ),
            x = shakeX,
            y = shakeY,
            scale = OGStages.eased(OGEasing.EASE_OUT, 500L to 1.22f, 850L to 1f),
        )

        return OGStage.of(
            *layers.toTypedArray(),
            width = width,
            height = height,
            durationMs = durationMs,
            fps = fps,
            background = "#120B08",
        ).copy(cues = listOf(OGStageCue(atMs = 100L, sound = "quake", reverb = 0.2f), OGStageCue(atMs = 400L, haptic = true)))
    }

    /**
     * Build an anime-grade **Flood Inundation & Surging Water** movie stage.
     */
    fun floodStage(
        width: Int = 1600,
        height: Int = 900,
        durationMs: Long = 5000L,
        fps: Int = 30,
    ): OGStage {
        val layers = ArrayList<OGStageLayer>(8)

        // Tidal perspective swell track (gentle vertical undulation of the waterline)
        val swellY = OGStages.track(
            0L to 0f, 1200L to 0.008f, 2500L to -0.006f, 3800L to 0.005f, durationMs to 0f,
        )

        // 1. Dark Gloomy Horizon Backdrop
        val floodSky = OGSceneSpec(
            shapes = listOf(
                OGPlacedShapeSpec(
                    points = listOf(OGPointSpec(0f, 0f), OGPointSpec(1f, 0f), OGPointSpec(1f, 0.65f), OGPointSpec(0f, 0.65f)),
                    label = "stormy_horizon",
                    gradient = OGFillSpec(
                        type = "linear",
                        from = OGPointSpec(0.5f, 0f),
                        to = OGPointSpec(0.5f, 0.65f),
                        stops = listOf(OGStopSpec(0f, "#06101E"), OGStopSpec(1f, "#102A45")),
                    ),
                ),
            ),
            background = "#06101E",
            version = 4,
        )
        layers += OGStages.scene(id = "horizon", scene = floodSky, y = swellY)

        // 2. Background deep wave — dark navy, slow, higher waterline. Enters from below, rises.
        // y animates from +0.35 (off-screen below) up to -0.15 (high water) over the stage duration.
        layers += OGStages.wave(
            id = "deep_wave",
            spec = OGWave.FLOOD.copy(
                surfaceY = 0.55f, amplitude = 0.07f, speed = 0.55f,
                deepColor = "#0D233A", shallowColor = "#1A4A72",
            ),
            startMs = 0L,
            y = OGStages.eased(OGEasing.EASE_IN_OUT, 0L to 0.35f, durationMs to -0.18f),
            opacity = OGStages.eased(OGEasing.EASE_OUT, 0L to 0f, 600L to 0.80f),
        )

        // 3. Foreground surge wave — brighter teal, faster, lower waterline. Also rises.
        layers += OGStages.wave(
            id = "surge",
            spec = OGWave.FLOOD.copy(surfaceY = 0.68f, amplitude = 0.11f, speed = 1.10f),
            startMs = 200L,
            y = OGStages.eased(OGEasing.EASE_IN_OUT, 200L to 0.20f, durationMs to -0.12f),
            opacity = OGStages.eased(OGEasing.EASE_OUT, 200L to 0f, 700L to 0.88f),
        )

        // 4. Submersion tint — deepens as the water rises (ocean-floor murk)
        layers += OGStages.solid(
            id = "submersion_tint",
            color = "#0D47A1",
            opacity = OGStages.eased(OGEasing.EASE_IN_OUT, 0L to 0f, durationMs to 0.28f),
        ).copy(blend = OGBlendMode.MULTIPLY)

        // 5. Whipped Foam Crest Spray Droplets
        layers += OGStages.particles(
            id = "spray",
            spec = OGParticles.DROPLETS.copy(
                maxParticles = 240, emissionRate = 95f,
                x = 0.45f, y = 0.62f, spawnRadius = 0.50f,
                angleDeg = 60f, spreadDeg = 45f,
                speed = 0.42f, speedJitter = 0.5f, gravityY = 0.40f,
                startColor = "#E1F5FE", endColor = "#81D4FA",
            ),
            opacity = OGStages.eased(OGEasing.EASE_OUT, 0L to 0f, 500L to 0.9f),
        )

        // 6. Driving Heavy Torrential Rain
        layers += OGStages.particles(
            id = "rain",
            spec = OGParticles.RAIN.copy(
                maxParticles = 400, emissionRate = 260f, speed = 1.4f, gravityY = 0.9f,
                angleDeg = 100f, spreadDeg = 10f, startAlpha = 0.75f,
            ),
        )

        // 7. Styled Title Card: FLOOD
        layers += OGStages.text(
            id = "title",
            text = "FLOOD",
            size = 0.22f,
            color = "#80D8FF",
            bold = true,
            style = OGStyleSpec(
                ops = listOf(
                    OGStyleOp(op = "wave", amplitude = 0.03f, waves = 4, speed = 1.8f),
                    OGStyleOp(op = "boil", amplitude = 0.015f, boilFps = 8f),
                ),
            ),
            opacity = OGStages.track(
                0L to 0f, 400L to 0f, 650L to 1f,
                (durationMs - 600L) to 1f, durationMs to 0f,
            ),
            scale = OGStages.eased(OGEasing.EASE_OUT, 400L to 1.15f, 750L to 1f),
        )

        return OGStage.of(
            *layers.toTypedArray(),
            width = width,
            height = height,
            durationMs = durationMs,
            fps = fps,
            background = "#06101E",
        ).copy(cues = listOf(OGStageCue(atMs = 350L, sound = "flood", reverb = 0.25f, haptic = true)))
    }

    // ── Drop-in Composable Event Views ────────────────────────────────────────────────────────────

    /**
     * Drop-in anime-grade **Thunderstorm Event** view.
     * Features ambient screen flash, forked lightning bolt, airburst shockwave, and rain.
     * When [targetX] and [targetY] are provided, the lightning bolt and anime slash ribbon
     * target that exact cell, exploding radial letters/sparks, scorching the tile, and lingering
     * with an afterimage ghost bolt.
     */
    @Composable
    fun Thunder(
        modifier: Modifier = Modifier,
        targetX: Float = 0.5f,
        targetY: Float = 0.5f,
        tileWidth: Float = 0.125f,
        tileHeight: Float = 0.125f,
        playing: Boolean = true,
        durationMs: Long = 3400L,
        seed: Int = 42,
        tileContent: (@Composable () -> Unit)? = null,
        onDone: (() -> Unit)? = null,
    ) {
        val progress = remember(seed) { Animatable(0f) }
        var striking by remember(seed) { mutableStateOf(true) }
        var burning by remember(seed) { mutableStateOf(false) }
        var afterBoltPlaying by remember(seed) { mutableStateOf(false) }

        val cx = targetX
        val cy = targetY

        val tImpact = (180f / durationMs).coerceIn(0.03f, 0.20f)
        val tBurn = (980f / durationMs).coerceIn(0.20f, 0.40f)

        // Randomized organic burn pattern on the struck tile
        val burnData = remember(seed, tileWidth, tileHeight) {
            val rng = Random(seed)
            val soX = (rng.nextFloat() - 0.5f) * (tileWidth * 0.18f)
            val soY = (rng.nextFloat() - 0.5f) * (tileHeight * 0.18f)
            val strikeOffset = Offset(soX, soY)

            val minDim = kotlin.math.min(tileWidth, tileHeight)

            // Inner jagged charred core (14 vertices)
            val numPts = 14
            val scorchPts = mutableListOf<Offset>()
            for (i in 0 until numPts) {
                val angle = i * (2f * PI.toFloat() / numPts) + (rng.nextFloat() - 0.5f) * 0.22f
                val r = (0.28f + rng.nextFloat() * 0.24f) * minDim
                scorchPts.add(Offset(soX + cos(angle) * r, soY + sin(angle) * r))
            }

            // Outer soft soot perimeter (12 vertices)
            val numSoot = 12
            val sootPts = mutableListOf<Offset>()
            for (i in 0 until numSoot) {
                val angle = i * (2f * PI.toFloat() / numSoot) + (rng.nextFloat() - 0.5f) * 0.25f
                val r = (0.42f + rng.nextFloat() * 0.26f) * minDim
                sootPts.add(Offset(soX + cos(angle) * r, soY + sin(angle) * r))
            }

            // Radiating glowing ember fracture veins
            val numCracks = 3 + (rng.nextInt(3))
            val cracks = mutableListOf<List<Offset>>()
            for (c in 0 until numCracks) {
                val baseAng = c * (2f * PI.toFloat() / numCracks) + (rng.nextFloat() - 0.5f) * 0.40f
                val crackPts = mutableListOf(strikeOffset)
                var cur = strikeOffset
                val segs = 3
                val segLen = minDim * (0.12f + rng.nextFloat() * 0.08f)
                var curAng = baseAng
                for (s in 1..segs) {
                    curAng += (rng.nextFloat() - 0.5f) * 0.55f
                    cur = Offset(cur.x + cos(curAng) * segLen, cur.y + sin(curAng) * segLen)
                    crackPts.add(cur)
                }
                cracks.add(crackPts)
            }

            // Scorch pit spots
            val numSpots = 4 + rng.nextInt(3)
            val spots = mutableListOf<Pair<Offset, Float>>()
            for (sp in 0 until numSpots) {
                val spAng = rng.nextFloat() * 2f * PI.toFloat()
                val spR = rng.nextFloat() * minDim * 0.30f
                val spPt = Offset(soX + cos(spAng) * spR, soY + sin(spAng) * spR)
                val spRadius = minDim * (0.032f + rng.nextFloat() * 0.040f)
                spots.add(spPt to spRadius)
            }

            ThunderBurnData(
                strikeOffset = strikeOffset,
                scorchPolygon = scorchPts,
                sootPolygon = sootPts,
                emberCracks = cracks,
                scorchSpots = spots,
            )
        }

        // IMPACT — main bolt: massive, blinding, branching down to the cell with needle-point taper and impact flash
        val mainBolt = remember(seed, cx, cy) {
            OGLightningSpec(
                x1 = cx + 0.015f, y1 = 0f, x2 = cx, y2 = cy,
                width = 0.032f, jaggedness = 0.22f, detail = 9, branches = 12, branchLength = 0.48f,
                color = "#81D4FA", coreColor = "#FFFFFF", glow = 3.5f, glowColor = "#00E5FF",
                strikeMs = 140f, decayMs = 560f, gapMs = 10_000f, loop = false, seed = seed,
                taper = true, flashRadius = 0.20f,
            )
        }

        // IMPACT — letters explode radially from the struck tile (on-brand for word game & action FX)
        val letterMeasurer = rememberTextMeasurer()
        val impactLetters = remember(seed) {
            val rng = Random(seed + 77)
            val pool = "AEIOURSTLNBCDFGM"
            List(12) { i ->
                val baseAngle = i * (360f / 12f)
                val angle = (baseAngle + rng.nextFloat() * 22f - 11f) * (PI.toFloat() / 180f)
                Triple(pool[rng.nextInt(pool.length)].toString(), angle, rng.nextFloat())
            }
        }
        val impactSparks = remember(seed, cx, cy) {
            OGParticles.SPARKS.copy(
                burst = 60, emissionRate = 0f, maxParticles = 60,
                x = cx, y = cy, spawnRadius = 0.012f,
                angleDeg = 270f, spreadDeg = 360f, speed = 1.05f, speedJitter = 0.78f,
                lifetimeMs = 780f, gravityY = 0.20f,
                startColor = "#FFF176", endColor = "#FF6F00", endAlpha = 0f, seed = seed,
            )
        }
        val impactSparkles = remember(seed, cx, cy) {
            OGParticles.SPARKLES.copy(
                burst = 22, emissionRate = 0f, maxParticles = 22,
                x = cx, y = cy, spawnRadius = 0.010f,
                speed = 0.38f, speedJitter = 0.72f,
                lifetimeMs = 520f, gravityY = 0.05f,
                startColor = "#FFFFFF", endColor = "#FFD600", endAlpha = 0f,
                spinDeg = 600f, spinJitter = 1f, seed = seed + 9,
            )
        }
        val preChargeSparks = remember(seed, cx) {
            OGParticles.EMBERS.copy(
                burst = 0, emissionRate = 22f, maxParticles = 30,
                x = cx, y = 0.88f, spawnRadius = 0.38f,
                angleDeg = 270f, spreadDeg = 55f,
                speed = 0.18f, speedJitter = 0.6f, gravityY = -0.08f,
                lifetimeMs = 900f, drag = 0.05f,
                startColor = "#FFD600", endColor = "#FFF9C4", endAlpha = 0f,
                startSize = 0.007f, endSize = 0.003f, sizeJitter = 0.5f, seed = seed + 41,
            )
        }
        val burnFlame = remember(seed) {
            val rng = Random(seed)
            val tongues = 6 + (seed % 3)
            val h = 0.80f + ((seed % 7) - 3) * 0.02f
            val sway = 0.06f + ((seed % 5) - 2) * 0.01f
            OGFlameSpec(
                name = "tile_fire",
                coreColor = "#FFF59D",
                tipColor = "#FF3D00",
                tongues = tongues,
                height = h,
                heightJitter = 0.35f,
                width = 0.36f,
                sway = sway,
                swaySpeed = 1.3f,
                flicker = 0.40f,
                flickerSpeed = 2.6f,
                octaves = 3,
                opacity = 0.96f,
                baseY = 0.88f,
                seed = seed + 13,
            )
        }
        val afterBolt = remember(seed, cx, cy) {
            OGLightningSpec(
                x1 = cx + 0.02f, y1 = 0f, x2 = cx, y2 = cy,
                width = 0.012f, jaggedness = 0.20f, detail = 8, branches = 5, branchLength = 0.35f,
                color = "#FFF9C4", coreColor = "#FFF9C4", glow = 1.2f, glowColor = "#FFFDE7",
                strikeMs = 10f, decayMs = 480f, gapMs = 10_000f, loop = false, seed = seed + 3,
            )
        }
        val rainParticles = remember {
            OGParticles.RAIN.copy(maxParticles = 250, emissionRate = 180f, speed = 1.4f)
        }
        val innerRing = remember { OGShockwaveSpec(color = "#FFF59D", maxRadius = 0.22f, ringWidth = 0.018f, alpha = 0.95f) }
        val outerRing = remember { OGShockwaveSpec(color = "#FFE082", maxRadius = 0.44f, ringWidth = 0.026f, alpha = 0.72f) }
        // Flips once: the only progress-derived value composition needs.
        val preCharging by remember(progress, tImpact) { derivedStateOf { progress.value < tImpact + 0.04f } }

        LaunchedEffect(seed, playing) {
            if (!playing) return@LaunchedEffect
            striking = true
            delay(980L)
            striking = false
            burning = true
            delay(200L)
            afterBoltPlaying = true
            delay((durationMs - 1180L).coerceAtLeast(0L))
            burning = false
            afterBoltPlaying = false
            onDone?.invoke()
        }
        LaunchedEffect(seed, playing) {
            if (!playing) return@LaunchedEffect
            progress.animateTo(1f, tween(durationMs.toInt(), easing = LinearEasing))
        }

        // Progress is read only in draw / layer lambdas below, so the event never recomposes per frame.
        Box(
            modifier.fillMaxSize().ogEventRoot(
                alpha = { 1f - nfSmooth(0.92f, 1f, progress.value) },
            ) {
                // Seismic camera trauma at strike impact (quadratic punch)
                val p = progress.value
                val impactP = nfSmooth(tImpact, tImpact + 0.16f, p)
                val impactShake = ((1f - impactP) * (if (p >= tImpact && p < tImpact + 0.20f) 1f else 0f)).coerceIn(0f, 1f)
                val shakeTrauma = impactShake * impactShake
                translate(sin(p * 320f) * 28f * shakeTrauma, cos(p * 260f) * 18f * shakeTrauma)
                rotate(degrees = sin(p * 190f) * 3.5f * shakeTrauma)
            },
        ) {
            // Torrential background rain
            OGParticleView(rainParticles, Modifier.fillMaxSize(), playing = playing)

            // Full-screen washes, one Canvas (same stacking as separate alpha layers):
            Canvas(Modifier.fillMaxSize()) {
                val p = progress.value
                // PRE-IMPACT: sky floods golden
                drawRect(
                    Color(0xFFFFD600),
                    alpha = nfSmooth(0f, tImpact * 0.55f, p) *
                        (1f - nfSmooth(tImpact - 0.008f, tImpact + 0.002f, p)) * 0.12f,
                )
                // IMPACT: ONE-FRAME pure-white freeze-frame flash
                drawRect(
                    Color(0xFFFFFFFF),
                    alpha = (nfSmooth(tImpact - 0.004f, tImpact + 0.002f, p) *
                        (1f - nfSmooth(tImpact + 0.008f, tImpact + 0.060f, p))).coerceIn(0f, 1f),
                )
                // BURN: faint warm orange wash as the tile blazes
                drawRect(Color(0xFFFF8C00), alpha = nfSmooth(tBurn, tBurn + 0.10f, p) * 0.06f)
            }

            // Upward static pre-charge sparks
            OGParticleView(preChargeSparks, Modifier.fillMaxSize(), playing = preCharging)

            // IMPACT: lightning bolt + sparks + sparkles (pure fractal bolt, no thick worm ribbon)
            OGLightningView(mainBolt, Modifier.fillMaxSize(), playing = striking)
            OGParticleView(impactSparks, Modifier.fillMaxSize(), playing = striking)
            OGParticleView(impactSparkles, Modifier.fillMaxSize(), playing = striking)

            // Overexposure flash bloom, then shockwave rings & radial letter bursts
            Canvas(Modifier.fillMaxSize()) {
                val p = progress.value
                drawRect(
                    Color.White,
                    alpha = (nfSmooth(tImpact, tImpact + 50f / durationMs, p) *
                        (1f - nfSmooth(tImpact + 50f / durationMs, tImpact + 150f / durationMs, p)))
                        .coerceIn(0f, 1f),
                )

                val ring1 = nfSmooth(tImpact, tImpact + 380f / durationMs, p)
                val ring2 = nfSmooth(tImpact, tImpact + 700f / durationMs, p)
                drawOGShockwaveFrame(innerRing, cx, cy, ring1)
                drawOGShockwaveFrame(outerRing, cx, cy, ring2)

                // ── Struck Tile Electrocution & Scorching ─────────────────────────
                val strikeOccurred = p >= tImpact
                if (strikeOccurred) {
                    val tW = tileWidth * size.width
                    val tH = tileHeight * size.height
                    val tLeft = (cx - tileWidth / 2f) * size.width
                    val tTop = (cy - tileHeight / 2f) * size.height

                    // 1. Dielectric Ground Streamers: hairline fractal discharge arcs (no worms)
                    val groundArcP = nfSmooth(tImpact, tImpact + 0.18f, p)
                    if (groundArcP in 0.01f..0.98f) {
                        val arcFade = (1f - groundArcP) * (1f - groundArcP)
                        val arcRng = Random(seed + (p * 80).toInt())
                        val groundArms = 12
                        for (a in 0 until groundArms) {
                            val baseAngle = a * (2f * PI.toFloat() / groundArms) + (arcRng.nextFloat() - 0.5f) * 0.35f
                            val arcLen = size.minDimension * (0.12f + arcRng.nextFloat() * 0.16f) * groundArcP
                            val arcPath = Path().apply {
                                moveTo(cx * size.width, cy * size.height)
                                var currX = cx * size.width
                                var currY = cy * size.height
                                val segs = 6
                                for (s in 1..segs) {
                                    val frac = s.toFloat() / segs
                                    val angDev = (arcRng.nextFloat() - 0.5f) * 0.9f
                                    val r = arcLen * frac
                                    currX = cx * size.width + cos(baseAngle + angDev) * r
                                    currY = cy * size.height + sin(baseAngle + angDev) * r
                                    lineTo(currX, currY)
                                }
                            }
                            // Cyan bloom halo + razor white-hot needle core
                            drawPath(
                                arcPath,
                                color = Color(0xFF00E5FF).copy(alpha = arcFade * 0.85f),
                                style = Stroke(width = 2.8f, cap = StrokeCap.Round),
                                blendMode = BlendMode.Plus,
                            )
                            drawPath(
                                arcPath,
                                color = Color.White.copy(alpha = arcFade * 0.98f),
                                style = Stroke(width = 1.0f, cap = StrokeCap.Round),
                                blendMode = BlendMode.Plus,
                            )
                        }
                    }

                    // 2. Tile Body: White-hot impact -> Charred charcoal body -> Scorched ember glow with organic scorch
                    val scorchAlpha = (1f - nfSmooth(0.85f, 1f, p)).coerceIn(0f, 1f)
                    val tileJitterX = if (p < tImpact + 0.12f) (Random(seed + (p * 200).toInt()).nextFloat() - 0.5f) * 8f else 0f
                    val tileJitterY = if (p < tImpact + 0.12f) (Random(seed + 1 + (p * 200).toInt()).nextFloat() - 0.5f) * 8f else 0f

                    withTransform({
                        translate(tileJitterX, tileJitterY)
                    }) {
                        // Cast shadow beneath charred tile
                        drawRoundRect(
                            color = Color(0x99000000),
                            topLeft = Offset(tLeft + 4f, tTop + 6f),
                            size = Size(tW, tH),
                            cornerRadius = CornerRadius(8f),
                        )
                        // Charred black tile body
                        drawRoundRect(
                            color = Color(0xFF141414).copy(alpha = scorchAlpha),
                            topLeft = Offset(tLeft, tTop),
                            size = Size(tW, tH),
                            cornerRadius = CornerRadius(8f),
                        )

                        // Organic randomized scorch pattern on the tile surface
                        val tileMidX = tLeft + tW * 0.5f
                        val tileMidY = tTop + tH * 0.5f
                        val sScaleX = size.width
                        val sScaleY = size.height

                        // 2a. Outer soft soot perimeter
                        if (burnData.sootPolygon.size >= 3) {
                            val sootPath = Path().apply {
                                val first = burnData.sootPolygon[0]
                                moveTo(tileMidX + first.x * sScaleX, tileMidY + first.y * sScaleY)
                                for (i in 1 until burnData.sootPolygon.size) {
                                    val pt = burnData.sootPolygon[i]
                                    lineTo(tileMidX + pt.x * sScaleX, tileMidY + pt.y * sScaleY)
                                }
                                close()
                            }
                            drawPath(sootPath, color = Color(0xFF26140B).copy(alpha = 0.70f * scorchAlpha))
                        }

                        // 2b. Charred black core
                        if (burnData.scorchPolygon.size >= 3) {
                            val charPath = Path().apply {
                                val first = burnData.scorchPolygon[0]
                                moveTo(tileMidX + first.x * sScaleX, tileMidY + first.y * sScaleY)
                                for (i in 1 until burnData.scorchPolygon.size) {
                                    val pt = burnData.scorchPolygon[i]
                                    lineTo(tileMidX + pt.x * sScaleX, tileMidY + pt.y * sScaleY)
                                }
                                close()
                            }
                            drawPath(charPath, color = Color(0xFF0C0907).copy(alpha = 0.92f * scorchAlpha))
                        }

                        // 2c. Dark blast pits with ember rims
                        for ((spotOffset, spotRadius) in burnData.scorchSpots) {
                            val spX = tileMidX + spotOffset.x * sScaleX
                            val spY = tileMidY + spotOffset.y * sScaleY
                            val spR = spotRadius * sScaleX
                            drawCircle(Color(0xFF0A0705).copy(alpha = 0.95f * scorchAlpha), radius = spR, center = Offset(spX, spY))
                            drawCircle(Color(0xFFFF9100).copy(alpha = 0.75f * scorchAlpha), radius = spR, center = Offset(spX, spY), style = Stroke(width = 1.2f))
                        }

                        // 2d. Glowing ember fracture veins
                        for (crack in burnData.emberCracks) {
                            if (crack.size >= 2) {
                                for (ci in 0 until crack.size - 1) {
                                    val cp1 = Offset(tileMidX + crack[ci].x * sScaleX, tileMidY + crack[ci].y * sScaleY)
                                    val cp2 = Offset(tileMidX + crack[ci + 1].x * sScaleX, tileMidY + crack[ci + 1].y * sScaleY)
                                    drawLine(Color(0xFFFF5722).copy(alpha = 0.85f * scorchAlpha), cp1, cp2, strokeWidth = 2.8f, cap = StrokeCap.Round)
                                    drawLine(Color(0xFFFFD54F).copy(alpha = 0.95f * scorchAlpha), cp1, cp2, strokeWidth = 1.0f, cap = StrokeCap.Round)
                                }
                            }
                        }

                        // Scorched ember underglow rim
                        drawRoundRect(
                            color = Color(0xFFFF6D00).copy(alpha = scorchAlpha * 0.75f),
                            topLeft = Offset(tLeft, tTop),
                            size = Size(tW, tH),
                            cornerRadius = CornerRadius(8f),
                            style = Stroke(width = 3.5f),
                        )

                        // Blinding white-hot flash over the tile immediately upon strike
                        val whiteFlashAlpha = (1f - nfSmooth(tImpact, tImpact + 0.08f, p)).coerceIn(0f, 1f)
                        if (whiteFlashAlpha > 0.01f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = whiteFlashAlpha),
                                topLeft = Offset(tLeft, tTop),
                                size = Size(tW, tH),
                                cornerRadius = CornerRadius(8f),
                            )
                            // Radial plasma flare star
                            val flareR = tW * 1.8f * whiteFlashAlpha
                            drawCircle(Color(0xFF00E5FF).copy(alpha = whiteFlashAlpha * 0.8f), radius = flareR * 1.4f, center = Offset(cx * size.width, cy * size.height), blendMode = BlendMode.Plus)
                            drawCircle(Color.White.copy(alpha = whiteFlashAlpha), radius = flareR * 0.6f, center = Offset(cx * size.width, cy * size.height), blendMode = BlendMode.Plus)
                            for (sp in 0..3) {
                                val ang = sp * (PI.toFloat() / 2f)
                                val sx = cos(ang) * flareR * 2.5f
                                val sy = sin(ang) * flareR * 2.5f
                                drawLine(Color.White.copy(alpha = whiteFlashAlpha), Offset(cx * size.width, cy * size.height), Offset(cx * size.width + sx, cy * size.height + sy), strokeWidth = 2f, blendMode = BlendMode.Plus)
                            }
                        }
                    }
                }

                val letterP = nfSmooth(tImpact, tImpact + 280f / durationMs, p)
                if (letterP > 0f) {
                    val letterAlpha = (1f - nfSmooth(tImpact + 70f / durationMs, tImpact + 280f / durationMs, p)).coerceIn(0f, 1f)
                    impactLetters.forEach { (letter, angle, jitter) ->
                        val dist = size.minDimension * (0.11f + jitter * 0.10f) * letterP
                        val lx = cx * size.width + cos(angle) * dist
                        val ly = cy * size.height + sin(angle) * dist
                        if (letterAlpha > 0.01f) {
                            val measured = letterMeasurer.measure(
                                text = letter,
                                style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color(0xFFFFF9C4)),
                            )
                            withTransform({
                                translate(lx, ly)
                                rotate(degrees = jitter * 220f * letterP, pivot = Offset.Zero)
                            }) {
                                drawText(
                                    textLayoutResult = measured,
                                    topLeft = Offset(-measured.size.width / 2f, -measured.size.height / 2f),
                                    alpha = letterAlpha,
                                )
                            }
                        }
                    }
                }
            }

            // BURN: afterimage ghost bolt
            OGLightningView(afterBolt, Modifier.fillMaxSize(), playing = afterBoltPlaying)

            // BURN: roaring campfire flame erupting from tile center — sized to the tile, organic base
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val tW = maxWidth * tileWidth
                val tH = maxHeight * tileHeight
                val flameW = tW * 1.45f  // nicely engulfs the single struck tile without flooding the board
                val flameH = tH * 2.8f
                Box(
                    Modifier
                        .offset(
                            x = maxWidth * cx - flameW / 2f,
                            y = maxHeight * cy + tH * 0.45f - flameH * 0.88f,
                        )
                        .width(flameW).height(flameH)
                        .graphicsLayer {
                            val p = progress.value
                            alpha = nfSmooth(tBurn, tBurn + 0.08f, p) * (1f - nfSmooth(0.82f, 0.96f, p))
                        },
                ) {
                    OGFlameView(burnFlame, Modifier.fillMaxSize(), playing = burning)
                }
            }
        }
    }

    /**
     * Drop-in anime-grade **Earthquake Event** view.
     * Features:
     * - Multi-fault brittle fractures scattering across random regions of the board.
     * - Primary tectonic rupture cutting into [targetX, targetY] and tearing open a tile-sized hole area.
     * - Brand new 3D perspective subterranean chasm: deep pitch-black void, vertical rock cliff face,
     *   illuminated granite bevel lips, and physical foreground rim occlusion.
     * - Physical swallow flow: tile shudders, tilts, plunges down with gravity acceleration, shrinks in perspective,
     *   darkens into pure black as subterranean shadow engulfs it, and slips behind the front rock lip into the dark abyss.
     * - Rising dust plumes, tumbling rock debris, and dual-phase seismic camera trauma.
     *
     * @param cameraShake jolt the whole view with the seismic tremor (a small shake that builds as the
     *   fault cracks and dies down after the rupture). Off by default so the board stays put; the shake is
     *   applied in the draw phase, so it costs no recomposition or layout pass.
     */
    @Composable
    fun Earthquake(
        modifier: Modifier = Modifier,
        targetX: Float = 0.5f,
        targetY: Float = 0.5f,
        tileWidth: Float = 0.125f,
        tileHeight: Float = 0.125f,
        playing: Boolean = true,
        durationMs: Long = 4800L,
        seed: Int = 100,
        cameraShake: Boolean = false,
        tileContent: (@Composable () -> Unit)? = null,
        onDone: (() -> Unit)? = null,
    ) {
        val progress = remember(seed) { Animatable(0f) }
        var rupturing by remember(seed) { mutableStateOf(false) }

        val cx = targetX
        val cy = targetY

        // 1. Fault line & crack geometry:
        // A single realistic seismic fault cuts across the board straight through (cx, cy).
        // Under the selected tile, it ENLARGES along the exact direction of the fault line.
        val faultGeometry = remember(seed, cx, cy, tileWidth) {
            val rng = Random(seed)

            // Fault angle across the board: diagonal orientation
            val baseAngle = if (rng.nextBoolean()) 36f else 144f
            val faultAngleDeg = baseAngle + (rng.nextFloat() - 0.5f) * 16f
            val faultRad = faultAngleDeg * (PI.toFloat() / 180f)
            val uDir = Offset(cos(faultRad), sin(faultRad))  // along crack
            val nDir = Offset(-sin(faultRad), cos(faultRad)) // perpendicular normal

            val numNodes = 28
            val faultNodes = mutableListOf<FaultNode>()
            val sSpan = 0.70f // normalized span across the board

            for (i in 0..numNodes) {
                val t = i.toFloat() / numNodes
                val s = -sSpan + t * (2f * sSpan)
                val distCenter = kotlin.math.abs(s)
                // Perpendicular jagged jitter, tapering smoothly near epicenter (cx, cy)
                val jitterAmp = (0.007f + 0.011f * (distCenter / sSpan)) * (if (i % 2 == 0) 1f else -1f)
                val jag = (rng.nextFloat() - 0.5f) * 0.006f
                val pt = Offset(cx + uDir.x * s + nDir.x * (jitterAmp + jag), cy + uDir.y * s + nDir.y * (jitterAmp + jag))
                faultNodes.add(FaultNode(s = s, basePt = pt))
            }

            // Hairline secondary stress micro-cracks branching off the primary fault line
            val branches = mutableListOf<List<Offset>>()
            val branchIndices = listOf(5, 8, 20, 23)
            for ((bIdx, nodeIdx) in branchIndices.withIndex()) {
                if (nodeIdx < faultNodes.size) {
                    val root = faultNodes[nodeIdx].basePt
                    val side = if (bIdx % 2 == 0) 1f else -1f
                    val bAngle = (faultAngleDeg + side * (38f + rng.nextFloat() * 12f)) * (PI.toFloat() / 180f)
                    val bDir = Offset(cos(bAngle), sin(bAngle))
                    val bNormal = Offset(-sin(bAngle), cos(bAngle))
                    val bPts = mutableListOf(root)
                    var cur = root
                    val segs = 3 + (bIdx % 2)
                    val bSegLen = 0.024f
                    for (s in 1..segs) {
                        val sDev = (rng.nextFloat() - 0.5f) * 0.005f
                        cur = Offset(cur.x + bDir.x * bSegLen + bNormal.x * sDev, cur.y + bDir.y * bSegLen + bNormal.y * sDev)
                        bPts.add(cur)
                    }
                    branches.add(bPts)
                }
            }

            // 3 to 4 auxiliary smaller cracks scattered across different parts of the board
            val minorCracks = mutableListOf<MinorCrack>()
            val candidateOrigins = listOf(
                Offset(0.18f, 0.20f),
                Offset(0.82f, 0.22f),
                Offset(0.16f, 0.80f),
                Offset(0.84f, 0.78f),
                Offset(0.50f, 0.14f),
                Offset(0.50f, 0.86f),
            )

            candidateOrigins.forEachIndexed { idx, origin ->
                val dx = origin.x - cx
                val dy = origin.y - cy
                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                if (dist >= 0.22f && minorCracks.size < 4) {
                    val jx = (rng.nextFloat() - 0.5f) * 0.08f
                    val jy = (rng.nextFloat() - 0.5f) * 0.08f
                    val sx = (origin.x + jx).coerceIn(0.08f, 0.92f)
                    val sy = (origin.y + jy).coerceIn(0.08f, 0.92f)

                    var curAngle = (faultAngleDeg + (if (idx % 2 == 0) 32f else -32f) + (rng.nextFloat() - 0.5f) * 20f) * (PI.toFloat() / 180f)
                    val segCount = 4 + (idx % 3)
                    val segLen = 0.022f + rng.nextFloat() * 0.010f
                    val pts = mutableListOf(Offset(sx, sy))
                    var cur = Offset(sx, sy)
                    val mBranches = mutableListOf<List<Offset>>()

                    for (s in 1..segCount) {
                        val dev = (rng.nextFloat() - 0.5f) * 0.50f
                        curAngle += dev
                        val nxt = Offset(
                            (cur.x + cos(curAngle) * segLen).coerceIn(0.04f, 0.96f),
                            (cur.y + sin(curAngle) * segLen).coerceIn(0.04f, 0.96f),
                        )
                        pts.add(nxt)

                        if (s == 2 && rng.nextFloat() < 0.75f) {
                            val bSide = if (rng.nextBoolean()) 40f else -40f
                            val bRad = curAngle + bSide * (PI.toFloat() / 180f)
                            val bPts = mutableListOf(nxt)
                            var bCur = nxt
                            val bSegs = 2
                            for (bs in 1..bSegs) {
                                val bNxt = Offset(
                                    (bCur.x + cos(bRad) * 0.018f).coerceIn(0.04f, 0.96f),
                                    (bCur.y + sin(bRad) * 0.018f).coerceIn(0.04f, 0.96f),
                                )
                                bPts.add(bNxt)
                                bCur = bNxt
                            }
                            mBranches.add(bPts)
                        }
                        cur = nxt
                    }
                    minorCracks.add(MinorCrack(pts, mBranches))
                }
            }

            // Rift reach: chasm widens along the crack for 1.35x tile width on either side of epicenter
            val riftReach = tileWidth * 1.35f
            val riftHalfMax = tileWidth * 0.68f

            QuakeFaultData(
                uDir = uDir,
                nDir = nDir,
                nodes = faultNodes,
                branches = branches,
                minorCracks = minorCracks,
                riftReach = riftReach,
                riftHalfMax = riftHalfMax,
                riftNodes = faultNodes.filter { kotlin.math.abs(it.s) <= riftReach },
            )
        }

        // Rock dust motes erupting as the chasm splits
        val stoneDust = remember(seed, cx, cy) {
            OGParticles.EMBERS.copy(
                burst = 25, emissionRate = 0f, maxParticles = 35,
                x = cx, y = cy, spawnRadius = 0.05f,
                angleDeg = 270f, spreadDeg = 90f, speed = 0.40f, speedJitter = 0.50f,
                lifetimeMs = 800f, gravityY = 0.18f,
                startColor = "#D7CCC8", endColor = "#5D4037", endAlpha = 0f, seed = seed + 3,
            )
        }

        LaunchedEffect(seed, playing) {
            if (!playing) return@LaunchedEffect
            delay((durationMs * 0.32f).toLong())
            rupturing = true
            delay((durationMs * 0.30f).toLong())
            rupturing = false
        }
        LaunchedEffect(seed, playing) {
            if (!playing) return@LaunchedEffect
            progress.animateTo(1f, tween(durationMs.toInt(), easing = LinearEasing))
            rupturing = false
            onDone?.invoke()
        }

        // Progress is read only in draw / layer lambdas below, so the event never recomposes per frame.
        Box(
            modifier.fillMaxSize().ogDrawPhaseTransform {
                if (!cameraShake) return@ogDrawPhaseTransform
                // Camera tremor (only if requested)
                val p = progress.value
                val seismicTrauma = nfSmooth(0.08f, 0.28f, p) * (1f - nfSmooth(0.70f, 0.92f, p))
                if (seismicTrauma >= 0.01f) {
                    translate(
                        sin(p * 70f * PI.toFloat()) * 4.5f * seismicTrauma,
                        cos(p * 55f * PI.toFloat()) * 3.5f * seismicTrauma,
                    )
                }
            },
        ) {
            val originX = cx
            val originY = cy

            // ── LAYER 1: Subterranean Chasm Abyss (BEHIND the falling tile) ───────────────
            val chasmPath = remember { Path() }
            Canvas(Modifier.fillMaxSize()) {
                val p = progress.value
                val fadeAlpha = quakeFade(p)
                val riftOpen = quakeRiftOpen(p)

                if (riftOpen > 0.01f) {
                    if (faultGeometry.riftPathInto(chasmPath, riftOpen, size.width, size.height)) {
                        // Dark subterranean depth void interior
                        drawPath(chasmPath, color = Color.Black.copy(alpha = fadeAlpha))
                        // Subtle dark rock-earth edge depth
                        drawPath(
                            chasmPath,
                            color = Color(0xFF140A05).copy(alpha = riftOpen * 0.70f * fadeAlpha),
                            style = Stroke(width = 2.5f, cap = StrokeCap.Square),
                        )
                    }
                }

                // Ground-roll shockwave ring expanding from rupture
                val shockP = nfSmooth(0.32f, 0.60f, p)
                if (shockP in 0.01f..0.98f) {
                    drawOGShockwaveFrame(
                        OGShockwave.GROUND.copy(color = "#5D4037", maxRadius = 0.50f, squash = 0.55f, alpha = 0.55f * fadeAlpha),
                        originX, originY, shockP,
                    )
                }
            }

            // ── LAYER 2: The Falling Tile (Clipped to rift so it never spills out) ─────────
            val clipRiftPath = remember { Path() }
            val tileLayer = rememberGraphicsLayer()
            val tileVisible by remember(progress) { derivedStateOf { quakeTileAlpha(progress.value) > 0.005f } }
            val density = LocalDensity.current
            val tremorXPx = with(density) { 1.8.dp.toPx() }
            val tremorYPx = with(density) { 1.2.dp.toPx() }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val bW = maxWidth
                val bH = maxHeight
                val tW = bW * tileWidth
                val tH = bH * tileHeight

                if (tileVisible) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                val p = progress.value
                                val riftOpen = quakeRiftOpen(p)
                                if (p >= 0.38f && riftOpen > 0.01f &&
                                    faultGeometry.riftPathInto(clipRiftPath, riftOpen, size.width, size.height)
                                ) {
                                    clipPath(clipRiftPath) {
                                        this@drawWithContent.drawContent()
                                    }
                                } else {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    ) {
                        Box(
                            Modifier
                                .offset(
                                    x = bW * originX - tW / 2f,
                                    y = bH * originY - tH / 2f,
                                )
                                .width(tW)
                                .height(tH)
                                .ogDrawPhaseLayer(
                                    tileLayer,
                                    overlay = {
                                        // Shadow overlay: gradually envelops the tile in subterranean darkness as it sinks
                                        val p = progress.value
                                        val plungeP = ((p - 0.38f) / 0.44f).coerceIn(0f, 1f)
                                        val darkAlpha = if (p < 0.40f) 0f else (plungeP * 1.25f).coerceIn(0f, 0.95f)
                                        if (darkAlpha > 0.01f) {
                                            drawRoundRect(Color.Black.copy(alpha = darkAlpha), cornerRadius = CornerRadius(3.dp.toPx()))
                                        }
                                    },
                                ) {
                                    val p = progress.value
                                    // P-wave subtle tremor before plunge
                                    val tremorEnv = nfSmooth(0.12f, 0.28f, p) * (1f - nfSmooth(0.34f, 0.42f, p))
                                    val tileTremorX = sin(p * 280f) * tremorXPx * tremorEnv
                                    val tileTremorY = cos(p * 240f) * tremorYPx * tremorEnv

                                    // Plunge physics: starts as rift opens at p=0.38, tumbling & falling directly into screen depth
                                    val plungeP = ((p - 0.38f) / 0.44f).coerceIn(0f, 1f)
                                    val dropCurve = plungeP * plungeP * (1.10f - 0.10f * plungeP)

                                    // Anchored directly at epicenter without 3D translation drift outside hole
                                    translationX = tileTremorX * (1f - plungeP)
                                    translationY = tileTremorY * (1f - plungeP)

                                    // Shrinks directly into the screen (Z-depth perspective into the abyss)
                                    val scale = if (p < 0.38f) 1f else (1f - dropCurve * 0.94f).coerceAtLeast(0.06f)
                                    scaleX = scale
                                    scaleY = scale

                                    // Rolling directly into the screen with subtle physical wobble
                                    rotationX = if (p < 0.38f) 0f else sin(plungeP * 4f) * 6f * (1f - plungeP)
                                    rotationZ = if (p < 0.38f) 0f else (dropCurve * 85f)
                                    rotationY = if (p < 0.38f) 0f else cos(plungeP * 4f) * 6f * (1f - plungeP)

                                    // Visible tile alpha: remains visible throughout descent, fading at the deep bottom
                                    alpha = quakeTileAlpha(p)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (tileContent != null) {
                                tileContent()
                            } else {
                                DefaultQuakeTile()
                            }
                        }
                    }
                }
            }

            // ── LAYER 3: Realistic Board Cracks & Torn Fractured Lips ───────────────────
            Canvas(Modifier.fillMaxSize()) {
                val bW = size.width
                val bH = size.height
                val p = progress.value
                val fadeAlpha = quakeFade(p)
                val crackProp = nfSmooth(0.14f, 0.38f, p)
                val riftOpen = quakeRiftOpen(p)

                fun drawSharpCrackSegment(p1: Offset, p2: Offset, width: Float) {
                    val hlOffset = Offset(0.6f, -0.6f)
                    drawLine(
                        Color(0xFFFAF3EB).copy(alpha = 0.70f * fadeAlpha),
                        p1 + hlOffset, p2 + hlOffset,
                        strokeWidth = (width * 0.5f).coerceAtLeast(0.8f),
                        cap = StrokeCap.Square,
                    )
                    drawLine(
                        Color(0xFF1E130B).copy(alpha = fadeAlpha),
                        p1, p2,
                        strokeWidth = width,
                        cap = StrokeCap.Square,
                    )
                }

                val totalNodes = faultGeometry.nodes.size
                val nodesToDraw = (crackProp * totalNodes).toInt().coerceIn(0, totalNodes)

                // 1. Primary fault line (thin, sharp, realistic board crack)
                for (i in 0 until nodesToDraw - 1) {
                    val n1 = faultGeometry.nodes[i]
                    val n2 = faultGeometry.nodes[i + 1]

                    val absS1 = kotlin.math.abs(n1.s)
                    val absS2 = kotlin.math.abs(n2.s)
                    val inRift = absS1 < faultGeometry.riftReach || absS2 < faultGeometry.riftReach

                    if (inRift && riftOpen > 0.05f) {
                        val env1 = (1f - (absS1 / faultGeometry.riftReach).coerceIn(0f, 1f).let { it * it })
                        val env2 = (1f - (absS2 / faultGeometry.riftReach).coerceIn(0f, 1f).let { it * it })
                        val hg1 = faultGeometry.riftHalfMax * env1 * riftOpen
                        val hg2 = faultGeometry.riftHalfMax * env2 * riftOpen

                        val edgeA1 = Offset((n1.basePt.x - faultGeometry.nDir.x * hg1) * bW, (n1.basePt.y - faultGeometry.nDir.y * hg1) * bH)
                        val edgeA2 = Offset((n2.basePt.x - faultGeometry.nDir.x * hg2) * bW, (n2.basePt.y - faultGeometry.nDir.y * hg2) * bH)
                        val edgeB1 = Offset((n1.basePt.x + faultGeometry.nDir.x * hg1) * bW, (n1.basePt.y + faultGeometry.nDir.y * hg1) * bH)
                        val edgeB2 = Offset((n2.basePt.x + faultGeometry.nDir.x * hg2) * bW, (n2.basePt.y + faultGeometry.nDir.y * hg2) * bH)

                        drawSharpCrackSegment(edgeA1, edgeA2, width = 1.8f)
                        drawSharpCrackSegment(edgeB1, edgeB2, width = 1.8f)
                    } else {
                        val p1 = Offset(n1.basePt.x * bW, n1.basePt.y * bH)
                        val p2 = Offset(n2.basePt.x * bW, n2.basePt.y * bH)
                        drawSharpCrackSegment(p1, p2, width = 2.2f)
                    }
                }

                // Advancing fracture spark at leading tip
                if (crackProp in 0.05f..0.98f && nodesToDraw in 1 until totalNodes && fadeAlpha > 0.1f) {
                    val tip = faultGeometry.nodes[nodesToDraw].basePt
                    val tipPx = Offset(tip.x * bW, tip.y * bH)
                    drawCircle(Color(0xFFFFD54F).copy(alpha = 0.75f * fadeAlpha), radius = 3.5f, center = tipPx)
                    drawCircle(Color.White.copy(alpha = fadeAlpha), radius = 1.8f, center = tipPx)
                }

                // 2. Secondary hairline stress branches off primary fault
                for (branch in faultGeometry.branches) {
                    val branchP = nfSmooth(0.24f, 0.44f, p)
                    if (branchP > 0f && branch.size >= 2) {
                        val bTotal = branch.size - 1
                        val bDrawCount = (branchP * bTotal).toInt().coerceIn(0, bTotal)
                        for (bi in 0 until bDrawCount) {
                            val bp1 = Offset(branch[bi].x * bW, branch[bi].y * bH)
                            val bp2 = Offset(branch[bi + 1].x * bW, branch[bi + 1].y * bH)
                            drawSharpCrackSegment(bp1, bp2, width = 1.2f)
                        }
                    }
                }

                // 3. Auxiliary smaller cracks scattered across different parts of the board
                val minorProp = nfSmooth(0.18f, 0.42f, p)
                if (minorProp > 0f) {
                    for (mCrack in faultGeometry.minorCracks) {
                        val totalM = mCrack.points.size
                        val mDrawCount = (minorProp * totalM).toInt().coerceIn(0, totalM)
                        for (i in 0 until mDrawCount - 1) {
                            val p1 = Offset(mCrack.points[i].x * bW, mCrack.points[i].y * bH)
                            val p2 = Offset(mCrack.points[i + 1].x * bW, mCrack.points[i + 1].y * bH)
                            drawSharpCrackSegment(p1, p2, width = 1.6f)
                        }
                        val mBranchProp = nfSmooth(0.28f, 0.48f, p)
                        if (mBranchProp > 0f) {
                            for (mb in mCrack.branches) {
                                val bDraw = (mBranchProp * mb.size).toInt().coerceIn(0, mb.size)
                                for (bi in 0 until bDraw - 1) {
                                    val bp1 = Offset(mb[bi].x * bW, mb[bi].y * bH)
                                    val bp2 = Offset(mb[bi + 1].x * bW, mb[bi + 1].y * bH)
                                    drawSharpCrackSegment(bp1, bp2, width = 1.0f)
                                }
                            }
                        }
                    }
                }
            }

            OGParticleView(stoneDust, Modifier.fillMaxSize(), playing = rupturing)
        }
    }

    /**
     * Drop-in anime-grade **Flood Event** view.
     * Features:
     * - Sweeping flood torrent across the board with advancing inundation water sheet.
     * - Surging Gerstner wave crest with churning frothing breaker lip and spray motes.
     * - Realistic Floating Tile: When hit by the wave, water buoyancy lifts the tile off the board;
     *   it bobs on the rolling swells, rocks naturally (pitch and roll), carries along with the current,
     *   and washes away with foam and splash ripples.
     */
    @Composable
    fun Flood(
        modifier: Modifier = Modifier,
        targetX: Float = 0.5f,
        targetY: Float = 0.5f,
        tileWidth: Float = 0.125f,
        tileHeight: Float = 0.125f,
        playing: Boolean = true,
        durationMs: Long = 5200L,
        seed: Int = 42,
        tileContent: (@Composable () -> Unit)? = null,
        onDone: (() -> Unit)? = null,
    ) {
        val progress = remember(seed) { Animatable(0f) }
        var sprayPlaying by remember(seed) { mutableStateOf(false) }

        val cx = targetX
        val cy = targetY

        val waterMist = remember(seed) {
            OGFog.MIST.copy(
                color = "#29B6F6", density = 8, opacity = 0.07f, scale = 0.60f,
                driftX = 0.010f, driftY = 0.07f, turbulence = 0.10f, wanderSpeed = 0.25f, seed = seed,
            )
        }
        val rainParticles = remember {
            OGParticles.RAIN.copy(maxParticles = 250, emissionRate = 180f, speed = 1.3f)
        }
        val droplets = remember(seed) {
            OGParticles.DROPLETS.copy(
                burst = 30, emissionRate = 42f, maxParticles = 95,
                x = 0.5f, y = 0.0f, spawnRadius = 0.50f,
                angleDeg = 90f, spreadDeg = 140f, speed = 0.62f, speedJitter = 0.48f,
                lifetimeMs = 1200f, gravityY = 0.28f,
                startColor = "#4FC3F7", endColor = "#0277BD", endAlpha = 0f, seed = seed,
            )
        }
        val underwaterAurora = remember(seed) {
            OGAurora.DREAMY.copy(
                bottomColor = "#B3E5FC", midColor = "#4FC3F7", topColor = "#E1F5FE",
                opacity = 0.12f, speed = 0.85f, amplitude = 0.04f, curtainHeight = 1.0f,
                curtainY = 0.0f, columns = 11, seed = seed,
            )
        }
        // Rising water spray from below — surging upward from wave impact
        val floodSpray = remember(seed, cx) {
            OGParticles.DROPLETS.copy(
                burst = 0, emissionRate = 24f, maxParticles = 60,
                x = cx, y = 1.05f, spawnRadius = 0.48f,
                angleDeg = 270f, spreadDeg = 55f,
                speed = 0.22f, speedJitter = 0.70f, gravityY = -0.04f,
                lifetimeMs = 2200f, drag = 0.08f,
                startSize = 0.010f, endSize = 0.003f, sizeJitter = 0.6f,
                startColor = "#B3E5FC", endColor = "#4FC3F7", startAlpha = 0.65f, endAlpha = 0f,
                seed = seed + 31,
            )
        }

        // Ripples: capillary rings spawn as flood torrent sweeps through
        val rippleState = remember(seed) { OGRippleState() }
        val rippleSpec = remember(seed) {
            OGRipple.POND.copy(
                propagationSpeed = 0.28f, decayLambda = 2.2f, maxRadius = 0.58f,
                secondaryRings = 5, ringSpacing = 0.062f,
                color = "#81D4FA", crestColor = "#E1F5FE", lineWidth = 0.006f,
                squash = 0.68f, crownDroplets = false, seed = seed,
            )
        }

        // Wave arrival progress at the target tile
        val pHit = remember(cx) {
            0.08f + ((cx + 0.15f) / 1.50f).coerceIn(0f, 1f) * (0.80f - 0.08f)
        }

        // Flood sequence: spray begins, wave sweeps across
        LaunchedEffect(seed, playing) {
            if (!playing) return@LaunchedEffect
            sprayPlaying = true
        }
        LaunchedEffect(seed, playing) {
            if (!playing) return@LaunchedEffect
            val hitMs = (pHit * durationMs).toLong().coerceAtLeast(200L)
            delay(hitMs)
            var nowMs = 0L; withFrameMillis { nowMs = it }
            rippleState.spawn(cx, cy, nowMs)
            rippleState.spawn(cx - 0.10f, cy + 0.06f, nowMs)
            val rng = Random(seed + 99)
            repeat(6) {
                delay(320L); withFrameMillis { nowMs = it }
                rippleState.spawn(rng.nextFloat() * 0.7f + 0.15f, rng.nextFloat() * 0.7f + 0.15f, nowMs)
            }
        }
        LaunchedEffect(seed, playing) {
            if (!playing) return@LaunchedEffect
            progress.animateTo(1f, tween(durationMs.toInt(), easing = LinearEasing))
            onDone?.invoke()
        }

        // Progress is read only in draw / layer lambdas below, so the event never recomposes per frame.
        Box(
            modifier.fillMaxSize().ogEventRoot(
                alpha = { val p = progress.value; nfSmooth(0f, 0.05f, p) * (1f - nfSmooth(0.88f, 1f, p)) },
            ) {
                // Tidal surge heave (camera undulates gently with the rising flood mass)
                val p = progress.value
                translate(top = sin(p * 5f * PI.toFloat()) * 8f * nfSmooth(0.08f, 0.40f, p) * (1f - nfSmooth(0.82f, 1f, p)))
            },
        ) {
            // Underwater aurora shimmer
            OGAuroraView(
                underwaterAurora,
                Modifier.fillMaxSize().graphicsLayer {
                    val p = progress.value
                    alpha = nfSmooth(0.12f, 0.25f, p) * (1f - nfSmooth(0.72f, 0.88f, p))
                },
            )

            // Rising water spray from below
            OGParticleView(floodSpray, Modifier.fillMaxSize(), playing = sprayPlaying)

            // ── LAYER 1: Inundation Water Sheet (Submerged board behind wave) ─────────────
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val p = progress.value

                // Wave progress: sweeps across from left to right (from -0.15 to 1.35)
                val floodSweep = nfSmooth(0.06f, 0.82f, p)
                val frontX = (-0.15f + floodSweep * 1.50f) * w

                if (frontX > -50f && frontX < w + 200f) {
                    val segments = 32

                    // Profile of the surging wave crest across the screen height
                    fun waveProfile(y: Float): Float {
                        val normY = y / h
                        return frontX +
                            sin(normY * 4f * PI.toFloat() + p * 10f) * (w * 0.035f) +
                            cos(normY * 7f * PI.toFloat() - p * 7f) * (w * 0.020f)
                    }

                    // Submerged Inundation Water Sheet
                    val waterSheetPath = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(waveProfile(0f), 0f)
                        for (i in 1..segments) {
                            val y = (i.toFloat() / segments) * h
                            lineTo(waveProfile(y), y)
                        }
                        lineTo(0f, h)
                        close()
                    }
                    val waterDepthBrush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to Color(0xE60D233A),
                            0.65f to Color(0xCC01579B),
                            0.92f to Color(0xA600B0FF),
                            1f to Color(0x66E0F7FA),
                        ),
                        startX = 0f,
                        endX = frontX,
                    )
                    drawPath(waterSheetPath, brush = waterDepthBrush)

                    // Rising Cavitation Bubbles churning in the flooded volume
                    if (frontX > 10f) {
                        val bubbleRng = Random(seed + 19)
                        val bubbleCount = 18
                        for (b in 0 until bubbleCount) {
                            val bxFrac = bubbleRng.nextFloat()
                            val bx = bxFrac * frontX
                            val by = ((bubbleRng.nextFloat() + p * 0.55f + b * 0.11f) % 1f) * h
                            val br = 3.5f + bubbleRng.nextFloat() * 8.5f
                            val bAlpha = (nfSmooth(0.05f, 0.25f, bx / frontX) * (1f - nfSmooth(0.90f, 1f, bx / frontX))).coerceIn(0f, 1f)
                            if (bx > 5f && bAlpha > 0.05f) {
                                drawOGBubbleFrame(bx, by, br, tint = Color(0xFF81D4FA), alpha = bAlpha * 0.80f)
                            }
                        }
                    }
                }
            }

            // ── LAYER 2: The Floating Tile (Bobbing, Rocking & Washing with the Waves) ───
            val density = LocalDensity.current
            val tileLayer = rememberGraphicsLayer()
            // These flip once each: the only progress-derived values composition needs.
            val isFloating by remember(progress, pHit) { derivedStateOf { progress.value >= pHit } }
            val tileVisible by remember(progress, pHit) { derivedStateOf { floodWashFade(progress.value, pHit) > 0.005f } }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val bW = maxWidth
                val bH = maxHeight
                val tW = bW * tileWidth
                val tH = bH * tileHeight
                val lapPx = with(density) { 2.dp.toPx() }
                val liftPx = with(density) { 16.dp.toPx() }
                val bobPx = with(density) { 5.dp.toPx() }
                val driftPx = with(density) { (bW * 0.42f).toPx() }

                if (tileVisible) {
                    Box(
                        Modifier
                            .offset(
                                x = bW * cx - tW / 2f,
                                y = bH * cy - tH / 2f,
                            )
                            .width(tW)
                            .height(tH)
                            .ogDrawPhaseLayer(tileLayer) {
                                val p = progress.value
                                val floating = p >= pHit
                                val floatP = if (floating) ((p - pHit) / (0.92f - pHit)).coerceIn(0f, 1f) else 0f

                                // Pre-hit subtle water lap tremor as wave approaches
                                val preHitP = ((p - (pHit - 0.05f)) / 0.05f).coerceIn(0f, 1f)
                                val preTremorY = if (!floating && p >= pHit - 0.05f) -preHitP * lapPx else 0f

                                // 1. Buoyancy lift: tile pops up off the board as water rushes beneath
                                val liftProgress = (floatP / 0.12f).coerceIn(0f, 1f)
                                val liftY = sin(liftProgress * PI.toFloat() / 2f) * liftPx

                                // 2. Wave bobbing oscillation: rhythmic vertical bob in the churning water
                                val bobY = sin(floatP * 14f * PI.toFloat()) * bobPx

                                // 3. Current drift: rushes to the right with the wave
                                val driftCurve = floatP * floatP * (1.10f - 0.10f * floatP)
                                translationX = if (!floating) 0f else driftCurve * driftPx
                                translationY = if (!floating) preTremorY else (-liftY + bobY)

                                // 5. Scale down as it washes off the board
                                val scale = if (!floating) 1f else (1f - (floatP - 0.78f).coerceAtLeast(0f) * 0.25f)
                                scaleX = scale
                                scaleY = scale

                                // 4. Floating pitch & roll: rocks naturally like a wooden block on rolling swells
                                rotationZ = if (!floating) 0f else sin(floatP * 11f * PI.toFloat()) * 12f
                                rotationX = if (!floating) 0f else (12f + cos(floatP * 9f * PI.toFloat()) * 8f)
                                rotationY = if (!floating) 0f else sin(floatP * 7f * PI.toFloat()) * 8f

                                // 5. Fade out as it washes off the board
                                alpha = floodWashFade(p, pHit)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (tileContent != null) {
                            tileContent()
                        } else {
                            DefaultFloodTile()
                        }
                        // Wet water sheen overlay when afloat
                        if (isFloating) {
                            Box(
                                Modifier.fillMaxSize()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0x3080D8FF)),
                            )
                        }
                    }
                }
            }

            // ── LAYER 3: Frothing Wave Breaker, Spray, Caustics & Splashes ──────────────
            val splashRing = remember {
                OGShockwave.SPLASH.copy(color = "#4FC3F7", maxRadius = 0.65f, ringWidth = 0.024f, squash = 0.58f, alpha = 0.80f)
            }
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val p = progress.value

                val floodSweep = nfSmooth(0.06f, 0.82f, p)
                val frontX = (-0.15f + floodSweep * 1.50f) * w

                if (frontX > -50f && frontX < w + 200f) {
                    val segments = 32
                    fun waveProfile(y: Float): Float {
                        val normY = y / h
                        return frontX +
                            sin(normY * 4f * PI.toFloat() + p * 10f) * (w * 0.035f) +
                            cos(normY * 7f * PI.toFloat() - p * 7f) * (w * 0.020f)
                    }

                    // Shimmering Caustic Light Ribbons on the flooded surface
                    val causticsCount = 6
                    for (c in 0 until causticsCount) {
                        val caustY = (c.toFloat() / causticsCount) * h + sin(p * 7f + c) * 15f
                        val caustPath = Path()
                        val caustEnd = (waveProfile(caustY) - 20f).coerceAtLeast(0f)
                        if (caustEnd > 10f) {
                            caustPath.moveTo(0f, caustY)
                            val cSteps = 12
                            for (ci in 1..cSteps) {
                                val cxVal = (ci.toFloat() / cSteps) * caustEnd
                                val cyVal = caustY + sin(cxVal * 0.04f + p * 8f + c) * 8f
                                caustPath.lineTo(cxVal, cyVal)
                            }
                            drawPath(
                                caustPath,
                                color = Color(0x28B3E5FC),
                                style = Stroke(width = 4f, cap = StrokeCap.Round),
                            )
                        }
                    }

                    // Frothing Wave Breaker Lip (Smooth rolling ocean wave crest with aerated foam)
                    val lipPath = Path().apply {
                        moveTo(waveProfile(0f), 0f)
                        for (i in 1..segments) {
                            val y = (i.toFloat() / segments) * h
                            lineTo(waveProfile(y), y)
                        }
                    }
                    drawPath(lipPath, color = Color(0x9980D8FF), style = Stroke(width = 24f, cap = StrokeCap.Round))
                    drawPath(lipPath, color = Color.White.copy(alpha = 0.90f), style = Stroke(width = 8f, cap = StrokeCap.Round))

                    // Organic Whitewater Foam Discs along the advancing wave lip
                    val foamRng = Random(seed + 41)
                    val crestFoamCount = 22
                    for (f in 0 until crestFoamCount) {
                        val fy = (f.toFloat() / crestFoamCount) * h + (foamRng.nextFloat() - 0.5f) * 20f
                        val fx = waveProfile(fy) + (foamRng.nextFloat() - 0.5f) * 18f
                        val fr = 6f + foamRng.nextFloat() * 12f
                        drawCircle(Color.White.copy(alpha = 0.80f), radius = fr, center = Offset(fx, fy))
                    }

                    // Wind-Whipped Spray Motes flying off the wave lip
                    val rng = Random(seed + (p * 80).toInt())
                    for (k in 0 until 18) {
                        val py = rng.nextFloat() * h
                        val px = waveProfile(py) + rng.nextFloat() * 40f
                        drawCircle(
                            color = Color.White.copy(alpha = 0.80f),
                            radius = 2f + rng.nextFloat() * 2.5f,
                            center = Offset(px, py),
                        )
                    }
                }

                // Expanding water splash shockwave ring on surge impact
                val surgeP = nfSmooth(pHit, pHit + 0.28f, p)
                if (p >= pHit && surgeP < 0.98f) {
                    drawOGShockwaveFrame(splashRing, cx, cy, surgeP)
                }
            }

            // Ripple rings from impact and droplet splashes
            OGRippleView(rippleState, rippleSpec, Modifier.fillMaxSize(), playing = playing)

            // Mist and driving torrential rain
            OGFogView(waterMist, Modifier.fillMaxSize())
            OGParticleView(droplets, Modifier.fillMaxSize(), playing = playing)
            OGParticleView(rainParticles, Modifier.fillMaxSize(), playing = playing)
        }
    }

    /**
     * **Tornado (竜巻)** — a storm canopy darkens the top of the view, a funnel snakes down out of it and
     * touches down on the targeted tile, kicks up a ground dust ring, rips the tile off the board and
     * spins it up into the vortex while debris is sucked in and orbits the funnel (an [OGParticleColumn]),
     * then the funnel ropes back up into the cloud. Tile-anchored like [Thunder] / [Earthquake] /
     * [Flood]: pass the struck tile's normalized centre ([targetX], [targetY]) and size ([tileWidth],
     * [tileHeight]). [tileContent] is the tile face that gets sucked up (a default is drawn if null).
     * [onDone] fires once after [durationMs].
     */
    @Composable
    fun Tornado(
        modifier: Modifier = Modifier,
        targetX: Float = 0.5f,
        targetY: Float = 0.5f,
        tileWidth: Float = 0.125f,
        tileHeight: Float = 0.125f,
        playing: Boolean = true,
        durationMs: Long = 2600L,
        seed: Int = 42,
        tileContent: (@Composable () -> Unit)? = null,
        onDone: (() -> Unit)? = null,
    ) {
        val progress = remember(seed) { Animatable(0f) }
        val cx = targetX
        val cy = targetY

        LaunchedEffect(seed, playing) {
            if (!playing) return@LaunchedEffect
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMs.toInt(), easing = LinearEasing))
            onDone?.invoke()
        }

        BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
            // Funnel radii in normalized x units, so the particle column matches the drawn funnel on any
            // aspect ratio: the top flares to a fraction of the shorter side, the tip hugs the tile.
            val shortOverW = (maxHeight / maxWidth).coerceAtMost(1f)
            val topRx = TORNADO_TOP_R * shortOverW
            val tipRx = tileWidth * TORNADO_TIP_R

            // Debris (torn board fragments) spawns around the base, is sucked onto the funnel wall and
            // orbits it while the updraft (negative gravity) carries it up; far-side bits shrink and dim.
            val debris = remember(seed, cx, cy, topRx, tipRx) {
                OGParticles.LEAVES.copy(
                    name = "tornado_debris",
                    shape = "triangle",
                    burst = 0, emissionRate = 90f, maxParticles = 140,
                    x = cx, y = cy + tileHeight * 0.3f, spawnRadius = tileWidth * 1.2f,
                    angleDeg = 270f, spreadDeg = 60f,
                    speed = 0.45f, speedJitter = 0.6f, gravityY = -0.16f, drag = 0.05f,
                    turbulenceStrength = 0.3f,
                    lifetimeMs = 1800f, lifetimeJitter = 0.35f,
                    startSize = 0.018f, endSize = 0.007f, sizeJitter = 0.7f,
                    startColor = "#5D4037", endColor = "#546E7A", startAlpha = 0.95f, endAlpha = 0f,
                    spinDeg = 620f, spinJitter = 1f, seed = seed,
                    column = OGParticleColumn(
                        axisX = cx, topY = 0f, bottomY = cy, topRadius = topRx, bottomRadius = tipRx,
                        swirl = 1.1f, inflow = 2.5f, depth = 0.6f,
                    ),
                )
            }
            // Ground dust: soft puffs kicked outward along the ground at the touchdown point, slowed fast by drag.
            val dust = remember(seed, cx, cy) {
                OGParticleSpec(
                    name = "tornado_dust",
                    emissionRate = 45f, maxParticles = 60,
                    x = cx, y = cy + tileHeight * 0.45f, spawnRadius = tileWidth * 0.6f,
                    angleDeg = 270f, spreadDeg = 170f, speed = 0.24f, speedJitter = 0.5f,
                    gravityY = -0.03f, drag = 1.4f, turbulenceStrength = 0.4f,
                    lifetimeMs = 900f, lifetimeJitter = 0.3f,
                    startSize = 0.028f, endSize = 0.06f, sizeJitter = 0.4f,
                    startColor = "#BCAAA4", endColor = "#D7CCC8", startAlpha = 0.5f, endAlpha = 0f,
                    glow = 1f, seed = seed + 1,
                )
            }

            // Timeline: canopy gathers → funnel descends → touchdown (~0.26) → grab → lift → rope-out.
            // Progress is read only in draw / layer lambdas, so the event never recomposes per frame.
            Spacer(
                Modifier.fillMaxSize().drawWithCache {
                    val w = size.width
                    val h = size.height
                    val axisX = cx * w
                    val tipY = cy * h
                    val topR = topRx * w
                    val tipR = tipRx * w
                    val body = Path()
                    val strands = Array(TORNADO_STRANDS) { Path() }
                    val bodyBrush = Brush.verticalGradient(
                        0f to Color(0xCC37474F), 0.6f to Color(0x99546E7A), 1f to Color(0x668D6E63),
                        startY = 0f, endY = tipY,
                    )
                    onDrawBehind {
                        val q = progress.value
                        val pres = 1f - nfSmooth(0.9f, 1f, q)
                        val cloud = nfSmooth(0f, 0.14f, q) * pres
                        val tipU = nfSmooth(0.06f, 0.26f, q) * (1f - nfSmooth(0.84f, 0.98f, q))
                        val sway = topR * 0.22f
                        val swayPhase = q * 2f * PI.toFloat() * 1.6f
                        // Axis bends at the top and stays pinned at the tip (u = 1) so the debris column lines up.
                        fun axisAt(u: Float) = axisX + sway * (1f - u) * sin(swayPhase + u * 2.2f)
                        fun radiusAt(u: Float) = topR * (1f - u) + tipR * u

                        if (tipU > 0.01f) {
                            // Funnel body: a tapered, bending silhouette from the cloud base down to the tip. The
                            // whole cone shape is stretched to the current reach, so a descending funnel always
                            // ends in a narrow tip instead of a cut-off bucket. u = 0 cloud base … 1 tip.
                            val reachY = tipU * tipY
                            body.reset()
                            val steps = 40
                            for (k in 0..steps) {
                                val u = k / steps.toFloat()
                                val x = axisAt(u) - radiusAt(u)
                                if (k == 0) body.moveTo(x, u * reachY) else body.lineTo(x, u * reachY)
                            }
                            for (k in steps downTo 0) {
                                val u = k / steps.toFloat()
                                body.lineTo(axisAt(u) + radiusAt(u), u * reachY)
                            }
                            body.close()
                            drawPath(body, bodyBrush, alpha = pres)

                            // Spinning streaks: wrap the body at staggered phases with different pitches, so they
                            // cross irregularly (wind-torn streaks, not a coil spring); a slight perspective tilt
                            // makes them read as wrapping round a cone.
                            val phase = q * 9f * PI.toFloat()
                            val minSide = min(w, h)
                            for (s in 0 until TORNADO_STRANDS) {
                                val path = strands[s]
                                path.reset()
                                val sp = phase + s * (2f * PI.toFloat() / TORNADO_STRANDS)
                                val ssteps = 56
                                for (k in 0..ssteps) {
                                    val u = k / ssteps.toFloat()
                                    val r = radiusAt(u)
                                    val ang = u * (2.2f + 0.7f * (s % 3)) * 2f * PI.toFloat() + sp
                                    val x = axisAt(u) + cos(ang) * r
                                    val y = u * reachY + sin(ang) * r * 0.22f
                                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                val light = s % 2 == 0
                                drawPath(
                                    path,
                                    color = if (light) Color(0x55CFD8DC) else Color(0x66263238),
                                    alpha = pres,
                                    style = Stroke(width = minSide * (if (s % 3 == 0) 0.016f else 0.008f)),
                                )
                            }
                        }

                        // Ground dust ring: two flattened rings spreading from the touchdown point.
                        val gnd = tornadoGround(q)
                        if (gnd > 0.01f) {
                            for (ring in 0 until 2) {
                                val t = ((q - 0.24f) * 2.2f + ring * 0.5f) % 1f
                                if (t < 0f) continue
                                val rr = tipR * 1.5f + t * topR * 1.1f
                                drawOval(
                                    color = Color(0xFFA1887F),
                                    topLeft = Offset(axisX - rr, tipY + tipR * 0.6f - rr * 0.22f),
                                    size = Size(rr * 2f, rr * 0.44f),
                                    alpha = gnd * (1f - t) * 0.55f,
                                    style = Stroke(width = min(w, h) * 0.012f * (1f - t * 0.6f)),
                                )
                            }
                        }

                        // Storm canopy: overlapping dark puffs along the top edge; the funnel hangs from it.
                        if (cloud > 0.01f) {
                            for (k in 0 until TORNADO_PUFFS) {
                                val f = k / (TORNADO_PUFFS - 1f) - 0.5f
                                val drift = sin(q * 2f * PI.toFloat() * 0.5f + k * 1.7f) * topR * 0.12f
                                val pr = topR * (0.7f + 0.35f * ((k * 37) % 7) / 6f)
                                drawCircle(
                                    color = if (k % 2 == 0) Color(0xFF37474F) else Color(0xFF455A64),
                                    radius = pr,
                                    center = Offset(axisX + f * topR * 4.4f + drift, -pr * 0.35f + ((k * 13) % 5) * topR * 0.06f),
                                    alpha = cloud * 0.6f,
                                )
                            }
                        }
                    }
                },
            )

            // Funnel tip on the ground. Alpha is not a positional layer property, so a per-frame value here
            // causes no layout-change pass; two layers (not one shared) keep each view's own opacity.
            OGParticleView(debris, Modifier.fillMaxSize().graphicsLayer { alpha = tornadoGround(progress.value) }, playing = playing)
            OGParticleView(dust, Modifier.fillMaxSize().graphicsLayer { alpha = tornadoGround(progress.value) }, playing = playing)

            // ── The struck tile: a shudder as the funnel grabs it at touchdown, then it spirals up the
            //    funnel and shrinks away into the vortex. ──
            val tileLayer = rememberGraphicsLayer()
            val tileVisible by remember(progress) { derivedStateOf { tornadoTileFade(progress.value) > 0.004f } }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val tW = maxWidth * tileWidth
                val tH = maxHeight * tileHeight
                val shakePx = with(density) { 2.5.dp.toPx() }
                val risePx = with(density) { (maxHeight * 0.55f).toPx() }
                val swirlPx = with(density) { (maxWidth * 0.09f).toPx() }
                if (tileVisible) {
                    Box(
                        Modifier
                            .offset(x = maxWidth * cx - tW / 2f, y = maxHeight * cy - tH / 2f)
                            .width(tW).height(tH)
                            .ogDrawPhaseLayer(tileLayer) {
                                val p = progress.value
                                val grabP = nfSmooth(0.26f, 0.38f, p)
                                val liftP = nfSmooth(0.38f, 0.88f, p)
                                val shake = sin(p * 80f) * shakePx * grabP * (1f - liftP)
                                val swirlX = sin(liftP * 6f * PI.toFloat()) * swirlPx * liftP
                                translationX = shake + swirlX
                                translationY = -liftP * risePx
                                val sc = 1f - liftP * 0.72f
                                scaleX = sc; scaleY = sc
                                rotationZ = liftP * 760f + grabP * 20f
                                alpha = tornadoTileFade(p)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (tileContent != null) tileContent() else DefaultTornadoTile()
                    }
                }
            }
        }
    }
}

// ── Shared Animation Math Helpers ─────────────────────────────────────────────────────────────

private data class ThunderBurnData(
    val strikeOffset: Offset,
    val scorchPolygon: List<Offset>,
    val sootPolygon: List<Offset>,
    val emberCracks: List<List<Offset>>,
    val scorchSpots: List<Pair<Offset, Float>>,
)

private data class FaultNode(
    val s: Float,
    val basePt: Offset,
)

private data class MinorCrack(
    val points: List<Offset>,
    val branches: List<List<Offset>>,
)

private data class QuakeFaultData(
    val uDir: Offset,
    val nDir: Offset,
    val nodes: List<FaultNode>,
    val branches: List<List<Offset>>,
    val minorCracks: List<MinorCrack>,
    val riftReach: Float,
    val riftHalfMax: Float,
    /** The fault nodes inside the rift reach (filtered once, not per frame). */
    val riftNodes: List<FaultNode>,
) {
    /**
     * Reset [path] to the open chasm outline at [riftOpen] over a [w] x [h] area: the negative edge along
     * the normal, then the positive edge in reverse. Returns `false` (path untouched) when the rift has
     * fewer than two nodes.
     */
    fun riftPathInto(path: Path, riftOpen: Float, w: Float, h: Float): Boolean {
        if (riftNodes.size < 2) return false
        path.reset()
        riftNodes.forEachIndexed { i, node ->
            val currentHalf = riftHalfAt(node, riftOpen)
            val px = (node.basePt.x - nDir.x * currentHalf) * w
            val py = (node.basePt.y - nDir.y * currentHalf) * h
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        for (i in riftNodes.indices.reversed()) {
            val node = riftNodes[i]
            val currentHalf = riftHalfAt(node, riftOpen)
            path.lineTo((node.basePt.x + nDir.x * currentHalf) * w, (node.basePt.y + nDir.y * currentHalf) * h)
        }
        path.close()
        return true
    }

    private fun riftHalfAt(node: FaultNode, riftOpen: Float): Float {
        val normS = kotlin.math.abs(node.s) / riftReach
        val env = (1f - normS * normS)
        return riftHalfMax * env * riftOpen
    }
}

@Composable
private fun DefaultThunderTile() {
    Box(
        Modifier.fillMaxSize()
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFFFAF7F0))
            .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text("⚡", fontSize = 18.sp, color = Color(0xFFE65100))
    }
}

@Composable
private fun DefaultQuakeTile() {
    Box(
        Modifier.fillMaxSize()
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFFFAF7F0))
            .border(1.dp, Color(0xFF8D6E63), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text("⛰", fontSize = 18.sp, color = Color(0xFF3E2723))
    }
}

@Composable
private fun DefaultFloodTile() {
    Box(
        Modifier.fillMaxSize()
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFFFAF7F0))
            .border(1.dp, Color(0xFF0288D1), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text("🌊", fontSize = 18.sp, color = Color(0xFF01579B))
    }
}

@Composable
private fun DefaultTornadoTile() {
    Box(
        Modifier.fillMaxSize()
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFFFAF7F0))
            .border(1.dp, Color(0xFF607D8B), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text("🌪", fontSize = 18.sp, color = Color(0xFF37474F))
    }
}

// Tornado geometry: funnel top radius (fraction of the shorter side), tip radius (fraction of the tile
// width), strand count, canopy puff count.
private const val TORNADO_TOP_R = 0.19f
private const val TORNADO_TIP_R = 0.42f
private const val TORNADO_STRANDS = 6
private const val TORNADO_PUFFS = 9

/** Tornado envelope while the funnel tip is on the ground (touchdown → rope-out), from progress [p]. */
private fun tornadoGround(p: Float): Float = nfSmooth(0.22f, 0.30f, p) * (1f - nfSmooth(0.80f, 0.94f, p))

/** Tornado's struck-tile opacity at progress [p]: it fades as it vanishes into the vortex. */
private fun tornadoTileFade(p: Float): Float = 1f - nfSmooth(0.72f, 0.92f, p)

/** Earthquake's overall fade-out at progress [p]. */
private fun quakeFade(p: Float): Float = (1f - nfSmooth(0.90f, 0.99f, p)).coerceIn(0f, 1f)

/** How far Earthquake's chasm has opened at progress [p] `0..1`. */
private fun quakeRiftOpen(p: Float): Float = nfSmooth(0.26f, 0.46f, p)

/** Earthquake's swallowed-tile opacity at progress [p]: visible through the plunge, fading at the bottom. */
private fun quakeTileAlpha(p: Float): Float {
    val plungeP = ((p - 0.38f) / 0.44f).coerceIn(0f, 1f)
    return if (plungeP < 0.85f) 1f else (1f - ((plungeP - 0.85f) / 0.15f).coerceIn(0f, 1f))
}

/** Flood's floating-tile opacity at progress [p] (wave hits at [pHit]): it fades as it washes off the board. */
private fun floodWashFade(p: Float, pHit: Float): Float {
    val floatP = if (p >= pHit) ((p - pHit) / (0.92f - pHit)).coerceIn(0f, 1f) else 0f
    return if (floatP < 0.78f) 1f else (1f - ((floatP - 0.78f) / 0.22f)).coerceIn(0f, 1f)
}

/**
 * The root of a full-screen event: [transform] (camera shake / heave) applied in the draw phase, then a
 * group [alpha] layer, then the clip. The same pixels as one `graphicsLayer` carrying alpha + translation
 * + rotation, but per-frame values never change a layer's positional properties (those trigger a
 * layout-change pass, and with an accessibility service on, a semantics re-walk); alpha is not
 * positional. The outer static layer keeps this event's per-frame redraw from re-recording the host's layer.
 */
private fun Modifier.ogEventRoot(alpha: () -> Float, transform: DrawTransform.() -> Unit): Modifier = this
    .ogDrawPhaseTransform(transform)
    .graphicsLayer { this.alpha = alpha() }
    .clipToBounds()

/**
 * Apply [transform] (a camera shake, heave, jolt) to everything this node draws, in the draw phase:
 * per-frame values never touch a layer's positional properties, so they cause no recomposition or
 * layout-change pass. The outer static layer keeps the per-frame redraw from re-recording the host's layer.
 */
private fun Modifier.ogDrawPhaseTransform(transform: DrawTransform.() -> Unit): Modifier = this
    .graphicsLayer()
    .drawWithContent { withTransform(transform) { this@drawWithContent.drawContent() } }

/**
 * Draw this node's content through [layer], with its transform / alpha [props] set in the draw phase.
 * The same pixels as `graphicsLayer { props }` (on Android `Modifier.graphicsLayer` is backed by the same
 * `GraphicsLayer` class, same defaults), but per-frame values never touch a node layer's positional
 * properties, so they cause no layout-change pass. The content sits in a static inner layer, so
 * re-recording [layer] each frame only references it; [overlay] draws over the content inside [layer].
 * Note: unlike `graphicsLayer`, the transform does not move the pointer hit area.
 */
private fun Modifier.ogDrawPhaseLayer(
    layer: GraphicsLayer,
    overlay: DrawScope.() -> Unit = {},
    props: GraphicsLayer.() -> Unit,
): Modifier = this
    .drawWithContent {
        layer.record {
            this@drawWithContent.drawContent()
            overlay()
        }
        layer.props()
        drawLayer(layer)
    }
    .graphicsLayer()

private fun nfSmooth(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}
