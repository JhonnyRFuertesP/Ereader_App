package com.ereaderjf.domain.model

import java.text.Collator
import java.util.Locale

/**
 * Órdenes posibles de la biblioteca. Se guarda el nombre del enum en DataStore.
 */
enum class LibrarySortOrder {
    RECENTLY_READ,
    RECENTLY_ADDED,
    TITLE;

    companion object {
        val DEFAULT = RECENTLY_READ

        /** Nombre guardado → orden; si no se reconoce (o es null), el de por defecto. */
        fun fromName(name: String?): LibrarySortOrder =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Devuelve los libros ordenados según [order].
 *
 * - [LibrarySortOrder.RECENTLY_READ]: abiertos primero (el más reciente
 *   arriba); los nunca abiertos al final, del más nuevo al más antiguo.
 * - [LibrarySortOrder.RECENTLY_ADDED]: el más nuevo arriba.
 * - [LibrarySortOrder.TITLE]: A-Z según el idioma ([Collator]), para que
 *   "Ábaco" vaya con la A y no detrás de la Z, y sin distinguir mayúsculas.
 *
 * El último criterio es siempre el `id`: así dos libros "iguales" no cambian
 * de sitio entre una recomposición y otra.
 */
fun List<Book>.sortedFor(
    order: LibrarySortOrder,
    locale: Locale = Locale.getDefault(),
): List<Book> {
    val comparator: Comparator<Book> = when (order) {
        LibrarySortOrder.RECENTLY_READ ->
            // nullsLast + reverseOrder: los null siempre al final, el resto de
            // mayor a menor (más reciente primero).
            compareBy<Book, Long?>(nullsLast(reverseOrder())) { it.lastOpenedAt }
                .thenByDescending { it.dateAdded }

        LibrarySortOrder.RECENTLY_ADDED ->
            compareByDescending { it.dateAdded }

        LibrarySortOrder.TITLE -> {
            // SECONDARY: ignora mayúsculas pero no acentos ("Él" va tras "El").
            val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
            compareBy(collator) { it.title }
        }
    }
    return sortedWith(comparator.thenBy { it.id })
}
