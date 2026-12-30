package com.solidkey.painpoints.fx

import androidx.compose.ui.graphics.Path

/**
 * Reusable working memory for a per-frame FX body, so a frame rebuilds its geometry into the same
 * objects instead of allocating new ones. A view keeps one (`remember { OGFxScratch() }`) and passes it
 * to its frame function; an off-screen baker can pass a fresh one.
 *
 * [path] hands out path `i`, rewound; [floats] hands out float buffer `slot` with room for `n` values.
 * Each index is one distinct shape / buffer within a frame, so a path is only ever rewound for the
 * next frame, the same way `OGStyledText` reuses its path. Not thread-safe: one per renderer.
 */
internal class OGFxScratch {
    private val paths = ArrayList<Path>()
    private val buffers = ArrayList<FloatArray>()

    /** Path [i], rewound and ready to build; created on first use. */
    fun path(i: Int): Path {
        while (paths.size <= i) paths.add(Path())
        return paths[i].apply { rewind() }
    }

    /** Float buffer [slot] with at least [n] elements (contents are whatever the last frame left). */
    fun floats(slot: Int, n: Int): FloatArray {
        while (buffers.size <= slot) buffers.add(FloatArray(0))
        if (buffers[slot].size < n) buffers[slot] = FloatArray(n)
        return buffers[slot]
    }
}
