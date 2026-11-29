package com.ereaderjf.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ereaderjf.domain.model.BookFormat

/**
 * Fila de la tabla de libros.
 *
 * `fileHash` tiene índice único: es la garantía a nivel de base de datos de que
 * no se importa dos veces el mismo archivo, incluso si dos importaciones
 * coinciden en el tiempo.
 */
@Entity(
    tableName = "books",
    indices = [Index(value = ["fileHash"], unique = true)],
)
data class BookEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val author: String,
    val format: BookFormat,
    val filePath: String,
    val coverPath: String?,
    val fileHash: String,
    val dateAdded: Long,
    val lastLocatorJson: String?,
    val progress: Float = 0f,
    /** Última vez que se abrió (epoch ms); `null` si nunca se ha abierto. Desde la v2. */
    val lastOpenedAt: Long? = null,
)
