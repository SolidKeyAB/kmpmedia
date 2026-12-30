@file:OptIn(ExperimentalAtomicApi::class)

package com.solidkey.painpoints.audio.synth

import com.solidkey.painpoints.audio.reactive.OGAudioSource
import kotlin.math.abs
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * A source that can be asked to finish gracefully — release from its current level instead of
 * stopping dead. Implemented by [OGSynth], [OGSynthScene.Player] and [OGSynthSong.Player].
 */
interface OGReleasable {
    /** Begin the release phase; the source then runs out on its own. */
    fun noteOff()
}

/**
 * Handle to one sound playing in an [OGSynthPlayer]. Safe to call from any thread: requests are
 * picked up by the audio thread on its next block.
 *
 * [volume] and [pan] can be changed while the sound plays (e.g. pan following a moving sprite, or a
 * fade); the audio thread ramps to the new value over one block so the change does not click.
 */
class OGSynthVoice internal constructor(
    internal val source: OGAudioSource,
    volume: Float = 1f,
    pan: Float = 0f,
    /** The mix bus this voice plays on. */
    val bus: OGSynthBus = OGSynthBus.SFX,
    reverb: Float = 0f,
) {

    private val state = AtomicInt(PLAYING)

    /** Linear gain `0..2` (`1` = as authored). */
    @Volatile
    var volume: Float = volume.coerceIn(0f, 2f)
        set(value) { field = value.coerceIn(0f, 2f) }

    /**
     * Stereo position `-1` (left) .. `0` (centre) .. `1` (right). Balance law: the centre plays the
     * sound unchanged in both channels; moving off-centre attenuates the far channel only. For an
     * [OGStereoSource] (a song with panned tracks) this is a master balance on top of the source's own
     * placement: `pan = 1` silences the left channel, including a hard-left track.
     */
    @Volatile
    var pan: Float = pan.coerceIn(-1f, 1f)
        set(value) { field = value.coerceIn(-1f, 1f) }

    /** How much of this voice is sent to the player's shared reverb, `0..1` (`0` = dry). */
    @Volatile
    var reverb: Float = reverb.coerceIn(0f, 1f)
        set(value) { field = value.coerceIn(0f, 1f) }

    /** `true` until the sound has run out or been stopped. */
    val isPlaying: Boolean get() = state.load() != FINISHED

    /** Stop now, with a few-millisecond fade so it does not click. */
    fun stop() { state.compareAndSet(PLAYING, STOP_REQUESTED); state.compareAndSet(RELEASE_REQUESTED, STOP_REQUESTED) }

    /**
     * Let the sound finish naturally: an [OGReleasable] source fades out over its own release time
     * (the way to end a looping sound); any other source stops as with [stop].
     */
    fun release() {
        if (source is OGReleasable) state.compareAndSet(PLAYING, RELEASE_REQUESTED) else stop()
    }

    // ── audio-thread side ────────────────────────────────────────────────────

    private var releaseApplied = false
    private var fadeRemaining = -1   // < 0 = not fading
    private var gainL = ogLeftGain(this.volume, this.pan)
    private var gainR = ogRightGain(this.volume, this.pan)
    private var sendGain = this.volume * this.reverb

    /**
     * Add this voice's next `scratch.size` frames into the interleaved stereo [mix]
     * (`2 * scratch.size` floats) and its reverb send into mono [send], ramping the gains to the
     * current [volume]/[pan]/[reverb]. Returns `false` once the voice is finished and should be dropped.
     *
     * A mono [source] is read into [scratch] and placed by this voice's [pan]. An [OGStereoSource] is
     * read already placed (its parts carry their own pan) into [stereoScratch] (`2 * scratch.size`),
     * with its pre-pan mono sum in [scratch]; the voice's [pan] then acts as a master balance on top.
     * Either way the reverb send is fed from the pre-pan mono signal in [scratch].
     *
     * When nothing this voice makes can be heard for the whole block — no reverb send, and either its
     * own gains are `0` or [busSilent] says the engine discards its bus — the source is only advanced
     * ([ogSkip]), not synthesized: it would add nothing but zeros. Its timing (notes, envelope, end)
     * keeps running, so it comes back in place, under the usual one-block gain ramp from silence.
     */
    internal fun mixInto(
        mix: FloatArray,
        send: FloatArray,
        scratch: FloatArray,
        stereoScratch: FloatArray,
        busSilent: Boolean = false,
    ): Boolean {
        when (state.load()) {
            FINISHED -> return false
            RELEASE_REQUESTED -> if (!releaseApplied) { (source as OGReleasable).noteOff(); releaseApplied = true }
            STOP_REQUESTED -> if (fadeRemaining < 0) fadeRemaining = DECLICK_SAMPLES
        }
        val frames = scratch.size
        val v = volume
        val p = pan
        val targetL = ogLeftGain(v, p)
        val targetR = ogRightGain(v, p)
        val targetSend = v * reverb
        val silent = sendGain == 0f && targetSend == 0f &&
            (busSilent || (gainL == 0f && gainR == 0f && targetL == 0f && targetR == 0f))
        val n: Int
        if (silent) {
            n = ogSkip(source, scratch)
            if (fadeRemaining > 0) fadeRemaining = maxOf(0, fadeRemaining - n)
        } else {
            val stereo = source is OGStereoSource
            if (stereo) {
                n = (source as OGStereoSource).readStereo(stereoScratch, scratch)
            } else {
                scratch.fill(0f)
                n = source.read(scratch)
            }
            val stepL = (targetL - gainL) / frames
            val stepR = (targetR - gainR) / frames
            val stepSend = (targetSend - sendGain) / frames
            var gl = gainL
            var gr = gainR
            var gs = sendGain
            for (i in 0 until n) {
                var m = scratch[i]
                var sL = if (stereo) stereoScratch[2 * i] else m
                var sR = if (stereo) stereoScratch[2 * i + 1] else m
                if (fadeRemaining >= 0) {
                    val f = fadeRemaining.toFloat() / DECLICK_SAMPLES
                    m *= f; sL *= f; sR *= f
                    if (fadeRemaining > 0) fadeRemaining--
                }
                gl += stepL
                gr += stepR
                gs += stepSend
                mix[2 * i] += sL * gl
                mix[2 * i + 1] += sR * gr
                if (gs != 0f) send[i] += m * gs
            }
        }
        gainL = targetL
        gainR = targetR
        sendGain = targetSend
        val done = n < frames || fadeRemaining == 0
        if (done) state.store(FINISHED)
        return !done
    }

    internal fun finish() = state.store(FINISHED)

    private companion object {
        const val PLAYING = 0
        const val RELEASE_REQUESTED = 1
        const val STOP_REQUESTED = 2
        const val FINISHED = 3
        const val DECLICK_SAMPLES = 256   // ≈ 6 ms at 44.1 kHz
    }
}

