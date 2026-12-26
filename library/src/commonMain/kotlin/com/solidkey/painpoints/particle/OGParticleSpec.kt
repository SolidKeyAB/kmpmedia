package com.solidkey.painpoints.particle

import androidx.compose.ui.graphics.Color
import com.solidkey.painpoints.ai.toSpecColor
import com.solidkey.painpoints.fx.OGFxNoise
import com.solidkey.painpoints.look.OGBlendMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The **data-defined particle system**: an emitter described as plain, serializable data — rate,
 * lifetime, velocity cone, gravity, size/colour-over-life, shape — that the library compiles once
 * and simulates each frame. It is the generative-motion sibling of
 * [com.solidkey.painpoints.style.OGStyleSpec] (styles) and [com.solidkey.painpoints.shape.OGParametricSpec]
 * (shapes): a designer or a language model authors a `.particles` pack and the lib brings it to life,
 * no code and no rebuild. Decode/encode + ready-made presets live on
 * [com.solidkey.painpoints.particle.OGParticles]; drop it on screen with
 * [com.solidkey.painpoints.particle.OGParticleView].
 *
 * **Coordinates.** The emitter origin [x]/[y] and [spawnRadius] are normalized `0..1` over the view
 * box; sizes are a fraction of the box's shorter side; velocities are normalized units per second.
 * **Angles** are degrees measured clockwise from the +x axis in screen space (y points down), so
 * `0` = right, `90` = down, `270` (or `-90`) = up. [gravityY] `> 0` pulls particles down.
 *
 * **Perf.** The simulation is a fixed-capacity struct-of-arrays ([OGParticleSystem]) — no per-frame
 * allocation, no RNG object churn (a tiny deterministic xorshift), and a hard [maxParticles] cap —
 * so it holds 60fps and, from the same [seed], runs frame-identically on Android and iOS. This is
 * the real-app/60fps perf gate the rest of the library clears.
 */
