package ir.imana.messenger.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageStatsTest {

    @Test
    fun countsCharactersWordsAndLines() {
        val stats = messageStats("سلام دنیا\nخط دوم")

        assertEquals(16, stats.characters)
        assertEquals(13, stats.charactersWithoutSpaces)
        assertEquals(4, stats.words)
        assertEquals(2, stats.lines)
    }

    @Test
    fun persianTextUsesUnicodeSegments() {
        val stats = messageStats("سلام")

        assertEquals(1, stats.segments)
        assertTrue(stats.encodingLabel.contains("Unicode"))
        assertEquals(70, stats.perSegment)
    }

    @Test
    fun englishTextUsesGsm7Segments() {
        val stats = messageStats("hello")

        assertEquals(1, stats.segments)
        assertEquals("GSM-7", stats.encodingLabel)
        assertEquals(160, stats.perSegment)
    }

    @Test
    fun longPersianTextSplitsIntoSeveralParts() {
        val body = "ا".repeat(200)
        val stats = messageStats(body)

        assertEquals(200, stats.characters)
        assertEquals(3, stats.segments)
    }

    @Test
    fun emptyBodyHasNoLinesOrWords() {
        val stats = messageStats("")

        assertEquals(0, stats.characters)
        assertEquals(0, stats.words)
        assertEquals(0, stats.lines)
    }
}
