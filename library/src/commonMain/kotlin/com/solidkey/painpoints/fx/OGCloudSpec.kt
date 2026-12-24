package com.solidkey.painpoints.fx

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * **Clouds**: side-view layered cloud silhouettes, described as plain data. Part of the
 * `com.solidkey.painpoints.fx` family. Codec + presets on [OGClouds]; draw with [OGCloudView] or
 * [drawOGCloud] inside any `Canvas`.
 *
 * **Look.** 1 to 4 solid silhouettes stacked back to front. Each edge is a union of round arcs in a few
 * size levels (rounded domes with sharp creases between them) over a flat base. The back layer is the tallest ([color]); each layer in
 * front is shorter (down to 40% of the height) and shifts toward [shadeColor], so a bottom-anchored cloud reads lit from above and
 * shaded underneath with no gradients. For a hanging cloud, give [color] the dark tone so the lowest
 * pouches are darkest.
 *
 * **Composable knobs, not a closed list of forms.** [anchor] picks whether the cloud grows up from a
 * base (`"bottom"`) or hangs down from the top (`"top"`, where the lumps become pouches). [envelope]
 * blends from an edge-to-edge bank (`0`) to a single dome (`1`). Named looks are preset data in
 * [OGClouds]; new ones need no library change.
 *
 * **How it stays 60fps.** A fixed [CLOUD_COLS]-column height profile per layer: at most 4 path fills
 * per frame, no gradients, no `saveLayer`, no paths or arrays allocated per frame (see [OGCloudScratch]).
 */
@kotlinx.serialization.Serializable
data class OGCloudSpec(
    val name: String? = null,
    /** `"bottom"` = grows up from a flat base at the bottom of the bounds; `"top"` = hangs down from the top. */
    val anchor: String = ANCHOR_BOTTOM,
    /** Overall outline `0..1`: `0` = edge-to-edge bank, `1` = a single dome tapering to the sides. */
    val envelope: Float = 1f,
    /** Colour of the back (largest) layer, any SVG colour string. For a cloud lit from above this is the lit tone. */
    val color: String = "#FFFFFF",
    /** Colour the front (smallest) layer reaches, any SVG colour string; layers between blend from [color]. */
    val shadeColor: String = "#8E99A8",
    /** Silhouette layers back to front. Clamped `1..4`. */
    val layers: Int = 3,
    /** Bumpiness `0..1`: `0` = the smooth envelope, `1` = the full bumpy outline. */
    val billow: Float = 0.7f,
    /** Roughly how many big bumps across the width. Clamped `0.5..32`. */
    val lumps: Float = 5f,
    /** Bump size levels: each adds twice as many half-size bumps on top. Clamped `1..4`. */
    val detail: Int = 3,
    /** How fast the outline boils (noise time speed). `0` = still. */
    val churn: Float = 0.06f,
    /** Horizontal drift of the lumps, in widths per second (+ = right). Front layers move a little faster. */
    val drift: Float = 0f,
    /** Overall opacity `0..1`. */
    val opacity: Float = 1f,
    /** Seed for the deterministic outline. */
    val seed: Int = 0,
) {
    /** Clamp every field into its sane range, so lenient model/designer input never breaks a frame. */
    fun sanitized(): OGCloudSpec = copy(
        anchor = if (anchor.trim().equals(ANCHOR_TOP, ignoreCase = true)) ANCHOR_TOP else ANCHOR_BOTTOM,
        envelope = envelope.finiteOr(1f).coerceIn(0f, 1f),
        layers = layers.coerceIn(1, MAX_CLOUD_LAYERS),
        billow = billow.finiteOr(0.7f).coerceIn(0f, 1f),
        lumps = lumps.finiteOr(5f).coerceIn(0.5f, MAX_CLOUD_LUMPS.toFloat()),
        detail = detail.coerceIn(1, MAX_CLOUD_DETAIL),
        churn = churn.finiteOr(0f).coerceIn(0f, 10f),
        drift = drift.finiteOr(0f).coerceIn(-10f, 10f),
        opacity = opacity.finiteOr(1f).coerceIn(0f, 1f),
    )

    companion object {
        const val ANCHOR_BOTTOM = "bottom"
        const val ANCHOR_TOP = "top"
    }
}

