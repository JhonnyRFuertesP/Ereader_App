package com.ereaderjf.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Resaltado de un libro EPUB (desde la v4 de la base de datos).
 *
 * - [locatorJson]: `Locator` de la selección, que incluye el texto resaltado.
 * - [color]: nombre del enum `HighlightColor`; se lee con `fromName` (valor
 *   desconocido → amarillo, sin fallar).
 * - [note]: nota del usuario; `null` si no tiene.
 *
 * Índice en `bookId` por el mismo motivo que en `bookmarks`.
 */
@Entity(
    tableName = "highlights",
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
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val bookId: Long,
    val locatorJson: String,
    val color: String,
    val note: String?,
    val createdAt: Long,
)