@kotlinx.serialization.Serializable
data class OGParticleSpec(
    val name: String? = null,
    /** Hard cap on live particles (the perf ceiling). Clamped to `0..10000`. */
    val maxParticles: Int = 200,
    /** Steady emission in particles/second. `0` (with a [burst]) makes a one-shot. */
    val emissionRate: Float = 60f,
    /** Particles emitted in a single puff at the start (and on `reset()`). */
    val burst: Int = 0,
    /** Mean particle lifetime in ms. */
    val lifetimeMs: Float = 1500f,
    /** Lifetime spread as a fraction (`0..1`): `0.3` = ±30%. */
    val lifetimeJitter: Float = 0.3f,
    /** Emitter origin X, normalized `0..1`. */
    val x: Float = 0.5f,
    /** Emitter origin Y, normalized `0..1`. */
    val y: Float = 0.5f,
    /** Spawn within this normalized radius of the origin (`0` = a point emitter). */
    val spawnRadius: Float = 0f,
    /** Emission direction, degrees clockwise from +x (y down): `270` = up. */
    val angleDeg: Float = 270f,
    /** Full width of the emission cone in degrees (`360` = all directions). */
    val spreadDeg: Float = 360f,
    /** Launch speed in normalized units/second. */
    val speed: Float = 0.25f,
    /** Speed spread as a fraction (`0..1`). */
    val speedJitter: Float = 0.4f,
    /** Constant horizontal acceleration (normalized units/s²). */
    val gravityX: Float = 0f,
    /** Constant vertical acceleration; `> 0` pulls down. */
    val gravityY: Float = 0f,
    /** Velocity damping per second (`0` = none; ~`1` = strong air drag). */
    val drag: Float = 0f,
    /**
     * **Prevailing wind** — a steady horizontal acceleration (normalized units/s², `+` blows right)
     * that gusts ride on top of. Unlike [gravityX] (a dead-constant push), wind is the base of a living
     * breeze: pair it with [windAmplitude] for turbulent gusts. `0` = calm (default keeps old output).
     * Mirrors [com.solidkey.painpoints.motion.OGClothStrip]'s wind model so cloth and particles blow alike.
     */
    val wind: Float = 0f,
    /** Peak **turbulent gust** acceleration layered on top of [wind] (a fractal-noise field, so gusts
     *  swell and fade organically and no two particles lurch in lockstep). `0` = steady wind only. */
    val windAmplitude: Float = 0f,
    /** How fast the gusts wander — cycles/second-ish of the noise field. Higher = choppier, flicky gusts. */
    val windFrequency: Float = 0.7f,
    /** Seed for the gust pattern — change it for a different-but-repeatable breeze. */
    val windSeed: Int = 0,
    /**
     * **Curl-noise turbulence** (Bridson 2007) — advects every particle through a divergence-free
     * velocity field built as the curl of a fractal-noise potential (`v = (∂P/∂y, −∂P/∂x)`).
     * Divergence-free means the field has no sources or sinks, so particles swirl and eddy naturally
     * without ever bunching up or thinning out artificially — the real-smoke look. The displacement
     * scales with [speed] too, so faster effects churn harder. `0` (default) = off, byte-identical to
     * the old integrator. Try `0.2..0.5` for smoke/leaves/embers.
     */
    val turbulenceStrength: Float = 0f,
    /** Size at birth, as a fraction of the box's shorter side. */
    val startSize: Float = 0.04f,
    /** Size at death, as a fraction of the box's shorter side. */
    val endSize: Float = 0.04f,
    /** Size spread as a fraction (`0..1`). */
    val sizeJitter: Float = 0.3f,
    /** Colour at birth — any SVG colour string (`#RGB`/`#RRGGBB`/`#AARRGGBB`/`rgb()`/name). */
    val startColor: String = "#FFFFFF",
    /** Colour at death; `null` keeps [startColor]. */
    val endColor: String? = null,
    /** Opacity at birth, `0..1`. */
    val startAlpha: Float = 1f,
    /** Opacity at death, `0..1` (fade-out by default). */
    val endAlpha: Float = 0f,
    /** Rotation speed in degrees/second (for non-circle [shape]s). */
    val spinDeg: Float = 0f,
    /** Spin spread as a fraction (`0..1`). */
    val spinJitter: Float = 1f,
    /** Particle shape: `circle` · `square` · `triangle` · `star` · `petal` · `teardrop` · `sparkle`. */
    val shape: String = "circle",
    /** Seed for the deterministic jitter — change it for a different-but-repeatable burst. */
    val seed: Int = 0,
    /**
     * **Multi-stop colour over life** — e.g. fire `["#FFFFFF","#FFEB3B","#FF6D00","#5D4037"]`
     * (white-hot → yellow → orange → smoke). Stops are evenly spaced over the lifetime. When it has
     * at least 2 valid colours it replaces [startColor]/[endColor]; opacity still comes from
     * [startAlpha]/[endAlpha]. `null` (default) keeps the two-colour fade.
     */
    val colorRamp: List<String>? = null,
    /**
     * How each particle composites over what is already drawn. [OGBlendMode.PLUS] is **additive**:
     * overlapping particles add up toward white — the glowing look for sparks, embers, magic and
     * fire. [OGBlendMode.NORMAL] (default) is ordinary painting.
     */
    val blend: OGBlendMode = OGBlendMode.NORMAL,
    /**
     * **Soft glow sprite** (`0..1`, circles only): `0` (default) = a hard-edged disc; `1` = a fully
     * soft radial falloff from the centre to a transparent edge; in between keeps a solid core of
     * `1 − glow` of the radius. Pair with [blend] `PLUS` for light-emitting particles.
     */
    val glow: Float = 0f,
    /**
     * **Velocity streak** (seconds, circles only): when `> 0` each particle is drawn as a round-capped
     * streak from where it was [stretch] seconds ago (along its current velocity) to where it is, so
     * fast sparks read as motion-blurred lines instead of dots. `0` (default) = round dots. Try
     * `0.03..0.08`.
     */
    val stretch: Float = 0f,
    /**
     * **Vortex column**: particles are pulled onto a vertical funnel and orbit it, seen side-on, with
     * far-side particles shrunk and dimmed (see [OGParticleColumn]). The tornado / dust-devil look.
     * `null` (default) = off, byte-identical to the old integrator.
     */
    val column: OGParticleColumn? = null,
) {
    /** Build the live, reusable simulator for this spec. */
    fun toSystem(): OGParticleSystem = OGParticleSystem(this)
}

