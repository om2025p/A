package app.privatemedia.browser.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class CrawlResult<T>(
    val hits: List<T>,
    val pages: Int,
    val scanned: Int,
    val complete: Boolean,
    val error: String? = null,
)

/** Walks the archive page by page, so search is not limited to what the grid already loaded. */
object Crawler {

    suspend fun <T> run(
        maxPages: Int,
        fromPage: Int = 1,
        fetch: suspend (page: Int) -> List<T>,
        match: (T) -> Boolean,
        onPage: ((page: Int, scanned: Int, hits: List<T>) -> Unit)? = null,
    ): CrawlResult<T> {
        val hits = mutableListOf<T>()
        var pages = fromPage - 1
        var scanned = 0
        try {
            for (p in fromPage until fromPage + maxPages) {
                val batch = fetch(p)
                if (batch.isEmpty()) return CrawlResult(hits, pages, scanned, complete = true)
                pages = p
                scanned += batch.size
                val matched = batch.filter(match)
                if (matched.isNotEmpty()) hits += matched
                onPage?.invoke(p, scanned, matched)
            }
            return CrawlResult(hits, pages, scanned, complete = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return CrawlResult(hits, pages, scanned, complete = false, error = e.message ?: "خطای شبکه")
        }
    }
}

/**
 * Holds the live state of a global search: results grow while the crawl runs, and the crawl
 * stops when the query changes or the screen leaves.
 */
class GlobalSearch<T>(
    private val fetch: suspend (page: Int) -> List<T>,
    private val keyOf: (T) -> Any,
    private val maxPages: Int = 60,
) {
    var results by mutableStateOf<List<T>>(emptyList())
        private set
    var page by mutableIntStateOf(0)
        private set
    var scanned by mutableIntStateOf(0)
        private set
    var running by mutableStateOf(false)
        private set
    var complete by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var job: Job? = null

    fun start(scope: CoroutineScope, match: (T) -> Boolean, fromPage: Int = 1) {
        cancel()
        if (fromPage <= 1) {
            results = emptyList()
            scanned = 0
            page = 0
        }
        complete = false
        error = null
        running = true
        val base = if (fromPage <= 1) 0 else scanned
        job = scope.launch {
            try {
                val result = Crawler.run(maxPages, fromPage, fetch, match) { p, s, hits ->
                    page = p
                    scanned = base + s
                    if (hits.isNotEmpty()) results = (results + hits).distinctBy(keyOf)
                }
                complete = result.complete
                error = result.error
            } finally {
                running = false
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        running = false
    }
}
