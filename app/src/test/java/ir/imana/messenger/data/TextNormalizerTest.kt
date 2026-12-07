package ir.imana.messenger.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun `unifies arabic letters`() {
        assertEquals(TextNormalizer.normalize("يك"), TextNormalizer.normalize("یک"))
        assertEquals(TextNormalizer.normalize("كتاب"), TextNormalizer.normalize("کتاب"))
    }

    @Test
    fun `removes diacritics`() {
        assertEquals("سلام", TextNormalizer.normalize("سَلام"))
    }

    @Test
    fun `drops zero width non joiner`() {
        assertEquals("میروم", TextNormalizer.normalize("می‌روم"))
    }

    @Test
    fun `normalizes alef variants`() {
        assertEquals(TextNormalizer.normalize("اب"), TextNormalizer.normalize("آب"))
    }

    @Test
    fun `latin is lowercased`() {
        assertEquals("hello", TextNormalizer.normalize("Hello"))
    }
}
