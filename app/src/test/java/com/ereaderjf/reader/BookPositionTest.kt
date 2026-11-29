package com.ereaderjf.reader

import com.ereaderjf.reader.toc.ReaderLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPositionTest {

    private fun epub(href: String, progression: Double?) = ReaderLocation(href = href, progression = progression)
    private fun pdf(page: Int?, fragments: List<String> = emptyList()) =
        ReaderLocation(href = "libro.pdf", fragments = fragments, position = page)

    // --- isSamePage: EPUB ------------------------------------------------------

    @Test
    fun `epub same file and same progression is the same page`() {
        assertTrue(isSamePage(epub("OEBPS/c1.xhtml", 0.25), epub("OEBPS/c1.xhtml", 0.25), isPdf = false))
    }

    @Test
    fun `epub tolerance limits are inclusive`() {
        val base = epub("c1.xhtml", 0.5)
        assertTrue(isSamePage(base, epub("c1.xhtml", 0.505), isPdf = false))
        assertTrue(isSamePage(base, epub("c1.xhtml", 0.495), isPdf = false))
        assertFalse(isSamePage(base, epub("c1.xhtml", 0.5051), isPdf = false))
        assertFalse(isSamePage(base, epub("c1.xhtml", 0.4949), isPdf = false))
    }

    @Test
    fun `epub different file is never the same page`() {
        assertFalse(isSamePage(epub("c1.xhtml", 0.0), epub("c2.xhtml", 0.0), isPdf = false))
    }

    @Test
    fun `epub hrefs are normalized before comparing`() {
        assertTrue(isSamePage(epub("/OEBPS/Text/../c1.xhtml#s2", 0.1), epub("OEBPS/c1.xhtml", 0.1), isPdf = false))
    }

    @Test
    fun `epub without progression cannot be compared`() {
        assertFalse(isSamePage(epub("c1.xhtml", null), epub("c1.xhtml", null), isPdf = false))
        assertFalse(isSamePage(epub("c1.xhtml", 0.2), epub("c1.xhtml", null), isPdf = false))
    }

    // --- isSamePage: PDF -------------------------------------------------------

    @Test
    fun `pdf compares pages`() {
        assertTrue(isSamePage(pdf(12), pdf(12), isPdf = true))
        assertFalse(isSamePage(pdf(12), pdf(13), isPdf = true))
    }

    @Test
    fun `pdf uses the page fragment when position is missing`() {
        assertTrue(isSamePage(pdf(null, listOf("page=7")), pdf(7), isPdf = true))
        assertFalse(isSamePage(pdf(null), pdf(null), isPdf = true))
    }

    @Test
    fun `pdf ignores progression`() {
        val a = ReaderLocation("libro.pdf", position = 3, progression = 0.1)
        val b = ReaderLocation("libro.pdf", position = 3, progression = 0.9)
        assertTrue(isSamePage(a, b, isPdf = true))
    }

    // --- itemsOnPage -----------------------------------------------------------

    private data class Item(val name: String, val location: ReaderLocation?)

    @Test
    fun `items on page returns every match and skips unreadable ones`() {
        val items = listOf(
            Item("a", epub("c1.xhtml", 0.30)),
            Item("b", epub("c1.xhtml", 0.302)),
            Item("c", epub("c1.xhtml", 0.60)),
            Item("roto", null),
        )
        val onPage = itemsOnPage(items, epub("c1.xhtml", 0.30), isPdf = false) { it.location }
        assertEquals(listOf("a", "b"), onPage.map { it.name })
    }

    @Test
    fun `items on page is empty when nothing matches`() {
        val items = listOf(Item("a", epub("c2.xhtml", 0.3)))
        assertEquals(emptyList<Item>(), itemsOnPage(items, epub("c1.xhtml", 0.3), isPdf = false) { it.location })
    }

    // --- sortedByBookPosition --------------------------------------------------

    private val readingOrder = listOf("OEBPS/c1.xhtml", "OEBPS/c2.xhtml", "OEBPS/c3.xhtml")

    @Test
    fun `sort by reading order then progression`() {
        val items = listOf(
            Item("c3-inicio", epub("OEBPS/c3.xhtml", 0.0)),
            Item("c1-final", epub("OEBPS/c1.xhtml", 0.9)),
            Item("c2", epub("OEBPS/c2.xhtml", 0.5)),
            Item("c1-inicio", epub("OEBPS/c1.xhtml", 0.1)),
        )
        assertEquals(
            listOf("c1-inicio", "c1-final", "c2", "c3-inicio"),
            sortedByBookPosition(items, readingOrder) { it.location }.map { it.name },
        )
    }

    @Test
    fun `unreadable or unknown files go last keeping their order`() {
        val items = listOf(
            Item("roto", null),
            Item("fuera", epub("OEBPS/notas.xhtml", 0.0)),
            Item("c2", epub("OEBPS/c2.xhtml", 0.0)),
        )
        assertEquals(
            listOf("c2", "roto", "fuera"),
            sortedByBookPosition(items, readingOrder) { it.location }.map { it.name },
        )
    }

    @Test
    fun `pdf sorts by page when progression is missing`() {
        val items = listOf(Item("p9", pdf(9)), Item("p2", pdf(2)), Item("p5", pdf(null, listOf("page=5"))))
        assertEquals(
            listOf("p2", "p5", "p9"),
            sortedByBookPosition(items, listOf("libro.pdf")) { it.location }.map { it.name },
        )
    }

    // --- isLastResource --------------------------------------------------------

    @Test
    fun `last resource is detected with normalized hrefs`() {
        assertTrue(isLastResource("/OEBPS/Text/../c3.xhtml#fin", readingOrder))
        assertFalse(isLastResource("OEBPS/c2.xhtml", readingOrder))
    }

    @Test
    fun `empty reading order counts as last resource`() {
        assertTrue(isLastResource("c1.xhtml", emptyList()))
    }
}
