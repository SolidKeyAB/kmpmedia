package com.solidkey.painpoints.motion

import kotlin.jvm.JvmField
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * An easing curve: maps an input `0..1` to an output, normally `0..1` (the overshoot / anticipate
 * curves and some custom ones leave that range). Shared by motion-design timing, stagger and keyframe
 * tracks (`com.solidkey.painpoints.compositor.OGEasing` is an alias of this). Evaluate with
 * [ease].
 *
 * Use one of the seven named curves ([LINEAR], [EASE_OUT], [OVERSHOOT], ...) or build your own:
 * - [cubicBezier]: a CSS-style cubic Bézier, e.g. `cubicBezier(0.4f, 0f, 0.2f, 1f)`.
 * - [steps]: a hold / stepped curve, e.g. `steps(4)` for a 4-frame sprite pop.
 * - [linear]: a piecewise-linear curve through evenly spaced values, which can draw bounce and
 *   elastic shapes: `linear(0f, 1.1f, 0.95f, 1f)`.
 * - [of]: any function, code only (it cannot be written to JSON).
 *
 * **Text and JSON form.** Every curve except [of] has one text form, the CSS syntax: `"EASE_OUT"`,
 * `"cubic-bezier(0.4,0,0.2,1)"`, `"steps(4)"`, `"steps(4,jump-start)"`, `"linear(0,1.1,0.95,1)"`.
 * Names are read leniently (`"easeOut"`, `"ease_out"`, `"out"` all work, plus the CSS keywords
 * `"ease"`, `"step-start"`, `"step-end"`). An unknown name or a malformed curve is an error, never a
 * silent substitute: see [parse].
 *
 * Evaluating a curve allocates nothing, so it is safe in a draw-phase loop.
 */
@Serializable(with = OGEasingSerializer::class)
sealed class OGEasing {

    /** The curve on an input already clamped to `0..1`. */
    internal abstract fun transform(x: Float): Float

    /** The curve's text form (see the class doc); [of] curves print `custom`. */
    abstract override fun toString(): String

    // Curves are subclasses (not lambdas) so evaluation stays on primitive floats: a (Float) -> Float
    // lambda would box on every call on the JVM.
    private abstract class Named(private val name: String) : OGEasing() {
        override fun toString(): String = name
    }

    private data class CubicBezier(val x1: Float, val y1: Float, val x2: Float, val y2: Float) : OGEasing() {
        override fun transform(x: Float): Float {
            if (x <= 0f || x >= 1f) return x
            // Solve bx(t) = x for t (Newton, then bisection if the slope is too flat), return by(t).
            var t = x
            repeat(8) {
                val err = bezier(t, x1, x2) - x
                if (abs(err) < EPS) return bezier(t, y1, y2)
                val slope = bezierSlope(t, x1, x2)
                if (abs(slope) < EPS) return@repeat
                t -= err / slope
            }
            var lo = 0f
            var hi = 1f
            t = x
            repeat(30) {
                val v = bezier(t, x1, x2)
                if (abs(v - x) < EPS) return bezier(t, y1, y2)
                if (v < x) lo = t else hi = t
                t = (lo + hi) / 2f
            }
            return bezier(t, y1, y2)
        }

        override fun toString(): String = "cubic-bezier(${fmt(x1)},${fmt(y1)},${fmt(x2)},${fmt(y2)})"
    }

    private data class Steps(val count: Int, val jumpStart: Boolean) : OGEasing() {
        override fun transform(x: Float): Float {
            if (x >= 1f) return 1f
            val n = count.toFloat()
            return if (jumpStart) (floor(x * n) + 1f).coerceAtMost(n) / n else floor(x * n) / n
        }

        override fun toString(): String = if (jumpStart) "steps($count,jump-start)" else "steps($count)"
    }

    private class Linear(private val points: FloatArray) : OGEasing() {
        override fun transform(x: Float): Float {
            val segments = points.size - 1
            val pos = x * segments
            val i = floor(pos).toInt().coerceAtMost(segments - 1)
            val a = points[i]
            return a + (points[i + 1] - a) * (pos - i)
        }

        override fun equals(other: Any?): Boolean = other is Linear && points.contentEquals(other.points)
        override fun hashCode(): Int = points.contentHashCode()
        override fun toString(): String = points.joinToString(",", "linear(", ")") { fmt(it) }
    }

    internal class Custom(private val f: OGEasingFunction) : OGEasing() {
        override fun transform(x: Float): Float = f.transform(x)
        override fun toString(): String = "custom"
    }