/** The particle silhouette, resolved once from [OGParticleSpec.shape]. */
enum class OGParticleShape { CIRCLE, SQUARE, TRIANGLE, STAR, PETAL, TEARDROP, SPARKLE }

/**
 * A live, compiled [OGParticleSpec] — a fixed-capacity particle simulation. Build via
 * [OGParticleSpec.toSystem]; call [update] once per frame with the elapsed milliseconds, then read
 * the public arrays `0 until `[count] to draw. Stateful and reusable; [reset] clears it back to the
 * spec's starting burst.
 *
 * Positions ([x]/[y]) are normalized `0..1`; [size] is a fraction of the box's shorter side; [argb]
 * is the straight packed ARGB colour (alpha already folded in); [rotationDeg] is the spin. All are
 * struct-of-arrays so a frame is a tight numeric loop with zero allocation.
 */
class OGParticleSystem(private val spec: OGParticleSpec) {

    private val cap: Int = spec.maxParticles.coerceIn(0, 10_000)

    // ── live state (struct-of-arrays, sized to the cap) ──────────────────────────────────────────
    val x = FloatArray(cap)
    val y = FloatArray(cap)
    /** Velocity in normalized units/second (read-only by convention; used for [OGParticleSpec.stretch]). */
    val vx = FloatArray(cap)
    val vy = FloatArray(cap)
    private val age = FloatArray(cap)
    private val life = FloatArray(cap)
    private val sizeMul = FloatArray(cap)
    private val spin = FloatArray(cap)
    val rotationDeg = FloatArray(cap)

    // ── per-frame render outputs (filled by update(); read 0 until count) ────────────────────────
    val size = FloatArray(cap)
    val argb = IntArray(cap)
    /** Life fraction `0..1` (birth → death) for each live particle. */
    val life01 = FloatArray(cap)

    /** The spec's render knobs, resolved for the renderer. */
    val blend: OGBlendMode = spec.blend
    val glow: Float = spec.glow.coerceIn(0f, 1f)
    val stretch: Float = spec.stretch.coerceAtLeast(0f)

    /** Number of currently live particles; the valid prefix of every public array. */
    var count = 0
        private set

    val shape: OGParticleShape = when (spec.shape.lowercase()) {
        "square", "rect" -> OGParticleShape.SQUARE
        "triangle", "tri" -> OGParticleShape.TRIANGLE
        "star" -> OGParticleShape.STAR
        "petal", "leaf" -> OGParticleShape.PETAL
        "teardrop", "drop", "droplet" -> OGParticleShape.TEARDROP
        "sparkle", "kira", "diamond" -> OGParticleShape.SPARKLE
        else -> OGParticleShape.CIRCLE
    }

    // Colour stops over life as interleaved r,g,b (0..1): the [OGParticleSpec.colorRamp] when it has
    // ≥2 valid colours, else start → end. Opacity is a separate start → end lerp.
    private val ramp: FloatArray
    private val stops: Int
    private val alphaStart = spec.startAlpha.coerceIn(0f, 1f)
    private val alphaEnd = spec.endAlpha.coerceIn(0f, 1f)

