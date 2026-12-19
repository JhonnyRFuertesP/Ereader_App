package com.ereaderjf.domain.model

/**
 * Formatos que el importador acepta por ahora.
 *
 * Room guarda el nombre del enum como texto, así que añadir un formato nuevo
 * no obliga a cambiar el esquema.
 */
enum class BookFormat {
    EPUB,
    PDF,

    /** Cómic o manga: un ZIP de imágenes (una por página). */
    CBZ,
}

/**
 * Formatos con páginas fijas (PDF y CBZ): la posición es una página
 * (`locations.position`), hay lista de páginas y "Página X de Y".
 */
val BookFormat.hasFixedPages: Boolean
    get() = this == BookFormat.PDF || this == BookFormat.CBZ

/**
 * Modelo de libro que usa la UI. No depende de Android ni de Room.
 */
data class Book(
    val id: Long,
    val title: String,
    val author: String,
    val format: BookFormat,
    val filePath: String,
    val coverPath: String?,
    val fileHash: String,
    val dateAdded: Long,
    val lastLocatorJson: String? = null,
    val progress: Float = 0f,
    /** Última vez que se abrió (epoch ms); `null` si nunca se ha abierto. */
    val lastOpenedAt: Long? = null,
)
