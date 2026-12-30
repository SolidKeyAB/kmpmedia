package com.solidkey.painpoints.audio.synth

import kotlin.math.abs

/**
 * Which mix bus a voice plays on. Each bus has its own volume on [OGSynthPlayer], and the MUSIC bus
 * can be ducked under loud SFX ([OGSynthPlayer.ducking]).
 */
enum class OGSynthBus { SFX, MUSIC }

/**
 * Look-ahead peak limiter for the stereo master (stereo-linked, so the image does not shift).
 *
 * Per sample the gain needed to keep the louder channel under [ceiling] is computed; a sliding
 * minimum over [lookahead] samples followed by a moving average of the same length turns it into a
 * smooth gain that has already come down by the time the peak leaves the [lookahead]−1-sample delay
 * line — so the output never exceeds [ceiling], with no hard clipping. Gain recovers at [releaseMs].
 * Below the ceiling the signal passes untouched (just delayed). Allocation-free after construction.
 */
internal class OGSynthLimiter(sampleRate: Int, val ceiling: Float = 0.97f, lookaheadMs: Float = 1.5f, releaseMs: Float = 80f) {

    val lookahead: Int = (lookaheadMs * sampleRate / 1000f).toInt().coerceAtLeast(1)
    private val releaseStep = 1.0 / (releaseMs * sampleRate / 1000.0)

    // Delay line (stereo) of lookahead − 1 samples.
    private val delayLen = lookahead - 1
    private val delayL = FloatArray(delayLen.coerceAtLeast(1))
    private val delayR = FloatArray(delayLen.coerceAtLeast(1))
    private var delayPos = 0

    // Sliding-minimum monotonic deque over the last `lookahead` required gains.
    private val dqVal = DoubleArray(lookahead)
    private val dqIdx = LongArray(lookahead)
    private var dqHead = 0
    private var dqSize = 0
    private var n = 0L

    // Released minimum, then a box average of `lookahead` of it.
    private var held = 1.0
    private val box = DoubleArray(lookahead) { 1.0 }
    private var boxPos = 0
    private var boxSum = lookahead.toDouble()

    /** Limit interleaved stereo [buf] (`2 * frames` floats) in place. */
    fun process(buf: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            val l = buf[2 * i]
            val r = buf[2 * i + 1]
            val peak = maxOf(abs(l), abs(r)).toDouble()
            val need = if (peak > ceiling) ceiling / peak else 1.0

            // Push `need` into the sliding-min deque (drop larger tail entries, expire the head).
            while (dqSize > 0 && dqVal[(dqHead + dqSize - 1) % lookahead] >= need) dqSize--
            val tail = (dqHead + dqSize) % lookahead
            dqVal[tail] = need; dqIdx[tail] = n; dqSize++
            if (dqIdx[dqHead] <= n - lookahead) { dqHead = (dqHead + 1) % lookahead; dqSize-- }
            val windowMin = dqVal[dqHead]

            held = minOf(windowMin, held + releaseStep)
            boxSum += held - box[boxPos]
            box[boxPos] = held
            boxPos = (boxPos + 1) % lookahead
            val gain = (boxSum / lookahead).coerceAtMost(1.0).toFloat()

            val outL: Float
            val outR: Float
            if (delayLen == 0) { outL = l; outR = r } else {
                outL = delayL[delayPos]; outR = delayR[delayPos]
                delayL[delayPos] = l; delayR[delayPos] = r
                delayPos = (delayPos + 1) % delayLen
            }
            // The box sum drifts by float error only; clamp keeps the guarantee exact.
            buf[2 * i] = (outL * gain).coerceIn(-ceiling, ceiling)
            buf[2 * i + 1] = (outR * gain).coerceIn(-ceiling, ceiling)
            n++
        }
    }
}

/**
 * A shared stereo room reverb — Schroeder/Moorer topology as tuned in Jezar's public-domain
 * *Freeverb*: per channel, 8 damped feedback combs in parallel then 4 series all-passes, with the
 * right channel's delays offset for stereo width. Delay lengths are the 44.1 kHz originals scaled to
 * the engine rate. [size] (`0..1`) sets the tail length, [damping] (`0..1`) how fast highs die.
 * Allocation-free after construction.
 */
internal class OGSynthReverb(sampleRate: Int) {

    private val scale = sampleRate / 44100.0
    private fun len(n: Int) = (n * scale).toInt().coerceAtLeast(1)

    private val combL = COMB.map { Comb(len(it)) }.toTypedArray()
    private val combR = COMB.map { Comb(len(it + SPREAD)) }.toTypedArray()
    private val apL = ALLPASS.map { AllPass(len(it)) }.toTypedArray()
    private val apR = ALLPASS.map { AllPass(len(it + SPREAD)) }.toTypedArray()

    var size: Float = 0.6f
    var damping: Float = 0.4f

    /** Add the reverb of mono [send] (`frames` samples) into interleaved stereo [out]. */
    fun process(send: FloatArray, out: FloatArray, frames: Int) {
        val feedback = (0.7f + 0.28f * size.coerceIn(0f, 1f))
        val damp = 0.4f * damping.coerceIn(0f, 1f)
        for (i in 0 until frames) {
            val input = send[i] * FIXED_GAIN
            var l = 0f
            var r = 0f
            for (c in combL) l += c.tick(input, feedback, damp)
            for (c in combR) r += c.tick(input, feedback, damp)
            for (a in apL) l = a.tick(l)
            for (a in apR) r = a.tick(r)
            out[2 * i] += l * WET
            out[2 * i + 1] += r * WET
        }
    }

    /** Silence the tail: zero every delay line. */
    fun clear() {
        combL.forEach { it.clear() }; combR.forEach { it.clear() }
        apL.forEach { it.clear() }; apR.forEach { it.clear() }
    }

    /**
     * `true` when the tail has died away: every value held in the room (all delay lines and the comb
     * damping memories) is below [SILENCE]. With no more input it can then only keep fading, and what
     * it still has to give stays below about −100 dBFS, so [clear]ing it changes nothing audible.
     * Reads every delay line (a few thousand floats), so callers poll it, not run it per sample.
     */
    fun isDecayed(): Boolean =
        combL.all { it.isBelow(SILENCE) } && combR.all { it.isBelow(SILENCE) } &&
            apL.all { it.isBelow(SILENCE) } && apR.all { it.isBelow(SILENCE) }

    private class Comb(n: Int) {
        private val buf = FloatArray(n)
        private var pos = 0
        private var store = 0f
        fun clear() { buf.fill(0f); store = 0f }
        fun isBelow(level: Float) = abs(store) < level && buf.all { abs(it) < level }
        fun tick(input: Float, feedback: Float, damp: Float): Float {
            val y = buf[pos]
            store = y * (1f - damp) + store * damp
            buf[pos] = input + store * feedback
            pos = if (pos + 1 == buf.size) 0 else pos + 1
            return y
        }
    }

    private class AllPass(n: Int) {
        private val buf = FloatArray(n)
        private var pos = 0
        fun clear() = buf.fill(0f)
        fun isBelow(level: Float) = buf.all { abs(it) < level }
        fun tick(input: Float): Float {
            val b = buf[pos]
            buf[pos] = input + b * 0.5f
            pos = if (pos + 1 == buf.size) 0 else pos + 1
            return b - input
        }
    }

    private companion object {
        val COMB = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        val ALLPASS = intArrayOf(556, 441, 341, 225)
        const val SPREAD = 23
        const val FIXED_GAIN = 0.015f
        const val WET = 3f
        /** Level below which a value held in the room counts as gone (see [isDecayed]). */
        const val SILENCE = 1e-7f
    }
}
