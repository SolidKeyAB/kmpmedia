package com.solidkey.painpoints.image.loading

import com.solidkey.painpoints.image.svg.parseSVGPaths
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * An in-memory, size-bounded LRU cache of parsed SVGs, keyed by the SVG **text itself**, so N
 * identical sprites parse once. Keying on the content (not the URL / path / resource name) means it
 * can never serve a stale parse for a file that changed on disk, and identical art loaded from
 * different sources still shares one parse.
 *
 * Loads of the same text that overlap share one in-flight parse rather than each parsing. Bounded by
 * the total length of the cached source text ([maxSourceChars]); the least recently used entries
 * are dropped first, and a single SVG larger than the whole budget is parsed but not kept.
 * A parse that throws is not cached: the error reaches every waiting caller and the next load tries
 * again.
 *
 * The cached [OGParsedSVGResult] is handed to every caller, so it is shared: the library only ever
 * reads it (overrides and morphs build copies), and callers must treat it as read-only too.
 */
internal class OGSvgParseCache(
    private val maxSourceChars: Int = DEFAULT_MAX_SOURCE_CHARS,
    private val parser: (String) -> OGParsedSVGResult = ::parseSVGPaths,
) {
    private class Entry(val result: CompletableDeferred<OGParsedSVGResult>, val chars: Int)

    private val mutex = Mutex()

    // Insertion-ordered; a hit re-inserts its entry, so the first entry is always the least recently used.
    private val entries = LinkedHashMap<String, Entry>()
    private var totalChars = 0L

    /** The parse of [svg], from the cache or parsed now (call it off the main thread). */
    suspend fun parse(svg: String): OGParsedSVGResult {
        var owner = false
        val result = mutex.withLock {
            val hit = entries.remove(svg)
            if (hit != null) {
                entries[svg] = hit
                hit.result
            } else {
                owner = true
                CompletableDeferred<OGParsedSVGResult>().also {
                    entries[svg] = Entry(it, svg.length)
                    totalChars += svg.length
                    trim()
                }
            }
        }
        if (owner) {
            try {
                result.complete(parser(svg))
            } catch (e: Throwable) {
                result.completeExceptionally(e)
                mutex.withLock {
                    if (entries[svg]?.result === result) remove(svg)
                }
            }
        }
        return result.await()
    }

    /** How many parses are cached (or in flight). */
    internal suspend fun size(): Int = mutex.withLock { entries.size }

    private fun trim() {
        while (totalChars > maxSourceChars && entries.isNotEmpty()) remove(entries.keys.first())
    }

    private fun remove(key: String) {
        entries.remove(key)?.let { totalChars -= it.chars }
    }

    companion object {
        /** ~1M characters of SVG source (a few hundred typical sprites); parsed trees scale with it. */
        const val DEFAULT_MAX_SOURCE_CHARS = 1_000_000

        /** The cache every platform SVG loader shares. */
        val Shared = OGSvgParseCache()
    }
}