    companion object {
        /** Constant speed. */
        @JvmField val LINEAR: OGEasing = object : Named("LINEAR") {
            override fun transform(x: Float): Float = x
        }

        /** Starts slow, accelerates (quadratic). */
        @JvmField val EASE_IN: OGEasing = object : Named("EASE_IN") {
            override fun transform(x: Float): Float = x * x
        }

        /** Starts fast, decelerates (quadratic): the classic UI "arrive gently". */
        @JvmField val EASE_OUT: OGEasing = object : Named("EASE_OUT") {
            override fun transform(x: Float): Float = 1f - (1f - x) * (1f - x)
        }

        /** Slow at both ends, fast in the middle (smoothstep-like). */
        @JvmField val EASE_IN_OUT: OGEasing = object : Named("EASE_IN_OUT") {
            override fun transform(x: Float): Float =
                if (x < 0.5f) 2f * x * x else 1f - 2f * (1f - x) * (1f - x)
        }

        /** Eases out but overshoots past the target and springs back: a lively pop (can exceed 1). */
        @JvmField val OVERSHOOT: OGEasing = object : Named("OVERSHOOT") {
            override fun transform(x: Float): Float {
                val p = x - 1f
                return 1f + (BACK + 1f) * p * p * p + BACK * p * p
            }
        }

        /** Winds up *backwards* first (dips below 0) before launching: anticipation before a move. */
        @JvmField val ANTICIPATE: OGEasing = object : Named("ANTICIPATE") {
            override fun transform(x: Float): Float = (BACK + 1f) * x * x * x - BACK * x * x
        }

        /** Anticipates at the start AND overshoots at the end (back-in-out): a snappy there-and-settle. */
        @JvmField val ANTICIPATE_OVERSHOOT: OGEasing = object : Named("ANTICIPATE_OVERSHOOT") {
            override fun transform(x: Float): Float {
                val c2 = BACK * 1.525f
                return if (x < 0.5f) {
                    val u = 2f * x
                    (u * u * ((c2 + 1f) * u - c2)) / 2f
                } else {
                    val u = 2f * x - 2f
                    (u * u * ((c2 + 1f) * u + c2) + 2f) / 2f
                }
            }
        }

        /** The seven named curves, in their original order (each maps 0 to 0 and 1 to 1). */
        val entries: List<OGEasing> =
            listOf(LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, OVERSHOOT, ANTICIPATE, ANTICIPATE_OVERSHOOT)

        /**
         * A CSS-style cubic Bézier through `(0,0)`, `(x1,y1)`, `(x2,y2)`, `(1,1)`. [x1] and [x2] must
         * be in `0..1` (so time only moves forward); [y1] / [y2] may leave it to overshoot.
         */
        fun cubicBezier(x1: Float, y1: Float, x2: Float, y2: Float): OGEasing {
            require(x1 in 0f..1f && x2 in 0f..1f) { "cubic-bezier x1 and x2 must be in 0..1 (got $x1, $x2)" }
            require(y1.isFinite() && y2.isFinite()) { "cubic-bezier y1 and y2 must be finite" }
            return CubicBezier(x1, y1, x2, y2)
        }

        /**
         * A stepped curve with [count] equal holds. By default the jump comes at the end of each step
         * (CSS `jump-end`: starts at 0); [jumpStart] jumps at the start (starts at `1/count`).
         */
        fun steps(count: Int, jumpStart: Boolean = false): OGEasing {
            require(count >= 1) { "steps count must be at least 1 (got $count)" }
            return Steps(count, jumpStart)
        }

        /** A piecewise-linear curve through at least two evenly spaced [points] (first at 0, last at 1). */
        fun linear(vararg points: Float): OGEasing {
            require(points.size >= 2) { "linear() needs at least 2 points (got ${points.size})" }
            require(points.all { it.isFinite() }) { "linear() points must be finite" }
            return Linear(points.copyOf())
        }

        /**
         * Any curve as a function of `0..1` (input is clamped first). Code only: encoding it to JSON
         * throws, and two `of` curves are equal only if they are the same instance.
         */
        fun of(curve: OGEasingFunction): OGEasing = Custom(curve)

        /**
         * Parse an easing from its text form (see the class doc). Throws [IllegalArgumentException]
         * naming the bad input for an unknown name or a malformed curve.
         */
        fun parse(text: String): OGEasing {
            val raw = text.trim()
            val open = raw.indexOf('(')
            if (open < 0) {
                return NAMES[raw.lowercase().filterNot { it == '_' || it == '-' || it == ' ' }]
                    ?: throw IllegalArgumentException("Unknown easing \"$text\". $HELP")
            }
            require(raw.endsWith(')')) { "Malformed easing \"$text\": missing ')'. $HELP" }
            val fn = raw.substring(0, open).trim().lowercase().filterNot { it == '_' || it == '-' }
            val args = raw.substring(open + 1, raw.length - 1).split(',').map { it.trim() }
            fun nums(): FloatArray = FloatArray(args.size) {
                args[it].toFloatOrNull() ?: throw IllegalArgumentException("Malformed easing \"$text\": \"${args[it]}\" is not a number")
            }
            return when (fn) {
                "cubicbezier", "cubic" -> {
                    val n = nums()
                    require(n.size == 4) { "Malformed easing \"$text\": cubic-bezier takes 4 numbers" }
                    cubicBezier(n[0], n[1], n[2], n[3])
                }
                "steps" -> {
                    require(args.size in 1..2) { "Malformed easing \"$text\": steps takes a count and an optional position" }
                    val count = args[0].toIntOrNull() ?: throw IllegalArgumentException("Malformed easing \"$text\": steps count must be a whole number")
                    val jumpStart = when (args.getOrNull(1)?.lowercase()) {
                        null, "end", "jump-end" -> false
                        "start", "jump-start" -> true
                        else -> throw IllegalArgumentException("Malformed easing \"$text\": steps position must be jump-start or jump-end")
                    }
                    steps(count, jumpStart)
                }
                "linear" -> linear(*nums())
                else -> throw IllegalArgumentException("Unknown easing function \"$text\". $HELP")
            }
        }

        private val NAMES: Map<String, OGEasing> by lazy {
            mapOf(
                "linear" to LINEAR,
                "easein" to EASE_IN, "in" to EASE_IN,
                "easeout" to EASE_OUT, "out" to EASE_OUT,
                "easeinout" to EASE_IN_OUT, "inout" to EASE_IN_OUT,
                "overshoot" to OVERSHOOT, "backout" to OVERSHOOT, "pop" to OVERSHOOT,
                "anticipate" to ANTICIPATE, "backin" to ANTICIPATE, "back" to ANTICIPATE,
                "anticipateovershoot" to ANTICIPATE_OVERSHOOT, "backinout" to ANTICIPATE_OVERSHOOT,
                // CSS keywords with their exact CSS definitions.
                "ease" to CubicBezier(0.25f, 0.1f, 0.25f, 1f),
                "stepstart" to Steps(1, jumpStart = true),
                "stepend" to Steps(1, jumpStart = false),
            )
        }

        private const val HELP = "Use a name (linear, easeIn, easeOut, easeInOut, overshoot, anticipate, " +
            "anticipateOvershoot, ease) or cubic-bezier(x1,y1,x2,y2), steps(n[,jump-start]), linear(v0,v1,...)."
    }
}

