package com.solidkey.painpoints.image.loading

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Real threads: loads that overlap a still-running parse of the same text wait for it instead of parsing. */
class OGSvgParseCacheConcurrencyTest {

    @Test
    fun loads_overlapping_an_in_flight_parse_wait_for_it() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val calls = AtomicInteger()
        val cache = OGSvgParseCache(maxSourceChars = 1000) {
            calls.incrementAndGet()
            started.countDown()
            assertTrue(release.await(5, TimeUnit.SECONDS), "parse was never released")
            OGParsedSVGResult(ViewBox(0f, 0f, 1f, 1f))
        }
        val first = async(Dispatchers.IO) { cache.parse("<svg/>") }
        assertTrue(started.await(5, TimeUnit.SECONDS), "first parse never started")
        // The first parse is now blocked mid-flight; these all arrive while it runs.
        val rest = List(8) { async(Dispatchers.IO) { cache.parse("<svg/>") } }
        release.countDown()
        val results = (listOf(first) + rest).awaitAll()
        assertEquals(1, calls.get())
        results.forEach { assertSame(results[0], it) }
    }
}
