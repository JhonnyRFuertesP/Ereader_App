package com.ereaderjf.reader

import com.ereaderjf.reader.toc.ReaderLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComicPagesTest {

    private val pages = listOf("img/001.jpg", "img/002.jpg", "img/003%20b.jpg")

    @Test
    fun `href finds the page even without position`() {
        assertEquals(1, comicPageIndex(ReaderLocation(href = "img/002.jpg"), pages, pages.size))
        // Normalizado: ./ inicial y %20 decodificado.
        assertEquals(2, comicPageIndex(ReaderLocation(href = "./img/003 b.jpg"), pages, pages.size))
    }

    @Test
    fun `href wins over position`() {
        assertEquals(0, comicPageIndex(ReaderLocation(href = "img/001.jpg", position = 3), pages, pages.size))
    }

    @Test
    fun `unknown href falls back to position inside the range`() {
        assertEquals(2, comicPageIndex(ReaderLocation(href = "otro.jpg", position = 3), pages, pages.size))
        assertNull(comicPageIndex(ReaderLocation(href = "otro.jpg", position = 4), pages, pages.size))
        assertNull(comicPageIndex(ReaderLocation(href = "otro.jpg", position = 0), pages, pages.size))
        assertNull(comicPageIndex(ReaderLocation(href = "otro.jpg"), pages, pages.size))
    }
}
