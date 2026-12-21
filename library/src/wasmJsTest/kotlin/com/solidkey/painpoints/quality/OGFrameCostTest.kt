package com.solidkey.painpoints.quality

import androidx.compose.ui.graphics.Color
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
import com.solidkey.painpoints.particle.OGParticles
import com.solidkey.painpoints.particle.drawOGParticles
import kotlin.test.Test
import kotlin.test.fail

/**
 * The **frame-cost gate**: every built-in preset of the continuous effects is drawn into a counting
 * canvas at fixed times, and its worst frame must stay within the budget below. Counts are exact, so
 * this is stable on any CI runner, unlike wall-clock fps. Real-device fps is still checked by hand in
 * a game (UFO Dodge); this catches the regressions that would cost it.
 *
 * A budget change is a deliberate, reviewed edit here. When a preset is added or its cost changes,
 * the failure message prints the exact lines to paste.
 */
class OGFrameCostTest {

    /** Sample times (s) — start, early, settled and a long-run frame. */
    private val times = floatArrayOf(0f, 0.25f, 0.5f, 1f, 2f, 5f)

    private fun peak(frame: (Float) -> OGFrameCost) =
        times.fold(OGFrameCost()) { acc, t -> acc.max(frame(t)) }

    private val white = Color.White

    private fun measured(): Map<String, OGFrameCost> = buildMap {
        OGFog.presets.forEach { (n, s) -> put("fog/$n", peak { t -> measureFrame { drawOGFogFrame(s, t, white) } }) }
        OGFlame.presets.forEach { (n, s) ->
            put("flame/$n", peak { t -> measureFrame { drawOGFlameFrame(s, t, white, white) } })
        }
        OGAurora.presets.forEach { (n, s) ->
            put("aurora/$n", peak { t -> measureFrame { drawOGAuroraFrame(s, t, white, white, white) } })
        }
        OGVortex.presets.forEach { (n, s) ->
            put("vortex/$n", peak { t -> measureFrame { drawOGVortexFrame(s, t, white, white) } })
        }
        OGLightnings.presets.forEach { (n, s) ->
            put("lightning/$n", peak { t -> measureFrame { drawOGLightningFrame(s, t * 1000f, white, white, white) } })
        }
        OGParticles.presets.forEach { (n, s) -> put("particles/$n", particlePeak(s)) }
    }

    /** Run a particle preset for 5 s at 60 fps and report its busiest drawn frame. */
    private fun particlePeak(spec: com.solidkey.painpoints.particle.OGParticleSpec): OGFrameCost {
        val system = spec.toSystem()
        val renderer = OGParticleRenderer(system)
        var worst = OGFrameCost()
        repeat(300) { frame ->
            system.update(1000f / 60f)
            if (frame % 15 == 0) {
                worst = worst.max(measureFrame { drawOGParticles(renderer, size.width, size.height) })
            }
        }
        return worst
    }

    @Test
    fun everyPresetStaysWithinItsFrameBudget() {
        val actual = measured()
        val problems = actual.mapNotNull { (key, cost) ->
            val budget = BUDGETS[key]
            when {
                budget == null -> "$key: no budget"
                !cost.within(budget) -> "$key: $cost exceeds budget $budget"
                else -> null
            }
        } + (BUDGETS.keys - actual.keys).map { "$it: budget for a preset that no longer exists" }
        if (problems.isNotEmpty()) {
            val table = actual.entries.joinToString("\n") { (k, c) ->
                "        \"$k\" to OGFrameCost(draws = ${c.draws}, paths = ${c.paths}, layers = ${c.layers}, clips = ${c.clips}),"
            }
            fail(problems.joinToString("\n") + "\n\nMeasured (paste into BUDGETS if the change is intended):\n$table")
        }
    }

