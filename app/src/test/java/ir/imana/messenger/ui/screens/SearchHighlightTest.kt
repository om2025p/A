package ir.imana.messenger.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHighlightTest {

    @Test
    fun findsEveryOccurrenceIgnoringCase() {
        val ranges = matchRanges("سلام مامان، مامان جان", "مامان")

        assertEquals(2, ranges.size)
        assertEquals(5 until 10, ranges[0])
        assertEquals(12 until 17, ranges[1])
    }

    @Test
    fun wordInsideAnotherWordIsNotAMatch() {
        assertTrue(matchRanges("میشکوندم", "کون").isEmpty())
    }

    @Test
    fun blankQueryHasNoMatches() {
        assertTrue(matchRanges("متن", "  ").isEmpty())
    }

    @Test
    fun snippetKeepsTheMatchAndMarksCutSides() {
        val body = "ا".repeat(100) + " مامان " + "ب".repeat(100)
        val snippet = snippetAround(body, "مامان", radius = 5)

        assertTrue(snippet.contains("مامان"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
    }

    @Test
    fun shortTextIsNotCut() {
        val snippet = snippetAround("سلام مامان", "مامان", radius = 20)

        assertEquals("سلام مامان", snippet)
    }
}
