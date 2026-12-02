package com.solidkey.painpoints.fx

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.solidkey.painpoints.ai.toSpecColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Visual shape of each debris fragment.
 *
 * - [ROCK] — irregular convex polygon (jagged stone chunk)
 * - [SHARD] — thin elongated triangle (glass / ice splinter)
 * - [SPLINTER] — needle line (wood / bone fragment)
 * - [CIRCLE] — soft filled circle (pebble / dust grain / liquid drop)
 */
enum class OGDebrisShape { ROCK, SHARD, SPLINTER, CIRCLE }

/**
 * **Debris burst** — fragments ejected from a collision point, travelling under configurable gravity.
 * Part of the `com.solidkey.painpoints.fx` family.  Decode + presets on [OGDebris]; resolve particle
 * initial conditions once with [debrisParticles], then draw each frame with [drawOGDebrisFrame].
 *
 * The defining parameter is [gravity] in **dp/s²**:
 * - `0` = zero-g (space) — fragments travel in straight lines forever.
 * - `980` ≈ Earth — fragments arc downward realistically.
 * - `162` ≈ Moon — slow graceful arcs.
 * - Any negative value flips the gravity direction (upward pull, plasma jets, anti-gravity).
 *
 * [impactAngleDeg] points the ejection cone (270° = fragments fly upward, 90° = downward, 0° = right).
 * [spread] is the full angular width of the cone. With spread = 360° all directions are covered
 * evenly (omnidirectional debris cloud).
 *
 * Caller drives [drawOGDebrisFrame] with a `progress 0..1` that maps to `0..[duration]` seconds.
 * No internal clock — composable wrappers or the OGStage timeline supply the value.
 */
@kotlinx.serialization.Serializable
data class OGDebrisSpec(
    val name: String? = null,
    /** Primary fragment colour — any SVG colour string. */
    val fragmentColor: String = "#888888",
    /** Secondary soft dust / cloud colour. */
    val dustColor: String = "#BBBBBB",
    /** Number of solid fragments. Clamped `1..60`. */
    val fragmentCount: Int = 14,
    /** Soft dust/smoke particles behind the burst (`0` = disabled). Clamped `0..20`. */
    val dustCount: Int = 6,
    /**
     * Gravitational acceleration in dp/s² applied to fragment trajectories.
     * `0` = zero-g (space). Positive = downward. Clamped `−5000..5000`.
     */
    val gravity: Float = 980f,
    /** Initial ejection speed as a fraction of `min(width, height)` per second. Clamped `0.01..3`. */
    val speed: Float = 0.45f,
    /** Angular spread of the ejection cone in degrees (`5..360`). */
    val spread: Float = 180f,
    /** Direction the ejection cone faces in degrees (`270` = up, `90` = down, `0` = right). */
    val impactAngleDeg: Float = 270f,
    /** Maximum fragment radius as a fraction of `min(width, height)`. Clamped `0.002..0.2`. */
    val fragmentSize: Float = 0.028f,
    /** Shape of solid fragments. */
    val fragmentShape: OGDebrisShape = OGDebrisShape.ROCK,
    /** Seconds that progress `0..1` maps to — controls how fast fragments travel. Clamped `0.1..5`. */
    val duration: Float = 1.2f,
    /** Seed for deterministic particle layout (same seed = same burst on every platform). */
    val seed: Int = 0,
) {
    fun sanitized(): OGDebrisSpec = copy(
        fragmentCount = fragmentCount.coerceIn(1, 60),
        dustCount = dustCount.coerceIn(0, 20),
        spread = spread.coerceIn(5f, 360f),
        speed = speed.coerceIn(0.01f, 3f),
        fragmentSize = fragmentSize.coerceIn(0.002f, 0.2f),
        gravity = gravity.coerceIn(-5000f, 5000f),
        duration = duration.coerceIn(0.1f, 5f),
    )
}

/**
 * Pre-resolved initial conditions for one fragment in a debris burst. Build a list once with
 * [debrisParticles] from the spec + seed; reuse the same list every frame inside [drawOGDebrisFrame].
 *
 * Velocities are in normalized units (fraction of `minSide` per second).
 */
