package com.ereaderjf.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.ereaderjf.data.local.BookmarkDao
import com.ereaderjf.data.local.BookmarkEntity
import com.ereaderjf.domain.model.Bookmark
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Marcadores de los libros. Al borrar un libro, sus marcadores se borran solos
 * (`ON DELETE CASCADE`).
 */
class BookmarkRepository(
    private val dao: BookmarkDao,
) {

    /** Sin orden: la posición en el libro la ordena `sortedByBookPosition`. */
    fun observe(bookId: Long): Flow<List<Bookmark>> =
        dao.observeForBook(bookId).map { list -> list.map { it.toDomain() } }

    suspend fun add(
        bookId: Long,
        locatorJson: String,
        chapterTitle: String?,
        progression: Double?,
    ) {
        insertIgnoringDeletedBook(
            BookmarkEntity(
                bookId = bookId,
                locatorJson = locatorJson,
                chapterTitle = chapterTitle,
                progression = progression,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    /** "Deshacer": vuelve a insertar los marcadores borrados con su mismo `id`. */
    suspend fun restore(bookmarks: List<Bookmark>) {
        bookmarks.forEach { insertIgnoringDeletedBook(it.toEntity()) }
    }

    suspend fun delete(bookmarks: List<Bookmark>) {
        if (bookmarks.isEmpty()) return
        dao.deleteByIds(bookmarks.map { it.id })
    }

    /**
     * Si el libro se acaba de borrar, la clave foránea rechaza la fila: no hay
     * nada que guardar, y la excepción no debe tumbar la app desde
     * `applicationScope` (igual que en los ajustes por libro).
     */
    private suspend fun insertIgnoringDeletedBook(entity: BookmarkEntity) {
        try {
            dao.insert(entity)
        } catch (e: SQLiteConstraintException) {
            // El libro ya no existe: se ignora a propósito.
        }
    }
}
