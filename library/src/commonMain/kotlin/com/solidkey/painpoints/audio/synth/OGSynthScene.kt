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
 * Layers are mixed by summing their outputs. [render] soft-limits the finished mix once (smooth
 * above ±0.8, never past ±1); played through [OGSynthPlayer], the master limiter does it instead. Each layer starts after its [OGSynthSpec.delayMs], and NOISE layers get independent
 * noise (the layer index salts [OGSynthSpec.noiseSeed]). All layers must
 * share one [OGSynthSpec.sampleRate] ([Player] rejects a mix). Amplitude of each layer's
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
    /** Sample rate shared by every layer (`44100` for an empty scene). */
    val sampleRate: Int get() = layers.firstOrNull()?.sampleRate ?: 44100

    /** End in ms (delay + duration) of the latest finite layer, or `null` when every layer is infinite (or none exist). */
    val finiteDurationMs: Float? get() =
        layers.filter { it.durationMs > 0f }.maxOfOrNull { it.delayMs.coerceAtLeast(0f) + it.durationMs }

    /** Throws [IllegalArgumentException] if the layers do not share one sample rate. */
    fun requireValid() {
        require(layers.all { it.sampleRate == sampleRate }) {
            "all layers must share one sampleRate, got ${layers.map { it.sampleRate }.distinct()}"
        }
    }

    /**
     * Render a one-shot of the scene, [finiteDurationMs] long, soft-limited once. Infinite
     * (looping) layers are released so they fade out exactly at the end instead of being cut.
     * Empty when every layer is infinite — stream those through [Player] and call [Player.noteOff].
     */
    fun render(): FloatArray {
        requireValid()
        val durationMs = finiteDurationMs ?: return FloatArray(0)
        val total = (durationMs * sampleRate / 1000f).toInt()
        val mix = FloatArray(total)
        val layerBuf = FloatArray(total)
        layers.forEachIndexed { index, layer ->
            layerBuf.fill(0f)
            val engine = OGSynth(layer, seedSalt = index)
            if (layer.durationMs > 0f) {
                engine.read(layerBuf)
            } else {
                val releaseStart = (total - (layer.releaseMs * sampleRate / 1000f).toInt()).coerceAtLeast(0)
                engine.read(layerBuf, 0, releaseStart)
                engine.noteOff()
                engine.read(layerBuf, releaseStart, total - releaseStart)
            }
            for (i in 0 until total) mix[i] += layerBuf[i]
        }
        for (i in mix.indices) mix[i] = ogSoftClip(mix[i])
        return mix
    }

    /**
     * [OGAudioSource] backed by an [OGSynthScene] — mixes all layers on every [read] call.
     * Advances until the longest finite layer is done; infinite layers run forever.
     */
    class Player(val scene: OGSynthScene) : OGAudioSource, OGReleasable {

        init { scene.requireValid() }

        private val engines: List<OGSynth> = scene.layers.mapIndexed { index, layer -> OGSynth(layer, seedSalt = index) }
        private val mixer = OGSynthMixer(engines)

        /** `true` once every finite layer has exhausted its samples (never true while an infinite layer runs). */
        val isDone: Boolean get() = engines.all { it.isDone }

        fun reset() = engines.forEach { it.reset() }

        /** Release every layer from its current level (the way to end infinite layers cleanly). */
        override fun noteOff() = engines.forEach { it.noteOff() }

        override fun read(out: FloatArray): Int = mixer.read(out)

        /** Advance by [frames] as [read] would, without synthesizing ([OGSynth.skip]). */
        internal fun skip(frames: Int): Int = mixer.skip(frames)
    }
}
