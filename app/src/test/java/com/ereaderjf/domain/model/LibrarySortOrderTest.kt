package com.ereaderjf.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LibrarySortOrderTest {

    private fun book(
        id: Long,
        title: String = "Libro $id",
        dateAdded: Long = 0,
        lastOpenedAt: Long? = null,
    ) = Book(
        id = id,
        title = title,
        author = "",
        format = BookFormat.EPUB,
        filePath = "",
        coverPath = null,
        fileHash = "hash-$id",
        dateAdded = dateAdded,
        lastOpenedAt = lastOpenedAt,
    )

    private fun List<Book>.ids() = map { it.id }

    @Test
    fun `recently read puts opened books first, most recent on top`() {
        val books = listOf(
            book(1, lastOpenedAt = 100),
            book(2, lastOpenedAt = 300),
            book(3, lastOpenedAt = 200),
        )
        assertEquals(listOf(2L, 3L, 1L), books.sortedFor(LibrarySortOrder.RECENTLY_READ).ids())
    }

    @Test
    fun `recently read puts never opened books last, newest first`() {
        val books = listOf(
            book(1, dateAdded = 10, lastOpenedAt = null),
            book(2, dateAdded = 30, lastOpenedAt = null),
            book(3, dateAdded = 1, lastOpenedAt = 5),
            book(4, dateAdded = 20, lastOpenedAt = null),
        )
        assertEquals(
            listOf(3L, 2L, 4L, 1L),
            books.sortedFor(LibrarySortOrder.RECENTLY_READ).ids(),
        )
    }

    @Test
    fun `never opened book added today still goes after an old opened one`() {
        val books = listOf(
            book(1, dateAdded = 1_000_000, lastOpenedAt = null),
            book(2, dateAdded = 1, lastOpenedAt = 2),
        )
        assertEquals(listOf(2L, 1L), books.sortedFor(LibrarySortOrder.RECENTLY_READ).ids())
    }

    @Test
    fun `recently added puts newest first`() {
        val books = listOf(book(1, dateAdded = 10), book(2, dateAdded = 30), book(3, dateAdded = 20))
        assertEquals(listOf(2L, 3L, 1L), books.sortedFor(LibrarySortOrder.RECENTLY_ADDED).ids())
    }

    @Test
    fun `title order ignores case and keeps accented letters with their base letter`() {
        val books = listOf(
            book(1, title = "zorro"),
            book(2, title = "Ábaco"),
            book(3, title = "barco"),
            book(4, title = "Árbol"),
        )
        assertEquals(
            listOf(2L, 4L, 3L, 1L),
            books.sortedFor(LibrarySortOrder.TITLE, Locale.forLanguageTag("es-ES")).ids(),
        )
    }

    @Test
    fun `ties are broken by id so the order is stable`() {
        val books = listOf(book(3, title = "Igual"), book(1, title = "Igual"), book(2, title = "Igual"))
        assertEquals(listOf(1L, 2L, 3L), books.sortedFor(LibrarySortOrder.TITLE).ids())
        assertEquals(listOf(1L, 2L, 3L), books.sortedFor(LibrarySortOrder.RECENTLY_ADDED).ids())
        assertEquals(listOf(1L, 2L, 3L), books.sortedFor(LibrarySortOrder.RECENTLY_READ).ids())
    }

    @Test
    fun `empty list stays empty`() {
        assertEquals(emptyList<Book>(), emptyList<Book>().sortedFor(LibrarySortOrder.TITLE))
    }

    @Test
    fun `unknown names fall back to recently read`() {
        assertEquals(LibrarySortOrder.TITLE, LibrarySortOrder.fromName("TITLE"))
        assertEquals(LibrarySortOrder.RECENTLY_READ, LibrarySortOrder.fromName("BY_AUTHOR"))
        assertEquals(LibrarySortOrder.RECENTLY_READ, LibrarySortOrder.fromName(null))
    }
}
