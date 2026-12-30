package com.solidkey.painpoints.image.loading

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class OGSvgParseCacheTest {

    private fun counting(): Pair<MutableList<String>, (String) -> OGParsedSVGResult> {
        val calls = mutableListOf<String>()
        return calls to { svg -> calls += svg; OGParsedSVGResult(ViewBox(0f, 0f, svg.length.toFloat(), 1f)) }
    }

    @Test
    fun identical_svg_text_parses_once_and_shares_the_result() = runTest {
        val (calls, parse) = counting()
        val cache = OGSvgParseCache(maxSourceChars = 1000, parser = parse)
        val a = cache.parse("<svg>a</svg>")
        val b = cache.parse("<svg>a</svg>")
        assertSame(a, b)
        assertEquals(1, calls.size)
    }

    @Test
    fun different_text_parses_separately() = runTest {
        val (calls, parse) = counting()
        val cache = OGSvgParseCache(maxSourceChars = 1000, parser = parse)
        assertNotSame(cache.parse("<svg>a</svg>"), cache.parse("<svg>b</svg>"))
        assertEquals(2, calls.size)
    }

    @Test
    fun many_loads_of_the_same_text_share_one_parse() = runTest {
        val (calls, parse) = counting()
        val cache = OGSvgParseCache(maxSourceChars = 1000, parser = parse)
        val results = List(25) { async { cache.parse("<svg>same</svg>") } }.awaitAll()
        assertEquals(1, calls.size)
        results.forEach { assertSame(results[0], it) }
    }

    @Test
    fun least_recently_used_entry_is_evicted_past_the_budget() = runTest {
        val (calls, parse) = counting()
        val cache = OGSvgParseCache(maxSourceChars = 20, parser = parse)
        cache.parse("aaaaaaaa") // 8
        cache.parse("bbbbbbbb") // 16
        cache.parse("aaaaaaaa") // hit: a is now the most recent
        cache.parse("cccccccc") // 24 > 20: evicts b (least recent), keeps a
        assertEquals(2, cache.size())
        cache.parse("aaaaaaaa")
        assertEquals(3, calls.size) // a still cached
        cache.parse("bbbbbbbb")
        assertEquals(4, calls.size) // b was evicted and re-parsed
    }

    @Test
    fun an_svg_bigger_than_the_whole_budget_is_parsed_but_not_kept() = runTest {
        val (calls, parse) = counting()
        val cache = OGSvgParseCache(maxSourceChars = 4, parser = parse)
        cache.parse("too long")
        assertEquals(0, cache.size())
        cache.parse("too long")
        assertEquals(2, calls.size)
    }

    @Test
    fun a_failed_parse_is_not_cached_and_reaches_every_waiter() = runTest {
        var fail = true
        var calls = 0
        val cache = OGSvgParseCache(maxSourceChars = 1000) { svg ->
            calls++
            if (fail) error("bad svg") else OGParsedSVGResult(ViewBox(0f, 0f, 1f, 1f))
        }
        assertFailsWith<IllegalStateException> { cache.parse("<svg/>") }
        assertEquals(0, cache.size())
        fail = false
        cache.parse("<svg/>")
        assertEquals(2, calls)
    }
}
