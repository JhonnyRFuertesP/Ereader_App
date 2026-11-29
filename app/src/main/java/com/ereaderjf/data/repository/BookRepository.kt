package com.ereaderjf.data.repository

import android.net.Uri
import com.ereaderjf.data.local.BookDao
import com.ereaderjf.domain.model.Book
import com.ereaderjf.reader.BookImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Única puerta de acceso a los libros para la UI.
 *
 * Expone modelos de `domain` y delega la importación en [BookImporter], que es
 * quien habla con Readium y con el sistema de archivos.
 */
class BookRepository(
    private val bookDao: BookDao,
    private val importer: BookImporter,
    private val booksDir: File,
    private val coversDir: File,
) {

    val books: Flow<List<Book>> = bookDao.observeAll()
        .map { entities -> entities.map { it.toDomain() } }

    suspend fun findById(bookId: Long): Book? = bookDao.findById(bookId)?.toDomain()

    suspend fun importBook(uri: Uri): Result<Book> = importer.import(uri)

    /** Marca el libro como abierto ahora (orden "Leídos recientemente"). */
    suspend fun markOpened(bookId: Long) {
        bookDao.updateLastOpenedAt(bookId, System.currentTimeMillis())
    }

    /**
     * Borra el libro: primero la fila y después sus archivos.
     *
     * En ese orden, si falla el borrado de un archivo queda como mucho un
     * archivo huérfano (inofensivo), nunca una fila que apunte a un archivo
     * que ya no existe. Devuelve `false` si el libro no estaba.
     */
    suspend fun deleteBook(bookId: Long): Boolean {
        val book = bookDao.findById(bookId) ?: return false
        bookDao.deleteById(bookId)

        withContext(Dispatchers.IO) {
            deleteIfInside(book.filePath, booksDir)
            book.coverPath?.let { deleteIfInside(it, coversDir) }
        }
        return true
    }

    /**
     * Solo borra archivos que estén dentro de nuestra carpeta: es una red de
     * seguridad barata por si una ruta guardada estuviera mal.
     */
    private fun deleteIfInside(path: String, dir: File) {
        val file = File(path).canonicalFile
        if (file.parentFile == dir.canonicalFile) {
            file.delete()
        }
    }

    suspend fun saveReadingPosition(bookId: Long, locatorJson: String, progress: Float) {
        bookDao.updateReadingPosition(bookId, locatorJson, progress)
    }
}