    init {
        val start = (spec.startColor.toSpecColor() ?: Color.White)
        val end = (spec.endColor?.toSpecColor() ?: start)
        val colors = spec.colorRamp?.mapNotNull { it.toSpecColor() }?.takeIf { it.size >= 2 } ?: listOf(start, end)
        stops = colors.size
        ramp = FloatArray(stops * 3)
        colors.forEachIndexed { k, c -> ramp[k * 3] = c.red; ramp[k * 3 + 1] = c.green; ramp[k * 3 + 2] = c.blue }
    }

    /** Opaque packed RGB (alpha = 255) of the colour at life fraction [f] `0..1`. Pure, allocation-free. */
    fun rgbAt(f: Float): Int {
        val pos = f.coerceIn(0f, 1f) * (stops - 1)
        val k = pos.toInt().coerceAtMost(stops - 2)
        val t = pos - k
        val a = k * 3
        val b = a + 3
        return packArgb(1f, lerp(ramp[a], ramp[b], t), lerp(ramp[a + 1], ramp[b + 1], t), lerp(ramp[a + 2], ramp[b + 2], t))
    }

    // Deterministic xorshift32 — seeded, allocation-free, identical on every platform.
    private var rng = 0
    private var emitAccum = 0f
    private var bursted = false
    /** Monotonic seconds, advanced each [update]; drives the wind-gust + curl-noise fields. */
    private var windClockSec = 0f
    /** Whether any wind force is configured — lets the integrator skip the noise work (and stay
     *  byte-identical to the old output) when wind is off. */
    private val hasWind = spec.wind != 0f || spec.windAmplitude != 0f
    /** Whether curl-noise turbulence is on — off (default) skips the field entirely. */
    private val hasTurb = spec.turbulenceStrength > 0f
    /** The sanitized vortex column, or `null` when off. */
    private val column: OGParticleColumn? = spec.column?.sanitized()
    /** Column angular speed ω (rad/s); `0` when there is no column. */
    private val colOmega: Float = column?.let { abs(it.swirl) * TWO_PI } ?: 0f

    init { reset() }

    /** Clear all particles and re-arm the opening [OGParticleSpec.burst]. */
    fun reset() {
        count = 0
        emitAccum = 0f
        bursted = false
        windClockSec = 0f
        rng = (spec.seed * -1640531527) xor 0x9E3779B1.toInt()
        if (rng == 0) rng = 1
    }

    private fun nextUnit(): Float {
        var v = rng
        v = v xor (v shl 13)
        v = v xor (v ushr 17)
        v = v xor (v shl 5)
        rng = v
        return ((v ushr 8) and 0xFFFFFF) / 16_777_216f // [0,1)
    }

    /** Uniform in `[a, b]`. */
    private fun range(a: Float, b: Float): Float = a + (b - a) * nextUnit()

    /** Symmetric jitter multiplier `1 ± j`, clamped non-negative. */
    private fun jitter(j: Float): Float = (1f + j * (nextUnit() * 2f - 1f)).coerceAtLeast(0f)

    /**
     * `true` when nothing is alive and nothing more will spawn on its own (no steady emission, and the
     * opening burst has already fired) — a view can stop its frame loop until the next [burst].
     */
    val isSettled: Boolean get() = count == 0 && spec.emissionRate <= 0f && (bursted || spec.burst <= 0)

    /**
     * Spawn [count] particles now at ([x], [y]) in the normalized `0..1` view (default: the spec's
     * emitter position), with the spec's cone, speed, size, colour and lifetime — e.g. sparks where a
     * tile scored. Capped at `maxParticles`.
     */
    fun burst(count: Int, x: Float = spec.x, y: Float = spec.y) {
        val from = this.count
        repeat(count.coerceIn(0, cap - from)) { spawnOne(x, y) }
        refillOutputs(from, this.count)
    }

