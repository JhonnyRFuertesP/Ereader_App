package com.ereaderjf.data.repository

import android.net.Uri
import com.ereaderjf.data.local.BookDao
import com.ereaderjf.domain.model.Book
import com.ereaderjf.reader.BookImporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Única puerta de acceso a los libros para la UI.
 *
 * Expone modelos de `domain` y delega la importación en [BookImporter], que es
 * quien habla con Readium y con el sistema de archivos.
 */
class BookRepository(
    private val bookDao: BookDao,
    private val importer: BookImporter,
) {

    val books: Flow<List<Book>> = bookDao.observeAll()
        .map { entities -> entities.map { it.toDomain() } }

    suspend fun findById(bookId: Long): Book? = bookDao.findById(bookId)?.toDomain()

    suspend fun importBook(uri: Uri): Result<Book> = importer.import(uri)

    suspend fun saveReadingPosition(bookId: Long, locatorJson: String, progress: Float) {
        bookDao.updateReadingPosition(bookId, locatorJson, progress)
    }
}