/**
 * Polyphonic streaming **stereo** mixer behind [OGSynthPlayer]. The platform output pulls interleaved
 * blocks with [render] on its audio thread; any thread may [start] voices. Every voice is synthesized
 * block by block as it plays — nothing is pre-rendered, so infinite sounds work and
 * [OGSynthPlayer.play] returns at once.
 *
 * Signal flow per block: voices → their [OGSynthBus] (SFX or MUSIC) + a shared reverb send;
 * `SFX·sfxVolume + MUSIC·musicVolume·duck + reverb` → `masterVolume` → one look-ahead
 * [OGSynthLimiter] (the only limiting stage, so a dense moment is turned down, not distorted).
 * The MUSIC bus is ducked under loud SFX by [ducking]. Volume changes ramp over one block.
 *
 * The audio thread allocates nothing: voices are synthesized in fixed [BLOCK_FRAMES] blocks into
 * preallocated buffers (a carry buffer serves whatever block size the platform asks for), and
 * finished voices are pruned on the caller's thread in [start] / [stopAll].
 *
 * All voices must run at [sampleRate]. When more than [maxVoices] sound at once, the oldest is stopped.
 */
class OGSynthEngine(val sampleRate: Int = 44100, val maxVoices: Int = 32) {

    private val voices = AtomicReference<List<OGSynthVoice>>(emptyList())
    private val scratch = FloatArray(BLOCK_FRAMES)
    private val stereoScratch = FloatArray(BLOCK_FRAMES * 2)
    private val sfx = FloatArray(BLOCK_FRAMES * 2)
    private val music = FloatArray(BLOCK_FRAMES * 2)
    private val send = FloatArray(BLOCK_FRAMES)
    private val block = FloatArray(BLOCK_FRAMES * 2)
    private var blockPos = BLOCK_FRAMES   // frames of [block] already handed out
    private val reverbUnit = OGSynthReverb(sampleRate)
    private val limiter = OGSynthLimiter(sampleRate)
    private var reverbRunning = false    // fed since it was last cleared, and not yet decayed to silence
    private var blocksSinceSend = 0
    private var drainFrames = 0         // limiter look-ahead still to flush after the last voice

