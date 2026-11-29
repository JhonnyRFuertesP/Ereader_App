package com.ereaderjf.data.repository

import com.ereaderjf.data.local.BookmarkEntity
import com.ereaderjf.domain.model.Bookmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookmarkMappersTest {

    private val bookmark = Bookmark(
        id = 4,
        bookId = 9,
        locatorJson = """{"href":"c1.xhtml"}""",
        chapterTitle = "Capítulo 1",
        progression = 0.42,
        createdAt = 1_700_000_000_000,
    )

    @Test
    fun `round trip keeps every field including the id`() {
        assertEquals(bookmark, bookmark.toEntity().toDomain())
    }

    @Test
    fun `blank chapter title is read as null`() {
        val entity = bookmark.toEntity().copy(chapterTitle = "   ")
        assertNull(entity.toDomain().chapterTitle)
    }

    @Test
    fun `odd progression values are made safe`() {
        fun read(progression: Double?) = bookmark.toEntity().copy(progression = progression).toDomain().progression
        assertEquals(1.0, read(2.5))
        assertEquals(0.0, read(-0.1))
        assertNull(read(Double.NaN))
        assertNull(read(null))
    }

    @Test
    fun `new bookmark keeps id zero so room generates it`() {
        val entity = BookmarkEntity(
            bookId = 1,
            locatorJson = "{}",
            chapterTitle = null,
            progression = null,
            createdAt = 0,
        )
        assertEquals(0L, entity.id)
    }
}
