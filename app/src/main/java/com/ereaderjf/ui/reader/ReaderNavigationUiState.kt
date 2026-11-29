package com.ereaderjf.ui.reader

import com.ereaderjf.reader.toc.TocEntry

/**
 * Lo que necesitan el panel del índice y la barra inferior de progreso.
 *
 * @param entries índice aplanado; vacío si el libro no tiene.
 * @param currentIndex entrada de [entries] en la que está el lector, o `null`.
 * @param chapterTitle título del capítulo actual (del índice o del locator).
 * @param percent porcentaje del libro (`totalProgression`); `null` si Readium no lo da.
 * @param page página actual (solo PDF).
 * @param pageCount total de páginas (solo PDF; 0 hasta que se calcula). También
 *        sirve para la lista de páginas de los PDF sin índice.
 */
data class ReaderNavigationUiState(
    val entries: List<TocEntry> = emptyList(),
    val currentIndex: Int? = null,
    val chapterTitle: String? = null,
    val percent: Int? = null,
    val page: Int? = null,
    val pageCount: Int = 0,
)
