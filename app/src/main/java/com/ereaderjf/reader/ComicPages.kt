package com.ereaderjf.reader

import com.ereaderjf.reader.toc.ReaderLocation
import com.ereaderjf.reader.toc.normalizeHref

/**
 * Página (índice desde 0) de un CBZ a la que apunta [location], o `null`.
 *
 * Cada imagen es un archivo del `readingOrder`, así que primero se busca por
 * href (sirve también para enlaces del índice, que no traen `position`). Si
 * no aparece, se usa `position` (1-based), siempre dentro de [pageCount].
 */
fun comicPageIndex(location: ReaderLocation, readingOrder: List<String>, pageCount: Int): Int? {
    val href = normalizeHref(location.href)
    val byHref = readingOrder.indexOfFirst { normalizeHref(it) == href }
    if (byHref in 0 until pageCount) return byHref
    val byPosition = location.position?.minus(1) ?: return null
    return byPosition.takeIf { it in 0 until pageCount }
}