/**
 * Columns in each layer's height profile (the path has `CLOUD_COLS + 1` points). Enough for about six
 * columns per bump at the default lumps and detail, so the smallest arcs still read round.
 */
const val CLOUD_COLS = 128

/** Upper bound of [OGCloudSpec.lumps]. */
const val MAX_CLOUD_LUMPS = 32

/** Upper bound of [OGCloudSpec.layers]. */
const val MAX_CLOUD_LAYERS = 4

/** Upper bound of [OGCloudSpec.detail]: past this the smallest bumps are narrower than a column. */
const val MAX_CLOUD_DETAIL = 4

/** Height of the front layer relative to the back one; layers in between step evenly. */
private const val FRONT_LAYER_SCALE = 0.4f

/** Sideways shift of each layer's bumps, in lumps, so a front layer reads as the shaded side of the same bumps. */
private const val LAYER_PHASE = 0.35f

/** Nominal arc radius as a fraction of the arc spacing; below 1, so neighbours meet in a visible crease. */
private const val BIG_ARC = 0.65f

/**
 * Slope (rise over run, in pixels) of the skirt below each arc's sides. A height profile can't overhang,
 * so without it an arc standing above its neighbours drops in a vertical cliff from its centre line.
 */
private const val SKIRT = 3f

/** How much the big arcs' tops vary below the envelope, as a fraction of it. */
private const val TOP_SPREAD = 0.35f

/** How far each smaller arc pokes above the outline it sits on, as a fraction of its own radius. */
private const val POKE = 0.75f

private fun halfPow(n: Int): Float { var v = 1f; repeat(n) { v *= 0.5f }; return v }

/** Height scale of [layer] (0 = back) for a cloud of [layers] layers: `1` at the back down to [FRONT_LAYER_SCALE]. */
internal fun cloudLayerScale(layer: Int, layers: Int): Float =
    if (layers <= 1) 1f else 1f - (1f - FRONT_LAYER_SCALE) * layer / (layers - 1)

/** Largest view pitch a cloud honours, in degrees either way; beyond it a side-view silhouette stops reading as a cloud. */
const val MAX_CLOUD_PITCH_DEG = 45f

/** Front-to-back depth of a cloud, as a fraction of its height: how far its layers spread apart at a 90 degree pitch. */
private const val CLOUD_DEPTH = 0.5f

/** How far a fully looked-up-at cloud's layers darken toward the shade colour (the underside in shadow). */
private const val UNDERSIDE_SHADE = 0.6f

/** How far a fully looked-down-at cloud's front layers lighten toward the lit colour; below 1 so layers stay apart. */
private const val TOP_LIGHT = 0.6f

/** [pitchDeg] clamped to the supported range, as a signed fraction `-1..1` of [MAX_CLOUD_PITCH_DEG]. */
private fun pitchFraction(pitchDeg: Float): Float =
    (pitchDeg.finiteOr(0f) / MAX_CLOUD_PITCH_DEG).coerceIn(-1f, 1f)

/**
 * The share of a cloud's height its layers spread apart over at [pitchDeg]: `CLOUD_DEPTH * |sin(pitch)|`.
 * [cloudEdgeHeight] scales the layers so the whole stack still fits its bounds.
 */
internal fun cloudPitchSpan(pitchDeg: Float): Float =
    CLOUD_DEPTH * abs(sin(pitchFraction(pitchDeg) * MAX_CLOUD_PITCH_DEG * PI.toFloat() / 180f))

/**
 * How far [layer]'s edge moves away from the cloud's base at [pitchDeg], as a fraction of its height.
 * Looking down (positive pitch) the far layers move away from the base; looking up the near ones do
 * ([cloudEdgeHeight] turns this into each layer's height). The fill still reaches the base. [hangs] flips "away from the base" to downward for a top-anchored cloud. The lowest layer stays on the
 * base, so the result is `0..cloudPitchSpan(pitchDeg)`.
 */
internal fun cloudLayerLift(layer: Int, layers: Int, pitchDeg: Float, hangs: Boolean): Float {
    val depth = if (layers <= 1) 0f else 1f - layer.toFloat() / (layers - 1) // 1 = back, 0 = front
    val span = cloudPitchSpan(pitchDeg)
    val tilt = if (pitchFraction(pitchDeg) < 0f != hangs) -span else span
    return tilt * depth - minOf(0f, tilt)
}

