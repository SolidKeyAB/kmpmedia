package com.solidkey.painpoints.stage

import kotlinx.serialization.Serializable

/**
 * A **sound / haptic cue** on an [OGStage] timeline: when the live player's clock passes [atMs] it
 * plays the named synth sound and/or a haptic tap, so a movie's lightning strike, quake jolt or
 * splash *sounds* and *feels* like it lands.
 *
 * [sound] names a built-in synth sound from [com.solidkey.painpoints.audio.synth.OGSynths] — a scene
 * (`"thunder"`, `"quake"`, `"flood"`, `"explosion"`…), a single preset (`"ding"`, `"whoosh"`…) or a
 * song — looked up in that order. Unknown names are ignored. Cues are live-player only: the
 * GIF/MP4 exporters render pictures, not sound.
 *
 * @property atMs stage time the cue fires at, `0 until durationMs`.
 * @property volume linear gain `0..2`.
 * @property pan stereo position `-1` (left) .. `1` (right).
 * @property reverb shared-reverb send `0..1`.
 * @property haptic also fire a haptic tap on devices that have one.
 */
@Serializable
data class OGStageCue(
    val atMs: Long,
    val sound: String? = null,
    val volume: Float = 1f,
    val pan: Float = 0f,
    val reverb: Float = 0f,
    val haptic: Boolean = false,
)

/**
 * Call [action] for every cue the clock passes when it moves from [fromMs] by [deltaMs]: cues with
 * `fromMs <= atMs < fromMs + deltaMs`, and — when [loop] and the step crosses the end — also those
 * from the start of the next pass. Allocation-free, so it can run every frame.
 */
internal inline fun OGStage.forEachCuePassed(fromMs: Long, deltaMs: Long, loop: Boolean, action: (OGStageCue) -> Unit) {
    if (cues.isEmpty() || deltaMs <= 0L) return
    val duration = durationMs.coerceAtLeast(1L)
    val to = fromMs + deltaMs
    for (i in cues.indices) {
        val c = cues[i]
        if (c.atMs >= fromMs && c.atMs < minOf(to, duration)) action(c)
    }
    if (loop && to > duration) {
        val wrappedTo = minOf(to - duration, duration)
        for (i in cues.indices) {
            val c = cues[i]
            if (c.atMs >= 0L && c.atMs < wrappedTo) action(c)
        }
    }
}
