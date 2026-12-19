package com.ereaderjf.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Ajustes de lectura propios de un libro (desde la v3 de la base de datos).
 *
 * - Que exista la fila significa "este libro tiene ajustes propios"; se usa
 *   la fila completa. Sin fila, el libro usa los ajustes generales.
 * - `null` en [fontFamily], [lineHeight] o [textAlign] es "Original" (el del
 *   libro), no "heredar del general".
 * - El tema no está aquí: es siempre global.
 * - Los enums se guardan por nombre como `String` y se leen con `fromName`,
 *   que convierte un valor desconocido en el valor por defecto en vez de fallar.
 *
 * `ON DELETE CASCADE`: al borrar el libro de `books`, SQLite borra esta fila.
 * `bookId` es la clave primaria, que ya sirve de índice para la clave foránea.
 */
@Entity(
    tableName = "book_reader_settings",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class BookReaderSettingsEntity(
    @PrimaryKey
    val bookId: Long,
    val fontSize: Double,
    val fontFamily: String?,
    val lineHeight: Double?,
    val pageMargins: String,
    val textAlign: String?,
    val readingMode: String,
    val pdfScrollAxis: String,
    /**
     * Desde la v5. `defaultValue = "1"` debe coincidir con el `DEFAULT 1` de la
     * migración: Room compara también el valor por defecto al validar.
     */
    @ColumnInfo(defaultValue = "1")
    val pdfApplyTheme: Boolean = true,
    /**
     * Desde la v6. `defaultValue` debe coincidir con el `DEFAULT` de la
     * migración (`'LEFT_TO_RIGHT'`).
     */
    @ColumnInfo(defaultValue = "LEFT_TO_RIGHT")
    val comicReadingDirection: String = "LEFT_TO_RIGHT",
)
