package com.solidkey.painpoints.audio.synth

/**
 * Web Audio output. Kotlin/Wasm cannot run inside the audio thread, so the engine renders on the
 * page's main thread and streams interleaved stereo blocks to a tiny `AudioWorkletProcessor` that
 * plays them from a queue. A timer keeps [LEAD_SEC] of audio queued ahead of the context clock and
 * stops itself after [IDLE_SEC] with nothing playing; [wake] restarts it.
 *
 * Browsers only let an `AudioContext` start from a user gesture: the first [wake] inside a tap/click
 * handler starts sound; voices started before that wait until the context is resumed.
 */
internal actual class OGSynthOutput actual constructor(private val engine: OGSynthEngine) {

    private var handle: JsAny? = null
    private var timer = -1
    private var framesQueued = 0.0      // total frames posted since the context started
    private var idleBlocks = 0
    private val block = FloatArray(BLOCK_FRAMES * 2)
    private var paused = false

    actual fun wake(): Boolean {
        if (paused) return true   // the voice waits; resume() restarts the pump
        val h = handle ?: runCatching { ogWebAudioCreate(engine.sampleRate) }.getOrNull()?.also { handle = it } ?: return false
        ogWebAudioResume(h)
        idleBlocks = 0
        if (timer < 0) {
            // Restarting after idle: the queue has drained, so re-sync to the context clock.
            framesQueued = ogWebAudioTime(h) * engine.sampleRate
            timer = ogWebAudioStartTimer(PUMP_MS) { pump() }
        }
        return true
    }

    actual fun pause() {
        paused = true
        stopPump()
        handle?.let { ogWebAudioSuspend(it) }
    }

    actual fun resume() {
        paused = false
        if (handle != null) wake()
    }

    private fun stopPump() {
        if (timer >= 0) ogWebAudioStopTimer(timer)
        timer = -1
    }

    actual fun close() {
        stopPump()
        handle?.let { ogWebAudioClose(it) }
        handle = null
    }

    private fun pump() {
        val h = handle ?: return
        if (!ogWebAudioReady(h)) return
        val rate = engine.sampleRate.toDouble()
        while (framesQueued / rate - ogWebAudioTime(h) < LEAD_SEC) {
            engine.render(block, BLOCK_FRAMES)
            val buf = ogWebAudioNewBuffer(block.size)
            for (i in block.indices) ogWebAudioSet(buf, i, block[i])
            ogWebAudioPost(h, buf)
            framesQueued += BLOCK_FRAMES
        }
        if (engine.isIdle) {
            if (++idleBlocks * PUMP_MS >= IDLE_SEC * 1000) stopPump()
        } else idleBlocks = 0
    }

    private companion object {
        const val BLOCK_FRAMES = 512
        const val LEAD_SEC = 0.12
        const val PUMP_MS = 20
        const val IDLE_SEC = 2
    }
}

/** 44.1 kHz; the browser resamples to the device rate. */
internal actual fun ogDefaultOutputSampleRate(): Int = 44_100

// ── Web Audio glue ───────────────────────────────────────────────────────────────────────────────

/**
 * Create an AudioContext at [rate] plus an AudioWorklet node that plays posted interleaved stereo
 * Float32Array blocks in order (silence when the queue runs dry). The worklet module is loaded from
 * a Blob URL, so no extra asset ships. Returns a handle object.
 */
@JsFun("""
(rate) => {
    const AC = window.AudioContext || window.webkitAudioContext;
    const ctx = new AC({ sampleRate: rate });
    const code = `
class OGSynthSink extends AudioWorkletProcessor {
  constructor() { super(); this.q = []; this.off = 0; this.port.onmessage = (e) => this.q.push(e.data); }
  process(inputs, outputs) {
    const L = outputs[0][0], R = outputs[0][1] || outputs[0][0];
    let n = 0;
    while (n < L.length && this.q.length > 0) {
      const b = this.q[0];
      const take = Math.min(b.length / 2 - this.off, L.length - n);
      for (let k = 0; k < take; k++) { L[n + k] = b[2 * (this.off + k)]; R[n + k] = b[2 * (this.off + k) + 1]; }
      n += take; this.off += take;
      if (this.off * 2 >= b.length) { this.q.shift(); this.off = 0; }
    }
    for (; n < L.length; n++) { L[n] = 0; R[n] = 0; }
    return true;
  }
}
registerProcessor('og-synth-sink', OGSynthSink);`;
    const h = { ctx: ctx, node: null };
    const url = URL.createObjectURL(new Blob([code], { type: 'application/javascript' }));
    ctx.audioWorklet.addModule(url).then(() => {
        URL.revokeObjectURL(url);
        h.node = new AudioWorkletNode(ctx, 'og-synth-sink', { numberOfInputs: 0, outputChannelCount: [2] });
        h.node.connect(ctx.destination);
    });
    return h;
}
""")
private external fun ogWebAudioCreate(rate: Int): JsAny

@JsFun("(h) => h.node !== null && h.ctx.state === 'running'")
private external fun ogWebAudioReady(h: JsAny): Boolean

@JsFun("(h) => { if (h.ctx.state !== 'running') h.ctx.resume().catch(() => {}); }")
private external fun ogWebAudioResume(h: JsAny)

@JsFun("(h) => { h.ctx.suspend().catch(() => {}); }")
private external fun ogWebAudioSuspend(h: JsAny)

@JsFun("(h) => h.ctx.currentTime")
private external fun ogWebAudioTime(h: JsAny): Double

@JsFun("(n) => new Float32Array(n)")
private external fun ogWebAudioNewBuffer(n: Int): JsAny

@JsFun("(a, i, v) => { a[i] = v; }")
private external fun ogWebAudioSet(a: JsAny, i: Int, v: Float)

@JsFun("(h, a) => h.node.port.postMessage(a, [a.buffer])")
private external fun ogWebAudioPost(h: JsAny, a: JsAny)

@JsFun("(ms, cb) => setInterval(cb, ms)")
private external fun ogWebAudioStartTimer(ms: Int, cb: () -> Unit): Int

@JsFun("(id) => clearInterval(id)")
private external fun ogWebAudioStopTimer(id: Int)

@JsFun("(h) => { if (h.node) h.node.disconnect(); h.ctx.close().catch(() => {}); }")
private external fun ogWebAudioClose(h: JsAny)

