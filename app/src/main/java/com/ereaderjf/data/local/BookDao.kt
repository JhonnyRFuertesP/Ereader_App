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

    /**
     * Los más recientes primero. El `Flow` hace que la biblioteca se actualice
     * sola cuando el importador inserta un libro.
     */
    @Query("SELECT * FROM books ORDER BY dateAdded DESC")
    fun observeAll(): Flow<List<BookEntity>>
}