    /** Overall output gain `0..2`. */
    @Volatile var masterVolume: Float = 1f
    /** SFX bus gain `0..2`. */
    @Volatile var sfxVolume: Float = 1f
    /** MUSIC bus gain `0..2`. */
    @Volatile var musicVolume: Float = 1f
    /** How far loud SFX push the MUSIC bus down, `0` (off) .. `1` (to silence). */
    @Volatile var ducking: Float = 0f
    /** Shared reverb room size `0..1` (tail length). */
    @Volatile var reverbSize: Float = 0.6f
    /** Shared reverb high-frequency damping `0..1`. */
    @Volatile var reverbDamping: Float = 0.4f

    private var gMaster = 1f
    private var gSfx = 1f
    private var gMusic = 1f
    private var sfxEnv = 0f
    private val envRelease = kotlin.math.exp(-BLOCK_FRAMES / (0.25f * sampleRate))

    /** Samples the master limiter delays the output by (its look-ahead). */
    val latencyFrames: Int get() = limiter.lookahead - 1

    /** Number of voices currently sounding (including ones fading out). */
    val activeVoices: Int get() = voices.load().count { it.isPlaying }

    /**
     * Nothing left to hear: no voice is sounding, the reverb tail has decayed below audibility
     * ([OGSynthReverb.isDecayed]) and the limiter's look-ahead has flushed. Outputs go quiet on this,
     * not on [activeVoices], so a sound's reverb tail and its last few samples are not cut off. Audio thread.
     */
    internal val isIdle: Boolean get() = !reverbRunning && drainFrames <= 0 && activeVoices == 0

    /**
     * Add [source] (generated at [sourceRate] Hz) as a new voice on [bus] at [volume], [pan] and
     * [reverb] send, and return its handle. Also prunes voices that have finished.
     */
    fun start(
        source: OGAudioSource,
        sourceRate: Int,
        volume: Float = 1f,
        pan: Float = 0f,
        bus: OGSynthBus = OGSynthBus.SFX,
        reverb: Float = 0f,
    ): OGSynthVoice {
        require(sourceRate == sampleRate) {
            "sound is at $sourceRate Hz but this player runs at $sampleRate Hz — author it at $sampleRate Hz"
        }
        val voice = OGSynthVoice(source, volume, pan, bus, reverb)
        while (true) {
            val current = voices.load()
            val playing = current.filter { it.isPlaying }
            playing.take((playing.size - maxVoices + 1).coerceAtLeast(0)).forEach { it.stop() }
            if (voices.compareAndSet(current, playing + voice)) return voice
        }
    }

    /** Stop every voice (with the short de-click fade). */
    fun stopAll() {
        voices.load().forEach { it.stop() }
        prune()
    }

    /**
     * Fill `out[0 until 2 * frames]` with the next [frames] of the mix as **interleaved stereo**
     * (`L, R, L, R, …`), audio thread only.
     */
    fun render(out: FloatArray, frames: Int = out.size / 2) {
        var f = 0
        while (f < frames) {
            if (blockPos == BLOCK_FRAMES) { renderBlock(); blockPos = 0 }
            val n = minOf(frames - f, BLOCK_FRAMES - blockPos)
            block.copyInto(out, 2 * f, 2 * blockPos, 2 * (blockPos + n))
            f += n
            blockPos += n
        }
    }