/**
 * A custom easing function for [OGEasing.of]: maps an input clamped to `0..1` to an output. A
 * `fun interface` (not a Kotlin function type) so it takes and returns primitive floats without boxing.
 */
fun interface OGEasingFunction {
    fun transform(x: Float): Float
}

/** Serializes an [OGEasing] as its text form; decoding uses [OGEasing.parse], so bad input fails. */
internal object OGEasingSerializer : KSerializer<OGEasing> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.solidkey.painpoints.motion.OGEasing", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: OGEasing) {
        if (value is OGEasing.Custom) throw SerializationException("OGEasing.of { } curves cannot be encoded")
        encoder.encodeString(value.toString())
    }

    override fun deserialize(decoder: Decoder): OGEasing = try {
        OGEasing.parse(decoder.decodeString())
    } catch (e: IllegalArgumentException) {
        throw SerializationException(e.message, e)
    }
}

private const val BACK = 1.70158f
private const val EPS = 1e-6f

private fun bezier(t: Float, p1: Float, p2: Float): Float {
    val u = 1f - t
    return 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t
}

private fun bezierSlope(t: Float, p1: Float, p2: Float): Float {
    val u = 1f - t
    return 3f * u * u * p1 + 6f * u * t * (p2 - p1) + 3f * t * t * (1f - p2)
}

/** Shortest stable text for a curve parameter: whole numbers print without ".0". */
private fun fmt(v: Float): String = if (v == floor(v) && abs(v) < 1e6f) v.toInt().toString() else v.toString()
