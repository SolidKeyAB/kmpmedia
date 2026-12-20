package com.solidkey.painpoints.audio.playing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.solidkey.painpoints.source.OGSource

/**
 * Web: the file is fetched and decoded once into a Web Audio `AudioBuffer`; each clip plays as an
 * `AudioBufferSourceNode` over its window (sample-accurate start and end) through one gain node.
 * Only [OGSource.Url] can be loaded. Clips played before decoding finishes report through `onError`.
 * Browsers start sound only after a user gesture.
 */
actual class OGAudioSprite {
    private var handle: JsAny? = null
    private var voiceClip: Array<String?> = emptyArray()
    private var rotor = OGVoiceRotor(1)
    private var clips: Map<String, OGAudioClip> = emptyMap()
    private var volume = 1f
    private var onError: ((String) -> Unit)? = null

    actual companion object {
        @Composable
        actual fun create(): OGAudioSprite = remember { OGAudioSprite() }
    }

    actual fun load(
        source: OGSource,
        clips: List<OGAudioClip>,
        config: OGAudioSpriteConfig,
        onError: ((String) -> Unit)?
    ) {
        release()
        val url = (source as? OGSource.Url)?.url ?: run {
            onError?.invoke("OGAudioSprite on web plays URL sources only (got $source)")
            return
        }
        this.onError = onError
        this.clips = clips.associateBy { it.id }
        this.volume = config.volume.coerceIn(0f, 1f)
        val voiceCount = config.voices.coerceAtLeast(1)
        rotor = OGVoiceRotor(voiceCount)
        voiceClip = arrayOfNulls(voiceCount)
        handle = ogSpriteLoad(url, volume.toDouble()) { message -> this.onError?.invoke(message) }
    }

    actual fun play(clipId: String) {
        val clip = clips[clipId] ?: run {
            onError?.invoke("Unknown clip id: $clipId")
            return
        }
        val h = handle ?: run {
            onError?.invoke("No audio loaded")
            return
        }
        val index = rotor.next()
        val duration = if (clip.playsToEnd) -1.0 else clip.durationMs / 1000.0
        if (ogSpritePlay(h, index, clip.startMs / 1000.0, duration)) voiceClip[index] = clipId
        else onError?.invoke("Audio not decoded yet")
    }

    actual fun stop(clipId: String) {
        val h = handle ?: return
        voiceClip.forEachIndexed { index, id ->
            if (id == clipId) {
                ogSpriteStopVoice(h, index)
                voiceClip[index] = null
            }
        }
    }

    actual fun stopAll() {
        val h = handle ?: return
        voiceClip.indices.forEach { ogSpriteStopVoice(h, it); voiceClip[it] = null }
    }

    actual fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
        handle?.let { ogSpriteSetVolume(it, this.volume.toDouble()) }
    }

    actual fun release() {
        handle?.let { ogSpriteRelease(it) }
        handle = null
        voiceClip = emptyArray()
        clips = emptyMap()
        onError = null
    }

    actual val clipIds: Set<String> get() = clips.keys
}

/** One AudioContext for every sprite on the page (browsers cap how many may exist). */
@JsFun("""
(url, volume, onError) => {
    const AC = window.AudioContext || window.webkitAudioContext;
    const ctx = window.__ogSpriteCtx || (window.__ogSpriteCtx = new AC());
    const gain = ctx.createGain();
    gain.gain.value = volume;
    gain.connect(ctx.destination);
    const h = { ctx: ctx, gain: gain, buffer: null, voices: [], released: false };
    fetch(url)
        .then((r) => { if (!r.ok) throw new Error('HTTP ' + r.status + ' for ' + url); return r.arrayBuffer(); })
        .then((b) => ctx.decodeAudioData(b))
        .then((buf) => { h.buffer = buf; })
        .catch((e) => { if (!h.released) onError('Failed to load audio: ' + String(e && e.message || e)); });
    return h;
}
""")
private external fun ogSpriteLoad(url: String, volume: Double, onError: (String) -> Unit): JsAny

@JsFun("""
(h, i, start, duration) => {
    if (!h.buffer) return false;
    if (h.ctx.state !== 'running') h.ctx.resume().catch(() => {});
    const old = h.voices[i];
    if (old) { try { old.stop(); } catch (e) {} }
    const src = h.ctx.createBufferSource();
    src.buffer = h.buffer;
    src.connect(h.gain);
    if (duration < 0) src.start(0, start); else src.start(0, start, duration);
    h.voices[i] = src;
    return true;
}
""")
private external fun ogSpritePlay(h: JsAny, voice: Int, startSec: Double, durationSec: Double): Boolean

@JsFun("(h, i) => { const v = h.voices[i]; if (v) { try { v.stop(); } catch (e) {} h.voices[i] = null; } }")
private external fun ogSpriteStopVoice(h: JsAny, voice: Int)

@JsFun("(h, v) => { h.gain.gain.value = v; }")
private external fun ogSpriteSetVolume(h: JsAny, v: Double)

@JsFun("(h) => { h.released = true; h.voices.forEach((v) => { if (v) { try { v.stop(); } catch (e) {} } }); h.voices = []; h.gain.disconnect(); }")
private external fun ogSpriteRelease(h: JsAny)
