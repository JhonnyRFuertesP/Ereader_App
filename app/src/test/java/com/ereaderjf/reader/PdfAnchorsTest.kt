package com.ereaderjf.reader

import com.ereaderjf.reader.toc.ReaderLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class PdfAnchorsTest {

    @Test
    fun `point round trip`() {
        val point = PdfAnchorPoint(pageIndex = 4, x = 12.5f, y = 300.25f)
        assertEquals(point, decodePdfPoint(encodePdfPoint(point)))
    }

    @Test
    fun `numbers use a dot even in a comma locale`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-ES"))
            assertEquals("2,1.50,3.25", encodePdfPoint(PdfAnchorPoint(2, 1.5f, 3.25f)))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `bad points are ignored`() {
        assertNull(decodePdfPoint(null))
        assertNull(decodePdfPoint(42))
        assertNull(decodePdfPoint("1,2"))
        assertNull(decodePdfPoint("-1,2,3"))
        assertNull(decodePdfPoint("1,NaN,3"))
        assertNull(decodePdfPoint("a,b,c"))
    }

    @Test
    fun `areas round trip and skip malformed chunks`() {
        val areas = listOf(PdfArea(0, 10f, 20f, 100f, 32.5f), PdfArea(1, 0f, 0f, 50f, 12f))
        assertEquals(areas, decodePdfAreas(encodePdfAreas(areas)))
        assertEquals(listOf(areas[0]), decodePdfAreas(encodePdfAreas(areas.take(1)) + ";basura;1,2,3"))
        assertEquals(emptyList<PdfArea>(), decodePdfAreas(null))
    }

    @Test
    fun `page index from readium position or fragment`() {
        assertEquals(0, pdfPageIndex(ReaderLocation("a.pdf", position = 1)))
        assertEquals(6, pdfPageIndex(ReaderLocation("a.pdf", fragments = listOf("page=7"))))
        assertNull(pdfPageIndex(ReaderLocation("a.pdf")))
        assertNull(pdfPageIndex(ReaderLocation("a.pdf", position = 0)))
    }

    @Test
    fun `area contains respects page and tolerance`() {
        val area = PdfArea(2, 10f, 10f, 50f, 20f)
        assertTrue(area.contains(2, 30f, 15f))
        assertFalse(area.contains(1, 30f, 15f))
        assertFalse(area.contains(2, 52f, 15f))
        assertTrue(area.contains(2, 52f, 15f, tolerance = 4f))
    }

    private data class Item(val id: Long, val areas: List<PdfArea>)

    @Test
    fun `tap finds the highlight and the last one wins on overlap`() {
        val items = listOf(
            Item(1, listOf(PdfArea(0, 0f, 0f, 100f, 20f))),
            Item(2, listOf(PdfArea(0, 50f, 0f, 150f, 20f))),
            Item(3, listOf(PdfArea(1, 0f, 0f, 100f, 20f))),
        )
        assertEquals(1L, highlightAt(0, 10f, 10f, items) { it.areas }?.id)
        assertEquals(2L, highlightAt(0, 60f, 10f, items) { it.areas }?.id)
        assertEquals(3L, highlightAt(1, 10f, 10f, items) { it.areas }?.id)
        assertNull(highlightAt(0, 10f, 200f, items) { it.areas })
    }
}
