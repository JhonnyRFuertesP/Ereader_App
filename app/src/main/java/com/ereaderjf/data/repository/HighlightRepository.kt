package com.ereaderjf.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.ereaderjf.data.local.HighlightDao
import com.ereaderjf.data.local.HighlightEntity
import com.ereaderjf.domain.model.Highlight
import com.ereaderjf.domain.model.HighlightColor
import com.ereaderjf.domain.model.normalizeNote
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Resaltados de los libros EPUB. Al borrar un libro, sus resaltados se borran
 * solos (`ON DELETE CASCADE`).
 */
class HighlightRepository(
    private val dao: HighlightDao,
) {

    /** Sin orden: la posición en el libro la ordena `sortedByBookPosition`. */
    fun observe(bookId: Long): Flow<List<Highlight>> =
        dao.observeForBook(bookId).map { list -> list.map { it.toDomain() } }

    suspend fun add(bookId: Long, locatorJson: String, color: HighlightColor) {
        insertIgnoringDeletedBook(
            HighlightEntity(
                bookId = bookId,
                locatorJson = locatorJson,
                color = color.name,
                note = null,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun setColor(id: Long, color: HighlightColor) {
        dao.updateColor(id, color.name)
    }

    /** Nota en blanco = quitar la nota. */
    suspend fun setNote(id: Long, note: String?) {
        dao.updateNote(id, normalizeNote(note))
    }

    suspend fun delete(highlight: Highlight) {
        dao.delete(highlight.id)
    }

    /** "Deshacer": vuelve a insertar el resaltado con su mismo `id`. */
    suspend fun restore(highlight: Highlight) {
        insertIgnoringDeletedBook(highlight.toEntity())
    }

    /**
     * Si el libro se acaba de borrar, la clave foránea rechaza la fila: no hay
     * nada que guardar, y la excepción no debe tumbar la app desde
     * `applicationScope` (igual que en marcadores y ajustes por libro).
     */
    private suspend fun insertIgnoringDeletedBook(entity: HighlightEntity) {
        try {
            dao.insert(entity)
        } catch (e: SQLiteConstraintException) {
            // El libro ya no existe: se ignora a propósito.
        }
    }
}
