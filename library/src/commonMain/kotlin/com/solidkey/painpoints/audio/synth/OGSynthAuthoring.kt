package com.solidkey.painpoints.audio.synth

import kotlin.coroutines.cancellation.CancellationException

/**
 * The seam that turns a plain-language description into a playable [OGSynthScene] — the app side of
 * KMPMedia's **"describe → sound"** loop.
 *
 * The library owns the portable half (the [OGSynths.scenePrompt] contract and the tolerant
 * [OGSynths.decodeSceneOrNull]); an [OGSynthModel] is the pluggable other half that actually
 * produces the scene. Two ready shapes:
 *  - [OGOfflineSynthAuthor] — a deterministic, **network-free** director that picks a scene
 *    preset from keywords alone (no model, no key, no call). The honest floor: always works.
 *  - [OGSynthAuthoring.modelAuthor] — wraps your own language model (bring your own key; the
 *    network call lives in *your* app via [OGSynthModel]) so the words become a richer,
 *    model-authored sound scene.
 *
 * Mirrors [com.solidkey.painpoints.stage.OGStageAuthor]: one interface, a zero-dependency
 * default, and a place for the app to plug in the real thing — no network in the library.
 */
public fun interface OGSynthSoundAuthor {
    /** Turn [instruction] (e.g. `"a crackling fire"`) into a playable [OGSynthScene]. */
    public suspend fun author(instruction: String): OGSynthScene
}

/**
 * The raw text-completion seam an app implements **once** to wire a language model into the loop:
 * given a fully-built prompt, return the model's raw text reply. The only place a network call
 * lives, and it lives in *your* app — the library never makes one. Wrap it into an
 * [OGSynthSoundAuthor] with [OGSynthAuthoring.modelAuthor], or add graceful fallback with
 * [OGSynthAuthoring.resilient].
 */
public fun interface OGSynthModel {
    /** Send [prompt] to the model and return its raw reply (prose and fences are fine;
     *  [OGSynths.decodeSceneOrNull] strips them). */
    public suspend fun complete(prompt: String): String
}

/** An [OGSynthSongAuthor] turns a plain-language description into a playable [OGSynthSong]. */
public fun interface OGSynthSongAuthor {
    public suspend fun author(instruction: String): OGSynthSong
}

/**
 * Ties the describe→sound loop together: build the prompt, ask a model, decode the reply, and
 * fall back when no model is present or returns junk. Pure glue — all the network stays in the
 * caller's [OGSynthModel].
 *
 * Covers both [OGSynthScene] (atmosphere / FX) and [OGSynthSong] (melodic sequences).
 */
public object OGSynthAuthoring {

    /** The exact string to send a model for [instruction] (the [OGSynths.scenePrompt] contract). */
    public fun promptFor(instruction: String): String = OGSynths.scenePrompt(instruction)

    /** Turn a model's raw [reply] into a scene, or `null` if it won't decode into a non-empty, playable scene. */
    public fun fromReply(reply: String): OGSynthScene? =
        OGSynths.decodeSceneOrNull(reply)?.takeIf { it.layers.isNotEmpty() && isValid(it::requireValid) }

    /**
     * Wrap a raw text [model] into an [OGSynthSoundAuthor]: build the scene prompt from the plain
     * instruction, ask the model, tolerantly decode the reply. The network call is inside [model]
     * (your app, your key); this adds no I/O of its own. Throws [IllegalStateException] if the
     * reply does not decode into a non-empty scene — use [resilient] to fall back instead.
     */
    public fun modelAuthor(model: OGSynthModel): OGSynthSoundAuthor = OGSynthSoundAuthor { instruction ->
        fromReply(model.complete(promptFor(instruction)))
            ?: error("model reply did not decode into a playable OGSynthScene")
    }

    /**
     * The production shape: try [model] first; if it throws or returns something that won't
     * decode into a non-empty scene, fall back to [fallback] (the offline director by default)
     * so the caller *always* gets a scene. Rich when a key is present, still working when it is not.
     */
    public fun resilient(
        model: OGSynthModel,
        fallback: OGSynthSoundAuthor = OGOfflineSynthAuthor(),
    ): OGSynthSoundAuthor = OGSynthSoundAuthor { instruction ->
        orNullUnlessCancelled { fromReply(model.complete(promptFor(instruction))) }
            ?: fallback.author(instruction)
    }

    // ── Song authoring ────────────────────────────────────────────────────────

    /** The exact string to send a model for a melodic [instruction] ([OGSynths.songPrompt] contract). */
    public fun songPromptFor(instruction: String): String = OGSynths.songPrompt(instruction)

    /** Turn a model's raw [reply] into a song, or `null` if it won't decode into a non-empty, playable song. */
    public fun songFromReply(reply: String): OGSynthSong? =
        OGSynths.decodeSongOrNull(reply)?.takeIf { it.tracks.isNotEmpty() && isValid(it::requireValid) }

    /**
     * Wrap a raw text [model] into an [OGSynthSongAuthor]. Throws [IllegalStateException] if the
     * model reply does not decode into a non-empty song — use [resilientSong] to fall back instead.
     */
    public fun songModelAuthor(model: OGSynthModel): OGSynthSongAuthor = OGSynthSongAuthor { instruction ->
        songFromReply(model.complete(songPromptFor(instruction)))
            ?: error("model reply did not decode into a playable OGSynthSong")
    }

    /**
     * Song production shape: try [model] first; fall back to [fallback] (the offline director)
     * on failure so the caller always gets a song.
     */
    public fun resilientSong(
        model: OGSynthModel,
        fallback: OGSynthSongAuthor = OGOfflineSynthAuthor().asSongAuthor(),
    ): OGSynthSongAuthor = OGSynthSongAuthor { instruction ->
        orNullUnlessCancelled { songFromReply(model.complete(songPromptFor(instruction))) }
            ?: fallback.author(instruction)
    }

    private fun isValid(check: () -> Unit): Boolean =
        try { check(); true } catch (_: IllegalArgumentException) { false }

    /** Any model failure → `null` (so the fallback runs), but cancellation still propagates. */
    private suspend fun <T> orNullUnlessCancelled(block: suspend () -> T?): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
}
