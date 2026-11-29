package com.ereaderjf.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BookReaderSettingsDao {

    /** Emite `null` mientras el libro no tenga ajustes propios. */
    @Query("SELECT * FROM book_reader_settings WHERE bookId = :bookId")
    fun observe(bookId: Long): Flow<BookReaderSettingsEntity?>

    @Query("SELECT * FROM book_reader_settings WHERE bookId = :bookId")
    suspend fun get(bookId: Long): BookReaderSettingsEntity?

    /** Inserta la fila o la sustituye entera si ya existía. */
    @Upsert
    suspend fun save(settings: BookReaderSettingsEntity)

    @Query("DELETE FROM book_reader_settings WHERE bookId = :bookId")
    suspend fun delete(bookId: Long)
}
