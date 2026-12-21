package com.solidkey.painpoints.quality

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.solidkey.painpoints.fx.OGAurora
import com.solidkey.painpoints.fx.OGFlame
import com.solidkey.painpoints.fx.OGFog
import com.solidkey.painpoints.fx.OGLightnings
import com.solidkey.painpoints.fx.OGVortex
import com.solidkey.painpoints.fx.drawOGAuroraFrame
import com.solidkey.painpoints.fx.drawOGFlameFrame
import com.solidkey.painpoints.fx.drawOGFogFrame
import com.solidkey.painpoints.fx.drawOGLightningFrame
import com.solidkey.painpoints.fx.drawOGVortexFrame
import com.solidkey.painpoints.particle.OGParticleRenderer
import com.solidkey.painpoints.particle.OGParticleSpec
import com.solidkey.painpoints.particle.OGParticles
import com.solidkey.painpoints.particle.drawOGParticles

/** One frame of a preset: how to draw it at a time in seconds. */
typealias OGPresetFrame = (timeSec: Float) -> DrawScope.() -> Unit

/**
 * Every built-in preset of the continuous effects, keyed `"effect/preset"` — the shared subject of the
 * frame-cost and golden-signature gates. Colours are white: both gates measure what is drawn and where,
 * not the palette.
 */
val OG_PRESET_FRAMES: Map<String, OGPresetFrame> = buildMap {
    val c = Color.White
    OGFog.presets.forEach { (n, s) -> put("fog/$n") { t -> { drawOGFogFrame(s, t, c) } } }
    OGFlame.presets.forEach { (n, s) -> put("flame/$n") { t -> { drawOGFlameFrame(s, t, c, c) } } }
    OGAurora.presets.forEach { (n, s) -> put("aurora/$n") { t -> { drawOGAuroraFrame(s, t, c, c, c) } } }
    OGVortex.presets.forEach { (n, s) -> put("vortex/$n") { t -> { drawOGVortexFrame(s, t, c, c) } } }
    OGLightnings.presets.forEach { (n, s) -> put("lightning/$n") { t -> { drawOGLightningFrame(s, t * 1000f, c, c, c) } } }
    OGParticles.presets.forEach { (n, s) -> put("particles/$n") { t -> particlesAt(s, t) } }
}

/** A fresh particle system stepped at 60 fps up to [timeSec], ready to draw — as a game would see it. */
private fun particlesAt(spec: OGParticleSpec, timeSec: Float): DrawScope.() -> Unit {
    val system = spec.toSystem()
    repeat((timeSec * 60f).toInt()) { system.update(1000f / 60f) }
    val renderer = OGParticleRenderer(system)
    return { drawOGParticles(renderer, size.width, size.height) }
}