    private fun renderBlock() {
        sfx.fill(0f); music.fill(0f); send.fill(0f)
        val duckAmount = ducking.coerceIn(0f, 1f)
        val tSfx = sfxVolume.coerceIn(0f, 2f)
        val musicFader = musicVolume.coerceIn(0f, 2f)
        // A bus whose fader is at 0 for the whole block is discarded, so its voices need not be
        // synthesized. The SFX bus also drives the ducker (pre-fader), so it only counts while ducking
        // is off. Sends are pre-bus: a voice with a reverb send still plays into the reverb (mixInto).
        val sfxSilent = tSfx == 0f && gSfx == 0f && duckAmount == 0f
        val musicSilent = musicFader == 0f && gMusic == 0f
        val current = voices.load()
        var anyVoice = false
        for (k in current.indices) {   // index loop: no iterator allocation on the audio thread
            val voice = current[k]
            if (voice.isPlaying) anyVoice = true
            val onMusic = voice.bus == OGSynthBus.MUSIC
            voice.mixInto(if (onMusic) music else sfx, send, scratch, stereoScratch, if (onMusic) musicSilent else sfxSilent)
        }
        drainFrames = if (anyVoice) limiter.lookahead else drainFrames - BLOCK_FRAMES

        // Duck: a peak follower on the SFX bus (instant attack, ~250 ms release) pulls MUSIC down.
        var peak = 0f
        for (x in sfx) { val a = abs(x); if (a > peak) peak = a }
        sfxEnv = if (peak > sfxEnv) peak else sfxEnv * envRelease
        val duck = 1f - duckAmount * (sfxEnv / DUCK_FULL_AT).coerceAtMost(1f)

        val tMaster = masterVolume.coerceIn(0f, 2f)
        val tMusic = musicFader * duck
        val n = BLOCK_FRAMES.toFloat()
        val dMaster = (tMaster - gMaster) / n
        val dSfx = (tSfx - gSfx) / n
        val dMusic = (tMusic - gMusic) / n

        var sendEnergy = false
        for (x in send) if (x != 0f) { sendEnergy = true; break }
        if (sendEnergy) { reverbRunning = true; blocksSinceSend = 0 }
        block.fill(0f)
        if (reverbRunning) {
            // Pre-bus send: the reverb follows the master volume but not the per-bus faders.
            reverbUnit.size = reverbSize
            reverbUnit.damping = reverbDamping
            reverbUnit.process(send, block, BLOCK_FRAMES)
            // Tail: once the sends stop, run until the room has decayed below audibility, then drop
            // what is left in the delay lines so it can't resurface under the next sound.
            if (!sendEnergy && ++blocksSinceSend % DECAY_CHECK_BLOCKS == 0 && reverbUnit.isDecayed()) {
                reverbUnit.clear()
                reverbRunning = false
            }
        }

        for (i in 0 until BLOCK_FRAMES) {
            gMaster += dMaster; gSfx += dSfx; gMusic += dMusic
            val l = 2 * i
            val r = l + 1
            block[l] = (block[l] + sfx[l] * gSfx + music[l] * gMusic) * gMaster
            block[r] = (block[r] + sfx[r] * gSfx + music[r] * gMusic) * gMaster
        }
        gMaster = tMaster; gSfx = tSfx; gMusic = tMusic
        limiter.process(block, BLOCK_FRAMES)
    }

    private fun prune() {
        while (true) {
            val now = voices.load()
            if (now.all { it.isPlaying } || voices.compareAndSet(now, now.filter { it.isPlaying })) return
        }
    }

    /** Drop every voice immediately (used when the output shuts down). */
    internal fun clear() {
        voices.exchange(emptyList()).forEach { it.finish() }
    }

    companion object {
        /** Frames synthesized per internal block (≈ 5.8 ms at 44.1 kHz). */
        const val BLOCK_FRAMES = 256
        /** SFX peak level at which [ducking] takes full effect. */
        private const val DUCK_FULL_AT = 0.5f
        /** How often (in blocks, ≈ 46 ms) a ringing-out reverb is checked for having decayed. */
        private const val DECAY_CHECK_BLOCKS = 8
    }
}
