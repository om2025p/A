package dev.openhands.cloud.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSnapshotTest {
    private val url = "https://app.all-hands.dev/conversations/abc-123"

    @Test
    fun jsonRoundTripPreservesUrlTitleScrollAndSandbox() {
        val snapshot = SessionSnapshot(
            url = url,
            title = "گفتگوی من",
            scroll = listOf(
                ScrollPosition("window", 0, 420),
                ScrollPosition("div#chat:0", 1, 90),
            ),
            savedAt = 1_700_000_000_000L,
            sandboxLostAt = 1_700_000_100_000L,
            sandboxEvidence = "Sandbox no longer available",
        )
        val parsed = SessionSnapshot.fromJson(snapshot.toJson())
        assertNotNull(parsed)
        assertEquals(url, parsed?.url)
        assertEquals("گفتگوی من", parsed?.title)
        assertEquals(2, parsed?.scroll?.size)
        assertEquals(420, parsed?.scroll?.first()?.top)
        assertEquals(1_700_000_000_000L, parsed?.savedAt)
        assertEquals(1_700_000_100_000L, parsed?.sandboxLostAt)
        assertEquals("Sandbox no longer available", parsed?.sandboxEvidence)
    }

    @Test
    fun transientLoginUrlIsRejected() {
        val json = snapshotJson("https://app.all-hands.dev/login")
        assertNull(SessionSnapshot.fromJson(json))
    }

    @Test
    fun foreignUrlIsRejected() {
        assertNull(SessionSnapshot.fromJson(snapshotJson("https://evil.example/conversations/abc")))
    }

    @Test
    fun wrongSchemaIsRejected() {
        val json = snapshotJson(url).replace("\"schema\":1", "\"schema\":999")
        assertNull(SessionSnapshot.fromJson(json))
    }

    @Test
    fun scrollListIsCappedAtTwelve() {
        val scroll = (0 until 20).map { ScrollPosition("key$it", it, it * 10) }
        val json = snapshotJson(url).replace("\"scroll\":[]", "\"scroll\":${SessionSnapshot.scrollToJson(scroll)}")
        val parsed = SessionSnapshot.fromJson(json)
        assertEquals(12, parsed?.scroll?.size)
    }

    @Test
    fun invalidScrollJsonIsIgnored() {
        assertTrue(SessionSnapshot.parseScroll("{not-json").isEmpty())
    }

    private fun snapshotJson(targetUrl: String): String =
        SessionSnapshot(
            url = targetUrl,
            title = null,
            scroll = emptyList(),
            savedAt = 1L,
        ).toJson()
}
