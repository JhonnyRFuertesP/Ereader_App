package com.ereaderjf.reader.toc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrentChapterTest {

    private fun entry(href: String, level: Int = 0) = TocEntry(title = href, href = href, level = level)

    // --- normalizeHref / fragmentos -------------------------------------------

    @Test
    fun `normalize removes fragment, query and leading slashes`() {
        assertEquals("OEBPS/cap1.xhtml", normalizeHref("/OEBPS/cap1.xhtml#s2"))
        assertEquals("OEBPS/cap1.xhtml", normalizeHref("./OEBPS/cap1.xhtml?x=1"))
    }

    @Test
    fun `normalize resolves dot segments`() {
        assertEquals("OEBPS/cap1.xhtml", normalizeHref("OEBPS/Text/../cap1.xhtml"))
        assertEquals("OEBPS/Text/cap1.xhtml", normalizeHref("OEBPS/./Text//cap1.xhtml"))
        assertEquals("cap1.xhtml", normalizeHref("../../cap1.xhtml"))
    }

    @Test
    fun `normalize decodes percent escapes but keeps plus signs`() {
        assertEquals("Text/capítulo 1.xhtml", normalizeHref("Text/cap%C3%ADtulo%201.xhtml"))
        assertEquals("Text/a+b.xhtml", normalizeHref("Text/a+b.xhtml"))
    }

    @Test
    fun `malformed percent escapes are kept as they are`() {
        assertEquals("a%zz.xhtml", normalizeHref("a%zz.xhtml"))
        assertEquals("a%+1.xhtml", normalizeHref("a%+1.xhtml"))
        assertEquals("a%", normalizeHref("a%"))
    }

    @Test
    fun `fragment and page are extracted`() {
        assertEquals("s2", hrefFragment("cap1.xhtml#s2"))
        assertNull(hrefFragment("cap1.xhtml"))
        assertNull(hrefFragment("cap1.xhtml#"))
        assertEquals(12, pageFromHref("libro.pdf#page=12"))
        assertEquals(3, pageFromHref("libro.pdf#page=3&zoom=100"))
        assertNull(pageFromHref("libro.pdf#page=abc"))
        assertNull(pageFromHref("libro.pdf#page=0"))
        assertNull(pageFromHref("cap1.xhtml#s2"))
    }

    // --- EPUB ------------------------------------------------------------------

    private val epubToc = listOf(
        entry("OEBPS/portadilla.xhtml"),
        entry("OEBPS/cap1.xhtml"),
        entry("OEBPS/cap1.xhtml#s1", level = 1),
        entry("OEBPS/cap1.xhtml#s2", level = 1),
        entry("OEBPS/cap2.xhtml"),
    )

    private val epubReadingOrder = listOf(
        "OEBPS/cubierta.xhtml",
        "OEBPS/portadilla.xhtml",
        "OEBPS/cap1.xhtml",
        "OEBPS/cap1_split2.xhtml",
        "OEBPS/cap2.xhtml",
    )

    private fun epub(href: String, fragments: List<String> = emptyList()) =
        findCurrentTocIndex(epubToc, ReaderLocation(href, fragments), epubReadingOrder)

    @Test
    fun `same file without fragment picks the first entry of that file`() {
        assertEquals(1, epub("OEBPS/cap1.xhtml"))
        assertEquals(4, epub("OEBPS/cap2.xhtml"))
    }

    @Test
    fun `matching fragment picks that section`() {
        assertEquals(3, epub("OEBPS/cap1.xhtml", fragments = listOf("s2")))
        assertEquals(2, epub("OEBPS/cap1.xhtml", fragments = listOf("#s1")))
    }

    @Test
    fun `unknown fragment falls back to the first entry of the file`() {
        assertEquals(1, epub("OEBPS/cap1.xhtml", fragments = listOf("nota7")))
    }

    @Test
    fun `relative and encoded hrefs still match`() {
        assertEquals(4, epub("/OEBPS/Text/../cap2.xhtml"))
        val toc = listOf(entry("Text/cap%C3%ADtulo%201.xhtml"))
        assertEquals(
            0,
            findCurrentTocIndex(toc, ReaderLocation("Text/capítulo 1.xhtml"), emptyList()),
        )
    }

    @Test
    fun `split file outside the toc uses the previous file in reading order`() {
        // cap1_split2 no está en el índice: sigue siendo el capítulo 1, y de
        // sus entradas se toma la última (la sección más avanzada).
        assertEquals(3, epub("OEBPS/cap1_split2.xhtml"))
    }

    @Test
    fun `cover before the first entry gives null`() {
        assertNull(epub("OEBPS/cubierta.xhtml"))
    }

    @Test
    fun `file outside toc and reading order gives null`() {
        assertNull(epub("OEBPS/desconocido.xhtml"))
    }

    @Test
    fun `empty toc gives null`() {
        assertNull(findCurrentTocIndex(emptyList(), ReaderLocation("a.xhtml"), listOf("a.xhtml")))
    }

    // --- PDF -------------------------------------------------------------------

    private val pdfToc = listOf(
        entry("libro.pdf#page=3"),
        entry("libro.pdf#page=3", level = 1),
        entry("libro.pdf#page=10", level = 1),
        entry("libro.pdf#page=20"),
    )

    private fun pdf(position: Int?, fragments: List<String> = emptyList()) =
        findCurrentTocIndex(pdfToc, ReaderLocation("libro.pdf", fragments, position), listOf("libro.pdf"))

    @Test
    fun `pdf picks the entry with the highest page not after the current one`() {
        assertEquals(2, pdf(10))
        assertEquals(2, pdf(15))
        assertEquals(3, pdf(20))
        assertEquals(3, pdf(500))
    }

    @Test
    fun `pdf tie on the same page picks the deepest entry`() {
        assertEquals(1, pdf(3))
        assertEquals(1, pdf(9))
    }

    @Test
    fun `pdf before the first entry gives null`() {
        assertNull(pdf(1))
        assertNull(pdf(2))
    }

    @Test
    fun `pdf uses the page fragment when there is no position`() {
        assertEquals(3, pdf(position = null, fragments = listOf("page=25")))
        assertNull(pdf(position = null))
    }
}
