package com.ereaderjf.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.ereaderjf.data.local.BookReaderSettingsDao
import com.ereaderjf.domain.model.ReaderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Ajustes de lectura propios de cada libro (tabla `book_reader_settings`).
 *
 * `null` = el libro no tiene ajustes propios y usa los generales. Al borrar un
 * libro, sus ajustes se borran solos (`ON DELETE CASCADE`).
 */
class BookReaderSettingsRepository(
    private val dao: BookReaderSettingsDao,
) {

    fun observe(bookId: Long): Flow<ReaderSettings?> =
        dao.observe(bookId).map { it?.toDomain() }

    suspend fun get(bookId: Long): ReaderSettings? = dao.get(bookId)?.toDomain()

    /**
     * Guarda la fila completa (a partir de ahí el libro tiene ajustes propios).
     *
     * Si el libro se acaba de borrar, la clave foránea rechaza la fila: no hay
     * nada que guardar, y la excepción no debe tumbar la app desde
     * `applicationScope`.
     */
    suspend fun save(bookId: Long, settings: ReaderSettings) {
        try {
            dao.save(settings.toBookSettingsEntity(bookId))
        } catch (e: SQLiteConstraintException) {
            // El libro ya no existe: se ignora a propósito.
        }
    }

    /** "Usar ajustes generales": el libro deja de tener ajustes propios. */
    suspend fun delete(bookId: Long) {
        dao.delete(bookId)
    }
}
