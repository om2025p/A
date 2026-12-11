package app.privatemedia.browser.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.privatemedia.browser.search.SearchHub
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CrawlResult<T>(
    val hits: List<T>,
    val pages: Int,
    val scanned: Int,
    val complete: Boolean,
    val error: String? = null,
)

/**
 * Walks the whole archive with several workers in flight, so search is not limited to what the
 * grid already loaded. Pages are claimed in order; the first empty page ends the run.
 */
object Crawler {

    suspend fun <T> run(
        maxPages: Int = 2000,
        fromPage: Int = 1,
        workers: Int = 6,
        fetch: suspend (page: Int) -> List<T>,
        match: (T) -> Boolean,
        onPage: ((page: Int, scanned: Int, hits: List<T>) -> Unit)? = null,
    ): CrawlResult<T> = coroutineScope {
        val mutex = Mutex()
        val hits = mutableListOf<T>()
        var scanned = 0
        var lastPage = fromPage - 1
        var error: String? = null
        val next = AtomicInteger(fromPage)
        val end = fromPage + maxPages
        val stopAt = AtomicInteger(end)

        suspend fun worker() {
            while (true) {
                if (mutex.withLock { error != null }) return
                val page = next.getAndIncrement()
                if (page >= end || page >= stopAt.get()) return
                val batch = try {
                    fetch(page)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutex.withLock { if (error == null) error = e.message ?: "خطای شبکه" }
                    return
                }
                if (batch.isEmpty()) {
                    stopAt.updateAndGet { current -> minOf(current, page) }
                    return
                }
                val matched = batch.filter(match)
                val progress = mutex.withLock {
                    scanned += batch.size
                    if (page > lastPage) lastPage = page
                    if (matched.isNotEmpty()) hits += matched
                    lastPage to scanned
                }
                onPage?.invoke(progress.first, progress.second, matched)
            }
        }

        List(workers.coerceAtLeast(1)) { launch { worker() } }.joinAll()

        val reachedEnd = mutex.withLock { stopAt.get() < end }
        CrawlResult(
            hits = mutex.withLock { hits.toList() },
            pages = mutex.withLock { lastPage },
            scanned = mutex.withLock { scanned },
            complete = reachedEnd && error == null,
            error = error,
        )
    }
}

/**
 * Live state of one global search. The crawl runs on its own application-scoped coroutine, so
 * leaving the screen or the app does not stop it; [SearchHub] keeps the instance alive and the
 * foreground service keeps the process running.
 */
class GlobalSearch<T>(
    private val keyOf: (T) -> Any,
    val label: String,
    private val maxPages: Int = 2000,
    private val workers: Int = 6,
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

    /** Raw text of the query that produced [results]; screens restore it after returning. */
    var query: String = ""

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    fun start(
        fetch: suspend (page: Int) -> List<T>,
        match: (T) -> Boolean,
        fromPage: Int = 1,
        pages: Int = maxPages,
    ) {
        cancel()
        if (fromPage <= 1) {
            results = emptyList()
            scanned = 0
            page = 0
        }
        complete = false
        error = null
        running = true
        SearchHub.attach(this)
        val base = if (fromPage <= 1) 0 else scanned
        job = scope.launch {
            try {
                val result = Crawler.run(pages, fromPage, workers, fetch, match) { p, s, hits ->
                    page = p
                    scanned = base + s
                    if (hits.isNotEmpty()) results = (results + hits).distinctBy(keyOf)
                }
                complete = result.complete
                error = result.error
            } finally {
                running = false
                SearchHub.detach(this@GlobalSearch)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        running = false
        SearchHub.detach(this)
    }

    fun clear() {
        cancel()
        query = ""
        results = emptyList()
        page = 0
        scanned = 0
        complete = false
        error = null
    }
}