    private fun spawnOne(originX: Float = spec.x, originY: Float = spec.y) {
        if (count >= cap) return
        val i = count
        // Origin: uniform in the spawn disk (sqrt for area-uniformity).
        val rr = spec.spawnRadius * sqrt(nextUnit())
        val ra = range(0f, TWO_PI)
        x[i] = originX + rr * cos(ra)
        y[i] = originY + rr * sin(ra)
        // Velocity within the emission cone.
        val a = (spec.angleDeg + spec.spreadDeg * (nextUnit() - 0.5f)) * DEG
        val spd = (spec.speed * jitter(spec.speedJitter))
        vx[i] = spd * cos(a)
        vy[i] = spd * sin(a)
        age[i] = 0f
        life[i] = (spec.lifetimeMs * jitter(spec.lifetimeJitter)).coerceAtLeast(1f)
        sizeMul[i] = jitter(spec.sizeJitter)
        spin[i] = spec.spinDeg * (1f + spec.spinJitter * (nextUnit() * 2f - 1f))
        rotationDeg[i] = range(0f, 360f)
        count = i + 1
    }

    private fun copyParticle(from: Int, to: Int) {
        x[to] = x[from]; y[to] = y[from]
        vx[to] = vx[from]; vy[to] = vy[from]
        age[to] = age[from]; life[to] = life[from]
        sizeMul[to] = sizeMul[from]; spin[to] = spin[from]; rotationDeg[to] = rotationDeg[from]
    }

    /** Advance the simulation by [dtMs] milliseconds (clamp big gaps upstream), then refill outputs. */
    fun update(dtMs: Float) {
        if (cap == 0) return
        val dt = (dtMs.coerceAtLeast(0f)) / 1000f
        if (hasWind || hasTurb) windClockSec += dt

        // Age, integrate, and compact out the dead in one pass.
        var w = 0
        for (r in 0 until count) {
            age[r] += dtMs
            if (age[r] >= life[r]) continue // dead: don't carry it forward
            vx[r] += spec.gravityX * dt
            vy[r] += spec.gravityY * dt
            if (hasWind) {
                // Prevailing wind + a turbulent gust sampled per-particle from a fractal-noise field, so
                // gusts swell/fade and vary across the view (a light vertical flutter makes leaves tumble).
                val t = windClockSec * spec.windFrequency
                val gustX = spec.windAmplitude * OGFxNoise.fbm(t + x[r] * 2.3f, y[r] * 2.3f, 2, spec.windSeed)
                val gustY = spec.windAmplitude * 0.5f * OGFxNoise.fbm(y[r] * 2.3f, t + x[r] * 2.3f, 2, spec.windSeed + 101)
                vx[r] += (spec.wind + gustX) * dt
                vy[r] += gustY * dt
            }
            if (hasTurb) {
                // Curl noise (Bridson 2007): v = curl P = (∂P/∂y, −∂P/∂x) of a scalar noise potential,
                // via central differences. Divergence-free by construction → particles eddy and swirl
                // without artificial clumping or thinning. Applied as a positional advection so it
                // layers cleanly on top of the ballistic velocity.
                val t = windClockSec * 0.35f
                val px = x[r] * CURL_FREQ
                val py = y[r] * CURL_FREQ
                val cvx = (curlPotential(px, py + CURL_EPS, t) - curlPotential(px, py - CURL_EPS, t)) /
                    (2f * CURL_EPS)
                val cvy = -(curlPotential(px + CURL_EPS, py, t) - curlPotential(px - CURL_EPS, py, t)) /
                    (2f * CURL_EPS)
                val k = spec.turbulenceStrength * spec.speed * dt
                x[r] += cvx * k
                y[r] += cvy * k
            }
            if (column != null) {
                // Side view of a circular orbit = a spring toward the axis, plus a limit-cycle damping
                // that grows the swing amplitude A inside the funnel wall and shrinks it outside.
                val dx = x[r] - column.axisX
                val radius = columnRadius(column, y[r])
                val vw = vx[r] / colOmega
                val g = ((dx * dx + vw * vw) / (radius * radius) - 1f).coerceIn(-1f, 3f)
                // Damping rate c (1/s): > 0 outside the wall (shrink), < 0 inside (grow). Shrinking is
                // integrated implicitly so a strong pull can't overshoot and blow up at a long frame.
                val c = 2f * column.inflow * g
                val v = vx[r] - colOmega * colOmega * dx * dt
                vx[r] = if (c >= 0f) v / (1f + c * dt) else v * (1f - c * dt)
            }
            if (spec.drag > 0f) {
                val damp = (1f - spec.drag * dt).coerceAtLeast(0f)
                vx[r] *= damp; vy[r] *= damp
            }
            x[r] += vx[r] * dt
            y[r] += vy[r] * dt
            rotationDeg[r] += spin[r] * dt
            if (w != r) copyParticle(r, w)
            w++
        }
        count = w

        // Spawn: the one-shot burst, then steady emission (both capped).
        if (!bursted && spec.burst > 0) {
            repeat(spec.burst.coerceAtMost(cap - count)) { spawnOne() }
            bursted = true
        }
        if (spec.emissionRate > 0f) {
            emitAccum += spec.emissionRate * dt
            while (emitAccum >= 1f && count < cap) { spawnOne(); emitAccum -= 1f }
            if (count >= cap) emitAccum = 0f
        }

        refillOutputs(0, count)
    }

