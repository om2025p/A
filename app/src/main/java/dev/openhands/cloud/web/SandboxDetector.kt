package dev.openhands.cloud.web

import java.util.Locale

data class TextCandidate(
    val source: String,
    val text: String,
)

data class PageProbe(
    val url: String,
    val title: String,
    val bodyLength: Int,
    val candidates: List<TextCandidate>,
    val consoleLines: List<String> = emptyList(),
)

enum class SignalConfidence { LOW, MEDIUM, HIGH }

data class SandboxSignal(
    val confidence: SignalConfidence,
    val source: String,
    val evidence: String,
)

/**
 * Detects the server-side "sandbox no longer available" condition without
 * touching the page. Only short error containers, the document title, a short
 * error page, or console output can trigger a signal, so a chat message that
 * merely quotes the phrase cannot destroy the session view.
 */
object SandboxDetector {
    private val sandboxPattern = Regex(
        "(?i)\\bsandbox\\b[^\\n]{0,120}?\\b(?:no\\s+longer\\s+available|no\\s+longer\\s+exists|" +
            "has\\s+expired|is\\s+expired|was\\s+deleted|has\\s+been\\s+deleted|is\\s+unavailable|" +
            "not\\s+available|has\\s+been\\s+terminated|was\\s+terminated)\\b",
    )
    private val environmentPattern = Regex(
        "(?i)\\b(?:environment|runtime|workspace)\\b[^\\n]{0,120}?\\b(?:no\\s+longer\\s+available|" +
            "no\\s+longer\\s+exists|has\\s+expired|was\\s+deleted|has\\s+been\\s+deleted|" +
            "has\\s+been\\s+terminated)\\b",
    )
    private val exactPattern = Regex("(?i)sandbox\\s+no\\s+longer\\s+available")
    private val consolePattern = Regex(
        "(?i)(?:sandbox|environment|runtime)[^\\n]{0,120}?" +
            "(?:no\\s+longer\\s+available|no\\s+longer\\s+exists|has\\s+expired|was\\s+deleted|" +
            "has\\s+been\\s+terminated)",
    )

    fun detect(probe: PageProbe): SandboxSignal? {
        var best: SandboxSignal? = null
        for (candidate in probe.candidates) {
            val evidence = match(candidate.text) ?: continue
            val confidence = when (candidate.source) {
                "title" -> SignalConfidence.HIGH
                "container" -> SignalConfidence.HIGH
                "body-short" -> if (probe.bodyLength in 1..600) {
                    SignalConfidence.HIGH
                } else {
                    SignalConfidence.MEDIUM
                }
                else -> SignalConfidence.MEDIUM
            }
            val signal = SandboxSignal(confidence, candidate.source, evidence)
            if (best == null || signal.confidence.ordinal > best.confidence.ordinal) best = signal
            if (signal.confidence == SignalConfidence.HIGH) return signal
        }
        for (line in probe.consoleLines.takeLast(20)) {
            val evidence = matchConsole(line) ?: continue
            val signal = SandboxSignal(SignalConfidence.HIGH, "console", evidence)
            if (best == null || signal.confidence.ordinal > best.confidence.ordinal) best = signal
        }
        return best
    }

    fun match(text: String?): String? {
        val normalized = normalize(text) ?: return null
        if (normalized.length > 1_500) return null
        val regex = when {
            exactPattern.containsMatchIn(normalized) -> exactPattern
            sandboxPattern.containsMatchIn(normalized) -> sandboxPattern
            environmentPattern.containsMatchIn(normalized) -> environmentPattern
            else -> return null
        }
        val match = regex.find(normalized) ?: return null
        return snippet(normalized, match.range.first, match.range.last)
    }

    fun matchConsole(text: String?): String? {
        val normalized = normalize(text) ?: return null
        if (normalized.length > 2_000) return null
        val match = consolePattern.find(normalized) ?: exactPattern.find(normalized) ?: return null
        return snippet(normalized, match.range.first, match.range.last)
    }

    private fun normalize(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return text.replace(Regex("\\s+"), " ").trim().takeIf { it.isNotBlank() }
    }

    private fun snippet(text: String, start: Int, end: Int): String {
        val from = (start - 60).coerceAtLeast(0)
        val to = (end + 100).coerceAtMost(text.length)
        return text.substring(from, to).trim().take(400)
    }

    fun isExact(text: String?): Boolean {
        val normalized = normalize(text) ?: return false
        return exactPattern.containsMatchIn(normalized.lowercase(Locale.ROOT))
    }
}
