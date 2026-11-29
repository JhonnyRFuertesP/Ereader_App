package com.ereaderjf.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    /**
     * Devuelve el id autogenerado. El índice único de `fileHash` hace que
     * insertar un duplicado lance una excepción de constraint.
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(book: BookEntity): Long

    @Query("SELECT * FROM books WHERE fileHash = :fileHash LIMIT 1")
    suspend fun findByHash(fileHash: String): BookEntity?

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): BookEntity?

    /**
     * Guarda la posición de lectura. El porcentaje se deriva de
     * `totalProgression` y se escribe a la vez para que la biblioteca no tenga
     * que abrir la publicación solo para mostrarlo.
     */
    @Query("UPDATE books SET lastLocatorJson = :locatorJson, progress = :progress WHERE id = :id")
    suspend fun updateReadingPosition(id: Long, locatorJson: String, progress: Float)

    @Query("UPDATE books SET lastOpenedAt = :openedAt WHERE id = :id")
    suspend fun updateLastOpenedAt(id: Long, openedAt: Long)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * Los más recientes primero. El `Flow` hace que la biblioteca se actualice
     * sola cuando el importador inserta un libro.
     */
    @Query("SELECT * FROM books ORDER BY dateAdded DESC")
    fun observeAll(): Flow<List<BookEntity>>
}
