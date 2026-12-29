package com.damir.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersioningTest {
    @Test
    fun `parses snapshot and debug versions`() {
        assertEquals(listOf(1, 2, 0), Versioning.parse("v1.2.0"))
        assertEquals(listOf(1, 2, 0), Versioning.parse("1.2.0-debug"))
        assertEquals(listOf(2, 5), Versioning.parse("release 2.5"))
        assertNull(Versioning.parse("latest"))
        assertNull(Versioning.parse(""))
    }

    @Test
    fun `compares versions numerically`() {
        assertTrue(Versioning.isNewer("1.1.0", "1.0.0"))
        assertTrue(Versioning.isNewer("v1.10.0", "1.9.9"))
        assertTrue(Versioning.isNewer("1.0.1", "1.0"))
        assertFalse(Versioning.isNewer("1.1.0", "1.1.0"))
        assertFalse(Versioning.isNewer("1.0.0", "1.0.1"))
        assertFalse(Versioning.isNewer("1.0.0", "1.0.0-debug"))
        assertEquals(0, Versioning.compare("v1.1", "1.1.0"))
        assertEquals(1, Versioning.compare("2.0.0", "1.99.99"))
        assertEquals(-1, Versioning.compare("1.0.0", "1.0.1"))
        assertNull(Versioning.compare("unknown", "1.0.0"))
    }

    @Test
    fun `formats display versions`() {
        assertEquals("1.2.0", Versioning.displayVersion("v1.2.0"))
        assertEquals("1.2.0", Versioning.displayVersion("1.2"))
        assertEquals("1.2.0", Versioning.displayVersion("1.2.0-debug"))
        assertEquals("custom", Versioning.displayVersion("custom"))
    }

    @Test
    fun `formats release notes for dialog`() {
        val markdown = """
            # Бюджет 1.1.0

            Что нового:
            - **Обновления** по кнопке
            - [Подробнее](https://example.com)


            `Код` и ссылки
        """.trimIndent()
        val text = Versioning.releaseNotes(markdown)
        assertFalse(text.contains("#"))
        assertFalse(text.contains("**"))
        assertFalse(text.contains("]("))
        assertTrue(text.contains("• Обновления по кнопке"))
        assertTrue(text.contains("Подробнее"))
        assertTrue(text.contains("Код и ссылки"))
        assertFalse(text.contains("\n\n\n"))
    }
}