/**
 * The height, in pixels, [layer]'s profile is scaled to in a box [h] tall at [pitchDeg]. Each layer's
 * nominal peak is `cloudLayerScale * base + lift`; `base` is the largest height for which no layer's peak
 * passes [h], so the tallest layer fills the box whichever way the cloud is viewed. At pitch `0`
 * this is exactly [h] for every layer. Scaling the whole outline (not shifting it) keeps its ends on the base.
 */
internal fun cloudEdgeHeight(layer: Int, layers: Int, pitchDeg: Float, hangs: Boolean, h: Float): Float {
    var base = Float.MAX_VALUE
    for (l in 0 until layers) {
        base = minOf(base, (1f - cloudLayerLift(l, layers, pitchDeg, hangs)) / cloudLayerScale(l, layers))
    }
    return h * (base + cloudLayerLift(layer, layers, pitchDeg, hangs) / cloudLayerScale(layer, layers))
}

/**
 * Where [layer]'s fill sits between the lit (`0`) and shade (`1`) colours at [pitchDeg]. Side on, the back
 * layer is lit and the front one shaded. Looking down shows sunlit tops, so the front layers lighten toward
 * lit (never all the way, so the layers still read apart); looking up shows the shadowed underside, so every layer darkens toward shade.
 */
internal fun cloudLayerShade(layer: Int, layers: Int, pitchDeg: Float): Float {
    val t = if (layers <= 1) 0f else layer.toFloat() / (layers - 1)
    val p = pitchFraction(pitchDeg)
    return if (p >= 0f) t * (1f - p * TOP_LIGHT) else t + (1f - t) * -p * UNDERSIDE_SHADE
}

/** The bank-to-dome envelope `0..1` at `u`: `1` everywhere for a bank, `sin(PI u)` for a dome. */
private fun cloudEnvelope(u: Float, envelope: Float): Float {
    val dome = sin(PI.toFloat() * u.coerceIn(0f, 1f)).coerceAtLeast(0f)
    return 1f + (dome - 1f) * envelope
}

/** Linear sample of a profile array at `u` in `0..1`. */
private fun sampleProfile(profile: FloatArray, u: Float): Float {
    val x = u.coerceIn(0f, 1f) * CLOUD_COLS
    val i = x.toInt().coerceAtMost(CLOUD_COLS - 1)
    val f = x - i
    return profile[i] + (profile[i + 1] - profile[i]) * f
}

/** Most arcs one octave can need: [OGCloudSpec.lumps] up to [MAX_CLOUD_LUMPS], doubled per further octave, plus the 2 neighbours each side and rounding. */
private const val MAX_OCTAVE_ARCS = (MAX_CLOUD_LUMPS shl (MAX_CLOUD_DETAIL - 1)) + 6

/**
 * Working memory for [cloudProfile]: the previous octave's outline and the current octave's arcs. Each arc
 * is computed once per octave, then every column only reads the few arcs near it.
 */
internal class OGCloudProfileWork {
    internal val prev = FloatArray(CLOUD_COLS + 1)
    internal val arcX = FloatArray(MAX_OCTAVE_ARCS)
    internal val arcRx = FloatArray(MAX_OCTAVE_ARCS)
    internal val arcRy = FloatArray(MAX_OCTAVE_ARCS)
    internal val arcY = FloatArray(MAX_OCTAVE_ARCS)
}

/**
 * Fill [out] (size `>= CLOUD_COLS + 1`) with [layer]'s height profile at [timeSec], as fractions `0..1`
 * of the cloud's height. [aspect] is the bounds' width / height, so bumps stay round in pixels. [work]
 * is reusable working memory; [seedOffset] is added to the spec's seed. Pure and deterministic: the same inputs always give the same
 * profile on every platform. Expects a [OGCloudSpec.sanitized] spec.
 *
 * The edge is a union of circular arcs, which gives rounded tops with sharp creases between them (a
 * smoothed noise line gives peaks instead, which reads as mountains). Octave `0` places about
 * [OGCloudSpec.lumps] overlapping arcs whose tops follow the envelope; each further octave up to
 * [OGCloudSpec.detail] places twice as many half-size arcs sitting on the outline so far. Arc size and
 * placement jitter come from noise sampled per arc, moving with [OGCloudSpec.churn] over time; [OGCloudSpec.drift]
 * slides the arcs sideways. Every layer uses the same arcs shifted by [LAYER_PHASE], so the shading
 * follows the bumps. [OGCloudSpec.billow] blends from the smooth envelope (`0`) to the full bumpy outline (`1`).
 *
 * Cost per layer: one pass computing each octave's arcs (2 noise samples per arc, about 50 arcs at the
 * defaults), then 5 arc tests per column per octave.
 */
