package com.ereaderjf.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Marcador de un libro (desde la v4 de la base de datos).
 *
 * - [locatorJson]: `Locator` de Readium serializado, como la posición de lectura.
 * - [chapterTitle]: capítulo en el momento de crearlo, para mostrarlo en la lista.
 * - [progression]: `totalProgression` (0..1) para mostrar el porcentaje;
 *   `null` si Readium no la daba.
 *
 * `bookId` NO es la clave primaria, así que necesita su propio índice: sin él
 * Room avisa de que cada borrado en `books` recorrería la tabla entera para
 * aplicar el `ON DELETE CASCADE`. El índice también acelera "marcadores de
 * este libro".
 */
@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["bookId"])],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val bookId: Long,
    val locatorJson: String,
    val chapterTitle: String?,
    val progression: Double?,
    val createdAt: Long,
)
