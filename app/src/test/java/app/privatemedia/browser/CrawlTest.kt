package app.privatemedia.browser

import app.privatemedia.browser.core.Crawler
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrawlTest {

    private val pages = listOf(
        listOf(1, 2, 3),
        listOf(4, 5, 6),
        listOf(7, 8),
    )

    @Test
    fun walksUntilAnEmptyPage() = runTest {
        val result = Crawler.run(
            maxPages = 10,
            fetch = { page -> pages.getOrNull(page - 1) ?: emptyList() },
            match = { it % 2 == 0 },
        )

        assertEquals(listOf(2, 4, 6, 8), result.hits)
        assertEquals(3, result.pages)
        assertEquals(8, result.scanned)
        assertTrue(result.complete)
    }

    @Test
    fun stopsAtThePageLimit() = runTest {
        val result = Crawler.run(
            maxPages = 2,
            fetch = { page -> pages.getOrNull(page - 1) ?: emptyList() },
            match = { it % 2 == 0 },
        )

        assertEquals(listOf(2, 4, 6), result.hits)
        assertEquals(2, result.pages)
        assertFalse(result.complete)
    }

    @Test
    fun networkErrorKeepsWhatWasFound() = runTest {
        val result = Crawler.run(
            maxPages = 10,
            fetch = { page ->
                if (page == 2) throw IOException("HTTP 500") else pages[0]
            },
            match = { it == 1 },
        )

        assertEquals(listOf(1), result.hits)
        assertNotNull(result.error)
        assertFalse(result.complete)
    }

    @Test
    fun parallelWorkersCoverEveryPageOnce() = runTest {
        val pages = (1..12).map { p -> (1..10).map { p * 100 + it } }
        val seen = mutableListOf<Int>()

        val result = Crawler.run(
            maxPages = 100,
            workers = 4,
            fetch = { page ->
                seen += page
                pages.getOrNull(page - 1) ?: emptyList()
            },
            match = { true },
        )

        assertEquals(120, result.hits.size)
        assertEquals(120, result.scanned)
        assertEquals(pages.flatten().toSet(), result.hits.toSet())
        assertTrue((1..12).all { it in seen })
        assertEquals(seen.size, seen.toSet().size)
        assertTrue(result.complete)
    }

    @Test
    fun oneWorkerMatchesTheParallelRun() = runTest {
        val pages = (1..5).map { p -> (1..3).map { p * 10 + it } }
        val result = Crawler.run(
            maxPages = 100,
            workers = 1,
            fetch = { page -> pages.getOrNull(page - 1) ?: emptyList() },
            match = { it % 2 == 0 },
        )

        assertEquals(listOf(12, 22, 32, 42, 52), result.hits.sorted())
        assertTrue(result.complete)
    }

    @Test
    fun progressReportsEachPage() = runTest {
        val seen = mutableListOf<Pair<Int, Int>>()
        Crawler.run(
            maxPages = 10,
            fetch = { page -> pages.getOrNull(page - 1) ?: emptyList() },
            match = { true },
            onPage = { page, scanned, _ -> seen += page to scanned },
        )

        assertEquals(listOf(1 to 3, 2 to 6, 3 to 8), seen)
    }
}
