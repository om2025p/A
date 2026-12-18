package dev.openhands.cloud.web

/**
 * Bounded retry policy. It prevents reload loops while still allowing a few
 * automatic retries for transient network failures and always allows a manual
 * reload. Sandbox loss must never be routed through this class.
 */
class ReloadGuard(
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxAutoAttempts: Int = 3,
    private val autoWindowMs: Long = 10 * 60_000L,
    private val minAutoSpacingMs: Long = 4_000L,
) {
    private val autoAttempts = ArrayDeque<Long>()
    private val manualAttempts = ArrayDeque<Long>()
    private var lastAutoAt = 0L

    fun canAutoRetry(): Boolean {
        val now = clock()
        prune(autoAttempts, now - autoWindowMs)
        return autoAttempts.size < maxAutoAttempts && now - lastAutoAt >= minAutoSpacingMs
    }

    fun nextAutoDelayMs(): Long {
        val exponent = autoAttempts.size.coerceAtMost(5)
        return (2_000L shl exponent).coerceAtMost(60_000L)
    }

    fun recordAutoAttempt() {
        val now = clock()
        autoAttempts.addLast(now)
        lastAutoAt = now
    }

    fun recordManualAttempt() {
        val now = clock()
        manualAttempts.addLast(now)
        prune(manualAttempts, now - 60_000L)
    }

    fun isManualLooping(): Boolean {
        prune(manualAttempts, clock() - 60_000L)
        return manualAttempts.size >= 5
    }

    fun reset() {
        autoAttempts.clear()
        lastAutoAt = 0L
    }

    fun autoAttemptsInWindow(): Int {
        prune(autoAttempts, clock() - autoWindowMs)
        return autoAttempts.size
    }

    private fun prune(queue: ArrayDeque<Long>, threshold: Long) {
        while (queue.isNotEmpty() && queue.first() < threshold) queue.removeFirst()
    }
}