    /** Refill render outputs (size / colour over life) for particles `from until to`. */
    private fun refillOutputs(from: Int, to: Int) {
        for (i in from until to) {
            val f = (age[i] / life[i]).coerceIn(0f, 1f)
            life01[i] = f
            var sz = lerp(spec.startSize, spec.endSize, f) * sizeMul[i]
            var alpha = lerp(alphaStart, alphaEnd, f)
            if (column != null && column.depth > 0f) {
                // sinθ of the orbit from the existing state (sinθ = −vx/(ωA)); the swirl sign picks
                // which half of the orbit faces the viewer. back = 0 in front … depth at the far side.
                val dx = x[i] - column.axisX
                val vw = vx[i] / colOmega
                val amp = sqrt(dx * dx + vw * vw)
                val front = if (amp > 1e-6f) (-vw / amp).coerceIn(-1f, 1f) * (if (column.swirl < 0f) -1f else 1f) else 1f
                val back = column.depth * (1f - front) * 0.5f
                sz *= 1f - 0.5f * back
                alpha *= 1f - back
            }
            size[i] = sz
            val ai = (alpha * 255f + 0.5f).toInt()
            argb[i] = (ai shl 24) or (rgbAt(f) and 0x00FFFFFF)
        }
    }

    /** Funnel radius at height [py]: linear from top to bottom, held constant beyond either end. */
    private fun columnRadius(c: OGParticleColumn, py: Float): Float {
        val span = c.bottomY - c.topY
        val u = if (span == 0f) 1f else ((py - c.topY) / span).coerceIn(0f, 1f)
        return lerp(c.topRadius, c.bottomRadius, u)
    }

    /** The scalar noise potential P for curl noise — a slowly time-evolving fractal field. */
    private fun curlPotential(px: Float, py: Float, t: Float): Float =
        OGFxNoise.fbm(px + t, py - t * 0.7f, 2, spec.seed + 977)

    private companion object {
        const val DEG = 0.017453292f
        const val TWO_PI = 6.2831855f
        /** Spatial frequency of the curl-noise potential over the normalized 0..1 view. */
        const val CURL_FREQ = 2.2f
        /** Central-difference step for the curl (in potential-field units). */
        const val CURL_EPS = 0.05f
        fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
        fun packArgb(a: Float, r: Float, g: Float, b: Float): Int {
            val ai = (a.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val ri = (r.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val gi = (g.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            val bi = (b.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            return (ai shl 24) or (ri shl 16) or (gi shl 8) or bi
        }
    }
}
