package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.Bookmark
import com.ereaderjf.domain.model.Highlight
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
 * @param bookmarks marcadores ordenados por posición en el libro.
 * @param currentPageBookmarked la página actual tiene al menos un marcador
 *        (icono relleno en la barra).
 */
data class ReaderNavigationUiState(
    val entries: List<TocEntry> = emptyList(),
    val currentIndex: Int? = null,
    val chapterTitle: String? = null,
    val percent: Int? = null,
    val page: Int? = null,
    val pageCount: Int = 0,
    val bookmarks: List<BookmarkUiItem> = emptyList(),
    val currentPageBookmarked: Boolean = false,
)

/**
 * Un marcador listo para la lista.
 *
 * @param percent porcentaje del libro guardado al crearlo; `null` si no se sabía.
 * @param isOnCurrentPage resaltado en la lista y relleno en la barra.
 */
data class BookmarkUiItem(
    val bookmark: Bookmark,
    val percent: Int?,
    val isOnCurrentPage: Boolean,
)

/**
 * Un resaltado listo para la lista y el editor.
 *
 * @param text texto resaltado ya recortado (`highlightPreviewText`).
 * @param chapterTitle capítulo, calculado con el índice a partir de su posición.
 */
data class HighlightUiItem(
    val highlight: Highlight,
    val text: String,
    val chapterTitle: String?,
)
