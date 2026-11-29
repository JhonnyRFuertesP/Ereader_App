package com.ereaderjf.domain.model

/**
 * Resaltado de un libro EPUB. Modelo puro: la posición (y el texto resaltado,
 * en `text.highlight`) van en el JSON del `Locator` de la selección, que la UI
 * decodifica cuando lo necesita.
 */
data class Highlight(
    val id: Long,
    val bookId: Long,
    val locatorJson: String,
    val color: HighlightColor,
    /** `null` si no tiene nota. */
    val note: String?,
    val createdAt: Long,
)

/** Una nota en blanco se guarda como "sin nota" (`null`); se quitan espacios sobrantes. */
fun normalizeNote(note: String?): String? = note?.trim()?.takeIf { it.isNotEmpty() }