data class OGDebrisParticle(
    /** Initial X velocity (normalized fraction of minSide / second). */
    val vx: Float,
    /** Initial Y velocity (normalized fraction of minSide / second). Positive = downward on screen. */
    val vy: Float,
    /** Fragment radius as a fraction of minSide. */
    val size: Float,
    /** Initial rotation angle in radians. */
    val rotation: Float,
    /** Angular velocity in radians per second (spin as it flies). */
    val spin: Float,
    /** Brightness offset `0..1` to vary tint across fragments. */
    val brightness: Float,
    /** Base alpha before fade-out. */
    val alpha: Float,
    /** True for the soft dust cloud particles (drawn differently). */
    val isDust: Boolean,
)

/**
 * Resolve a [spec]'s fragment initial conditions — deterministic from [OGDebrisSpec.seed]. Build once
 * per impact event; reuse the list every frame by passing it to [drawOGDebrisFrame].
 */
fun debrisParticles(spec: OGDebrisSpec): List<OGDebrisParticle> {
    val s = spec.sanitized()
    val out = mutableListOf<OGDebrisParticle>()
    val halfSpread = s.spread / 2f
    val baseRad = s.impactAngleDeg * (PI.toFloat() / 180f)

    fun spawn(idx: Int, isDust: Boolean) {
        // Stratified angle within the ejection cone → more uniform spread than pure random
        val slotCount = if (isDust) s.dustCount else s.fragmentCount
        val slotFrac = if (slotCount > 1) idx.toFloat() / (slotCount - 1) else 0.5f
        val angleOffset = OGFxMath.lerp(-halfSpread, halfSpread, slotFrac) *
                (PI.toFloat() / 180f) + OGFxMath.hashSigned(idx, s.seed) * (halfSpread * 0.25f) * (PI.toFloat() / 180f)
        val angle = baseRad + angleOffset
        val speedMult = if (isDust) 0.35f + 0.3f * OGFxMath.hash01(idx + 200, s.seed)
                        else        0.55f + 0.45f * OGFxMath.hash01(idx, s.seed)
        val v = s.speed * speedMult
        val vx = cos(angle) * v
        val vy = sin(angle) * v
        val sizeMult = if (isDust) 1.4f + 0.8f * OGFxMath.hash01(idx + 400, s.seed)
                       else        0.3f + 0.7f * OGFxMath.hash01(idx + 100, s.seed)
        val size = s.fragmentSize * sizeMult
        val rotation = OGFxMath.hash01(idx + 300, s.seed) * 2f * PI.toFloat()
        val spinDir = if (OGFxMath.hash01(idx + 500, s.seed) > 0.5f) 1f else -1f
        val spin = spinDir * (1.5f + 3f * OGFxMath.hash01(idx + 600, s.seed))
        val brightness = 0.7f + 0.3f * OGFxMath.hash01(idx + 700, s.seed)
        val alpha = if (isDust) 0.35f + 0.2f * OGFxMath.hash01(idx + 800, s.seed)
                    else        0.75f + 0.25f * OGFxMath.hash01(idx + 900, s.seed)
        out += OGDebrisParticle(vx.toFloat(), vy.toFloat(), size, rotation, spin, brightness, alpha, isDust)
    }

    for (i in 0 until s.fragmentCount) spawn(i, isDust = false)
    for (i in 0 until s.dustCount) spawn(i, isDust = true)
    return out
}

/**
 * Draw one frame of a debris burst into the current [DrawScope].
 *
 * Each particle follows a parabolic trajectory driven by [gravity]:
 * - `x(t) = originX + vx·t`
 * - `y(t) = originY + vy·t + ½·(gravity/minSide)·t²`
 *
 * where `t = progress × duration` in seconds. At `gravity = 0` (space) trajectories are straight.
 * Fragments fade and shrink as [progress] approaches 1.
 *
 * @param spec     The debris parameters.
 * @param particles Pre-resolved list from [debrisParticles] — build once, reuse every frame.
 * @param originX  Impact point X, normalized `0..1`.
 * @param originY  Impact point Y, normalized `0..1`.
 * @param progress `0` = impact instant, `1` = end of burst.
 */
