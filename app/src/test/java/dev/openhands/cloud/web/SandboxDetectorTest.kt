package dev.openhands.cloud.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SandboxDetectorTest {
    private fun probe(
        text: String,
        source: String = "container",
        bodyLength: Int = 100,
        console: List<String> = emptyList(),
    ) = PageProbe(
        url = "https://app.all-hands.dev/conversations/abc",
        title = "OpenHands",
        bodyLength = bodyLength,
        candidates = listOf(TextCandidate(source, text)),
        consoleLines = console,
    )

    @Test
    fun exactPhraseInErrorContainerIsHighConfidence() {
        val signal = SandboxDetector.detect(probe("Sandbox no longer available"))
        assertNotNull(signal)
        assertEquals(SignalConfidence.HIGH, signal?.confidence)
        assertEquals("container", signal?.source)
    }

    @Test
    fun exactPhraseInTitleIsHighConfidence() {
        val signal = SandboxDetector.detect(probe("Sandbox no longer available", source = "title"))
        assertEquals(SignalConfidence.HIGH, signal?.confidence)
    }

    @Test
    fun phraseInLongBodyCandidateIsOnlyMediumConfidence() {
        val signal = SandboxDetector.detect(
            probe("Sandbox no longer available", source = "body-short", bodyLength = 5_000),
        )
        assertEquals(SignalConfidence.MEDIUM, signal?.confidence)
    }

    @Test
    fun veryLongChatTextIsIgnored() {
        val text = "Sandbox no longer available " + "x".repeat(1_500)
        assertNull(SandboxDetector.detect(probe(text)))
    }

    @Test
    fun consoleMessageIsHighConfidence() {
        val signal = SandboxDetector.detect(
            probe("normal page", console = listOf("Error: sandbox has expired")),
        )
        assertEquals(SignalConfidence.HIGH, signal?.confidence)
        assertEquals("console", signal?.source)
    }

    @Test
    fun environmentExpiredIsDetected() {
        val signal = SandboxDetector.detect(probe("The environment has expired"))
        assertNotNull(signal)
    }

    @Test
    fun unrelatedErrorIsNotDetected() {
        assertNull(SandboxDetector.detect(probe("Network request failed")))
    }

    @Test
    fun exactMatcherIgnoresCaseAndWhitespace() {
        assertEquals(
            true,
            SandboxDetector.isExact("  SANDBOX   no longer   available "),
        )
    }
}
