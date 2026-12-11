package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlinx.serialization.Serializable

/**
 * A multi-layer synthesized sound event — the building block for complex anime / cartoon audio FX.
 * Each [layer] is an independent [OGSynthSpec] rendered simultaneously and mixed to a single output.
 *
 * ```kotlin
 * // Play via OGSynthPlayer
 * val player = OGSynthPlayer.create()
 * player.playScene(OGSynths.scene("explosion")!!)
 *
 * // Drive the audio-reactive pipeline — no hardware
 * val source: OGAudioSource = OGSynthScene.Player(OGSynths.scene("rain")!!)
 * val bands = rememberOGAudioReactive(source = source)
 * ```
 *
 * Layers are mixed by summing their outputs and clamping to [-1, 1]. Amplitude of each layer's
 * [OGSynthSpec] acts as its per-layer volume; keep individual amplitudes below 1/N for N loud
 * layers to avoid clipping.
 *
 * @property layers the specs to mix; a single-element scene behaves like a plain [OGSynthSpec].
 */
@Serializable
data class OGSynthScene(
    val name: String? = null,
    val layers: List<OGSynthSpec> = emptyList(),
) {
    /**
     * [OGAudioSource] backed by an [OGSynthScene] — mixes all layers on every [read] call.
     * Advances until the longest finite layer is done; infinite layers run forever.
     */
    class Player(val scene: OGSynthScene) : OGAudioSource {

        private val engines: List<OGSynth> = scene.layers.map { OGSynth(it) }
        private val temp = FloatArray(4096)

        /** `true` once every finite layer has exhausted its samples (never true when any layer is infinite). */
        val isDone: Boolean get() = engines.all { it.isDone }

        fun reset() = engines.forEach { it.reset() }

        override fun read(out: FloatArray): Int {
            out.fill(0f)
            var maxWritten = 0
            val buf = if (temp.size >= out.size) temp else FloatArray(out.size)
            for (engine in engines) {
                buf.fill(0f, 0, out.size)
                val n = engine.read(buf)
                for (i in 0 until n) out[i] = (out[i] + buf[i]).coerceIn(-1f, 1f)
                if (n > maxWritten) maxWritten = n
            }
            return maxWritten
        }
    }
}
