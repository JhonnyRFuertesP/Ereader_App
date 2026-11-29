package com.ereaderjf.data.repository

import com.ereaderjf.data.local.BookEntity
import com.ereaderjf.domain.model.Book
import com.ereaderjf.domain.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class BookMappersTest {

    @Test
    fun toDomain_copiesAllFields() {
        val entity = BookEntity(
            id = 7,
            title = "Título",
            author = "Autor",
            format = BookFormat.PDF,
            filePath = "/data/books/a.pdf",
            coverPath = "/data/covers/a.jpg",
            fileHash = "abc123",
            dateAdded = 1_700_000_000_000,
            lastLocatorJson = """{"href":"chapter1"}""",
            progress = 0.25f,
            lastOpenedAt = 1_700_000_500_000,
        )

        assertEquals(
            Book(
                id = 7,
                title = "Título",
                author = "Autor",
                format = BookFormat.PDF,
                filePath = "/data/books/a.pdf",
                coverPath = "/data/covers/a.jpg",
                fileHash = "abc123",
                dateAdded = 1_700_000_000_000,
                lastLocatorJson = """{"href":"chapter1"}""",
                progress = 0.25f,
                lastOpenedAt = 1_700_000_500_000,
            ),
            entity.toDomain(),
        )
    }
}