    private companion object {
        /** The worst-frame ceiling per preset at [OG_COST_SIZE]. Raise only with a reason in the PR. */
        val BUDGETS: Map<String, OGFrameCost> = mapOf(
        "fog/fog" to OGFrameCost(draws = 62, paths = 0, layers = 0, clips = 0),
        "fog/smoke" to OGFrameCost(draws = 46, paths = 0, layers = 0, clips = 0),
        "fog/mist" to OGFrameCost(draws = 100, paths = 0, layers = 0, clips = 0),
        "fog/steam" to OGFrameCost(draws = 42, paths = 0, layers = 0, clips = 0),
        "flame/candle" to OGFrameCost(draws = 2, paths = 2, layers = 0, clips = 0),
        "flame/campfire" to OGFrameCost(draws = 20, paths = 20, layers = 0, clips = 0),
        "flame/torch" to OGFrameCost(draws = 8, paths = 8, layers = 0, clips = 0),
        "flame/inferno" to OGFrameCost(draws = 40, paths = 40, layers = 0, clips = 0),
        "aurora/northern" to OGFrameCost(draws = 7, paths = 7, layers = 0, clips = 0),
        "aurora/polar" to OGFrameCost(draws = 5, paths = 5, layers = 0, clips = 0),
        "aurora/dreamy" to OGFrameCost(draws = 9, paths = 9, layers = 0, clips = 0),
        "vortex/tornado" to OGFrameCost(draws = 35, paths = 0, layers = 0, clips = 0),
        "vortex/cyclone" to OGFrameCost(draws = 44, paths = 0, layers = 0, clips = 0),
        "vortex/dust_devil" to OGFrameCost(draws = 21, paths = 0, layers = 0, clips = 0),
        "vortex/fire_vortex" to OGFrameCost(draws = 33, paths = 0, layers = 0, clips = 0),
        "vortex/whirlpool" to OGFrameCost(draws = 33, paths = 0, layers = 0, clips = 0),
        "vortex/portal" to OGFrameCost(draws = 36, paths = 0, layers = 0, clips = 0),
        "vortex/maelstrom" to OGFrameCost(draws = 48, paths = 0, layers = 0, clips = 0),
        "vortex/nebula" to OGFrameCost(draws = 48, paths = 0, layers = 0, clips = 0),
        "vortex/eye_of_storm" to OGFrameCost(draws = 232, paths = 0, layers = 0, clips = 0),
        "lightning/bolt" to OGFrameCost(draws = 578, paths = 0, layers = 0, clips = 0),
        "lightning/storm" to OGFrameCost(draws = 1666, paths = 0, layers = 0, clips = 0),
        "lightning/spark" to OGFrameCost(draws = 226, paths = 0, layers = 0, clips = 0),
        "lightning/thunder" to OGFrameCost(draws = 4098, paths = 0, layers = 0, clips = 0),
        "particles/confetti" to OGFrameCost(draws = 150, paths = 150, layers = 0, clips = 0),
        "particles/sparks" to OGFrameCost(draws = 60, paths = 0, layers = 0, clips = 0),
        "particles/snow" to OGFrameCost(draws = 300, paths = 0, layers = 0, clips = 0),
        "particles/blizzard" to OGFrameCost(draws = 320, paths = 0, layers = 0, clips = 0),
        "particles/bokeh" to OGFrameCost(draws = 50, paths = 0, layers = 0, clips = 0),
        "particles/rain" to OGFrameCost(draws = 183, paths = 183, layers = 0, clips = 0),
        "particles/fireworks" to OGFrameCost(draws = 140, paths = 140, layers = 0, clips = 0),
        "particles/petals" to OGFrameCost(draws = 113, paths = 113, layers = 0, clips = 0),
        "particles/embers" to OGFrameCost(draws = 95, paths = 0, layers = 0, clips = 0),
        "particles/droplets" to OGFrameCost(draws = 58, paths = 58, layers = 0, clips = 0),
        "particles/bubbles" to OGFrameCost(draws = 48, paths = 0, layers = 0, clips = 0),
        "particles/leaves" to OGFrameCost(draws = 76, paths = 76, layers = 0, clips = 0),
        "particles/sparkles" to OGFrameCost(draws = 12, paths = 12, layers = 0, clips = 0),
        "particles/fire" to OGFrameCost(draws = 95, paths = 0, layers = 0, clips = 0),
        "particles/spark_streaks" to OGFrameCost(draws = 70, paths = 0, layers = 0, clips = 0),
        "particles/magic_dust" to OGFrameCost(draws = 85, paths = 0, layers = 0, clips = 0),
        )
    }
}
