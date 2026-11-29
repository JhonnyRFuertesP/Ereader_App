package com.ereaderjf.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    /** Sin orden: la posición en el libro la ordena la lógica pura. */
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId")
    fun observeForBook(bookId: Long): Flow<List<BookmarkEntity>>

    /**
     * `REPLACE` permite "Deshacer": se vuelve a insertar la fila borrada con
     * su mismo `id`. Para un marcador nuevo `id = 0` y Room lo genera.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}
