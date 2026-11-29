package com.ereaderjf.data.repository

import com.ereaderjf.domain.model.Highlight
import com.ereaderjf.domain.model.HighlightColor
import com.ereaderjf.domain.model.normalizeNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HighlightMappersTest {

    private val highlight = Highlight(
        id = 12,
        bookId = 3,
        locatorJson = """{"href":"c1.xhtml","text":{"highlight":"Hola"}}""",
        color = HighlightColor.BLUE,
        note = "Importante",
        createdAt = 1_700_000_000_000,
    )

    @Test
    fun `round trip keeps every field including the id`() {
        assertEquals(highlight, highlight.toEntity().toDomain())
    }

    @Test
    fun `color is stored by name`() {
        assertEquals("BLUE", highlight.toEntity().color)
    }

    @Test
    fun `unknown stored color is read as yellow`() {
        assertEquals(HighlightColor.YELLOW, highlight.toEntity().copy(color = "MAGENTA").toDomain().color)
    }

    @Test
    fun `blank notes become no note`() {
        assertNull(normalizeNote("   \n"))
        assertNull(normalizeNote(null))
        assertNull(highlight.copy(note = "  ").toEntity().note)
        assertNull(highlight.toEntity().copy(note = "").toDomain().note)
    }

    @Test
    fun `notes are trimmed`() {
        assertEquals("Releer", normalizeNote("  Releer \n"))
    }
}