fun DrawScope.drawOGDebrisFrame(
    spec: OGDebrisSpec,
    particles: List<OGDebrisParticle>,
    originX: Float,
    originY: Float,
    progress: Float,
) {
    if (progress <= 0f || progress > 1f || particles.isEmpty()) return
    val s = spec.sanitized()
    val w = size.width; val h = size.height
    if (w <= 0f || h <= 0f) return
    val minSide = min(w, h)

    val t = progress * s.duration                       // seconds elapsed
    val gravNorm = s.gravity / minSide                  // gravity in normalized units (1/s²)
    val fade = (1f - progress.pow(0.75f)).coerceIn(0f, 1f)
    val shrink = 1f - progress * 0.45f

    val fragColor = s.fragmentColor.toSpecColor() ?: Color.Gray
    val dustColor = s.dustColor.toSpecColor() ?: Color.LightGray

    for (p in particles) {
        val px = (originX + p.vx * t) * w
        val py = (originY + p.vy * t + 0.5f * gravNorm * t * t) * h

        // Skip particles that flew entirely off screen (saves draw calls)
        if (px < -minSide || px > w + minSide || py < -minSide || py > h + minSide) continue

        val alpha = (p.alpha * fade).coerceIn(0f, 1f)
        if (alpha <= 0.01f) continue

        val angle = p.rotation + p.spin * t
        val radius = (p.size * shrink * minSide).coerceAtLeast(1f)

        if (p.isDust) {
            // Soft semi-transparent circle — multiple shells for a soft blob look
            val dc = dustColor.copy(alpha = alpha * 0.5f)
            drawCircle(dc, radius * 1.6f, Offset(px, py))
            drawCircle(dustColor.copy(alpha = alpha * 0.3f), radius * 2.6f, Offset(px, py))
        } else {
            val tint = fragColor.lerp(Color.White, p.brightness * 0.15f)
            val c = tint.copy(alpha = alpha)
            drawDebrisFragment(s.fragmentShape, px, py, radius, angle, c, p.hashCode())
        }
    }
}

/** Lighten [this] colour toward [other] by [fraction]. */
private fun Color.lerp(other: Color, fraction: Float): Color = Color(
    red   = red   + (other.red   - red)   * fraction,
    green = green + (other.green - green) * fraction,
    blue  = blue  + (other.blue  - blue)  * fraction,
    alpha = alpha,
)

private fun DrawScope.drawDebrisFragment(
    shape: OGDebrisShape,
    px: Float,
    py: Float,
    radius: Float,
    rotation: Float,
    color: Color,
    particleHash: Int,
) {
    when (shape) {
        OGDebrisShape.CIRCLE -> drawCircle(color, radius, Offset(px, py))

        OGDebrisShape.ROCK -> {
            // Irregular convex polygon (5–7 sides, perturbed radii)
            val sides = 5 + abs(particleHash % 3)
            val path = Path()
            for (i in 0..sides) {
                val a = rotation + i * (2f * PI.toFloat() / sides)
                val r = radius * (0.6f + 0.4f * OGFxMath.hash01(i, particleHash))
                val x = px + cos(a) * r
                val y = py + sin(a) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color)
            // Bright edge highlight (top-left face)
            drawPath(path, color.copy(alpha = color.alpha * 0.4f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = radius * 0.18f))
        }

        OGDebrisShape.SHARD -> {
            // Thin elongated triangle — sharp tip along rotation axis
            val len = radius * 2.8f
            val wid = radius * 0.38f
            val cosA = cos(rotation); val sinA = sin(rotation)
            val cosB = cos(rotation + PI.toFloat() / 2); val sinB = sin(rotation + PI.toFloat() / 2)
            val path = Path()
            path.moveTo(px + cosA * len,       py + sinA * len)
            path.lineTo(px + cosB * wid,       py + sinB * wid)
            path.lineTo(px - cosB * wid,       py - sinB * wid)
            path.close()
            drawPath(path, color)
            // Bright glint on the shard face
            drawPath(path, Color.White.copy(alpha = color.alpha * 0.35f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = radius * 0.12f))
        }

        OGDebrisShape.SPLINTER -> {
            val len = radius * 3.2f
            drawLine(
                color,
                Offset(px - cos(rotation) * len, py - sin(rotation) * len),
                Offset(px + cos(rotation) * len, py + sin(rotation) * len),
                strokeWidth = (radius * 0.28f).coerceAtLeast(1f),
                cap = StrokeCap.Round,
            )
        }
    }
}