internal fun cloudProfile(
    spec: OGCloudSpec, layer: Int, timeSec: Float, aspect: Float, out: FloatArray, work: OGCloudProfileWork, seedOffset: Int = 0,
) {
    val prev = work.prev
    val layerScale = cloudLayerScale(layer, spec.layers)
    val shift = spec.drift * timeSec * (1f + 0.3f * layer) + layer * LAYER_PHASE / spec.lumps
    val y = timeSec * spec.churn
    // Hashed, so neighbouring seeds land far apart in the noise field instead of giving shifted copies.
    val seedOff = OGFxMath.hash01(spec.seed + seedOffset, 7919) * 997f
    // The arcs' centre line is the floor, so a gap between two arcs is a deep crease, never a hole.
    val ry0 = BIG_ARC * aspect / spec.lumps
    val reserve = POKE * ry0 * (1f - halfPow(spec.detail - 1))
    for (i in 0..CLOUD_COLS) out[i] = layerScale * cloudEnvelope(i.toFloat() / CLOUD_COLS, spec.envelope) - reserve - ry0
    var count = spec.lumps
    for (octave in 0 until spec.detail) {
        if (octave > 0) out.copyInto(prev, 0, 0, CLOUD_COLS + 1)
        val step = 1f / count
        // Radius <= 0.85 step and jitter <= 0.15 step; the two nearest arcs each side of a column cover the skirts that matter.
        val j0 = floor((0f - shift) / step).toInt() - 2
        val j1 = minOf(floor((1f - shift) / step).toInt() + 2, j0 + MAX_OCTAVE_ARCS - 1)
        for (j in j0..j1) {
            val size = OGFxNoise.noise2(j * 0.731f + octave * 19.17f + seedOff, y)
            val jitter = OGFxNoise.noise2(j * 0.419f + octave * 7.31f + 50f + seedOff, y)
            val cx = (j + 0.5f + 0.15f * jitter) * step + shift
            val env = cloudEnvelope(cx, spec.envelope)
            // Arcs shrink where the envelope is low, so a dome tapers into small puffs at its sides.
            val rx = step * (BIG_ARC + 0.2f * size) * (0.35f + 0.65f * env)
            val ry = rx * aspect
            val top = if (octave == 0) {
                layerScale * env * (1f - TOP_SPREAD * (1f - size)) - reserve
            } else {
                sampleProfile(prev, cx) + POKE * ry
            }
            val k = j - j0
            work.arcX[k] = cx; work.arcRx[k] = rx; work.arcRy[k] = ry; work.arcY[k] = top - ry
        }
        for (i in 0..CLOUD_COLS) {
            val u = i.toFloat() / CLOUD_COLS
            val jc = floor((u - shift) / step).toInt()
            var h = out[i]
            for (j in maxOf(jc - 2, j0)..minOf(jc + 2, j1)) {
                val k = j - j0
                val cx = work.arcX[k]; val rx = work.arcRx[k]; val ry = work.arcRy[k]; val cy = work.arcY[k]
                val ax = abs(u - cx)
                val arc = if (ax < rx) {
                    val q = ax / rx
                    cy + ry * sqrt(1f - q * q)
                } else {
                    cy - (ax - rx) * SKIRT * aspect
                }
                h = max(h, arc)
            }
            out[i] = h
        }
        count *= 2f
    }
    for (i in 0..CLOUD_COLS) {
        val target = layerScale * cloudEnvelope(i.toFloat() / CLOUD_COLS, spec.envelope)
        out[i] = ((1f - spec.billow) * target + spec.billow * out[i]).coerceIn(0f, 1f)
    }
}

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback
