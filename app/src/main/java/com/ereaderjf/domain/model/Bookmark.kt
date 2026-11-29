package com.ereaderjf.domain.model

/**
 * Marcador de un libro. Modelo puro: la posición va como el JSON del
 * `Locator` de Readium (igual que la última posición de lectura) y la UI la
 * decodifica cuando la necesita.
 *
 * @param progression `totalProgression` (0..1) al crearlo, para mostrar el
 *        porcentaje; `null` si Readium no la daba.
 */
data class Bookmark(
    val id: Long,
    val bookId: Long,
    val locatorJson: String,
    val chapterTitle: String?,
    val progression: Double?,
    val createdAt: Long,
)
