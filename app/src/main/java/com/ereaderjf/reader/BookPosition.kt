package com.ereaderjf.reader

import com.ereaderjf.reader.toc.ReaderLocation
import com.ereaderjf.reader.toc.normalizeHref
import com.ereaderjf.reader.toc.pageFromFragment
import kotlin.math.abs

/**
 * Tolerancia de progresión (dentro del recurso) para decir que dos
 * posiciones de un EPUB son "la misma página".
 *
 * Al volver a una página, Readium da exactamente la misma progresión (la mide
 * desde el inicio de la página); la tolerancia solo absorbe variaciones
 * mínimas. 0.005 = medio por ciento del capítulo: solo daría falsos positivos
 * en capítulos de más de ~200 páginas.
 *
 * Limitaciones conocidas: al cambiar el tamaño de letra los saltos de página
 * se mueven y el marcador puede dejar de coincidir con "su" página; en modo
 * continuo solo coincide muy cerca de la posición exacta.
 */
const val SAME_PAGE_PROGRESSION_TOLERANCE: Double = 0.005

/**
 * ¿[a] y [b] son la misma página?
 *
 * - PDF: misma página (`position`, o `#page=N` si falta).
 * - EPUB: mismo archivo y progresión a menos de [tolerance]. Si a alguna le
 *   falta la progresión, no se puede saber y se responde que no.
 */
fun isSamePage(
    a: ReaderLocation,
    b: ReaderLocation,
    isPdf: Boolean,
    tolerance: Double = SAME_PAGE_PROGRESSION_TOLERANCE,
): Boolean {
    if (isPdf) {
        val pageA = a.pdfPage() ?: return false
        return pageA == b.pdfPage()
    }
    if (normalizeHref(a.href) != normalizeHref(b.href)) return false
    val progressionA = a.progression ?: return false
    val progressionB = b.progression ?: return false
    // Margen mínimo para la coma flotante: 0.505 - 0.5 da 0.0050000000000000044,
    // y sin él el límite "inclusivo" fallaría justo en el borde.
    return abs(progressionA - progressionB) <= tolerance + FLOAT_EPSILON
}

private const val FLOAT_EPSILON = 1e-9

/**
 * Elementos (marcadores) que están en la página [current]. Los que no tienen
 * posición legible (`location` devuelve `null`) nunca coinciden.
 */
fun <T> itemsOnPage(
    items: List<T>,
    current: ReaderLocation,
    isPdf: Boolean,
    location: (T) -> ReaderLocation?,
): List<T> = items.filter { item ->
    location(item)?.let { isSamePage(it, current, isPdf) } ?: false
}

/**
 * Ordena por posición en el libro: primero por el archivo según
 * [readingOrder], después por progresión dentro del archivo y, si falta, por
 * página (PDF). Lo que no tiene posición legible, o un archivo que no está en
 * [readingOrder], va al final. Con empate se conserva el orden de entrada.
 *
 * No se usa solo `totalProgression` porque Readium no siempre la da.
 */
fun <T> sortedByBookPosition(
    items: List<T>,
    readingOrder: List<String>,
    location: (T) -> ReaderLocation?,
): List<T> {
    val orderIndex = readingOrder.map(::normalizeHref)
        .withIndex()
        .associate { (index, href) -> href to index }

    // Sin archivo conocido no hay posición en el libro: tampoco se mira su
    // progresión ni su página, así esos elementos quedan al final en el orden
    // en que llegaron (`sortedWith` es estable).
    fun key(item: T): BookPositionKey? {
        val itemLocation = location(item) ?: return null
        val index = orderIndex[normalizeHref(itemLocation.href)] ?: return null
        return BookPositionKey(index, itemLocation.progression, itemLocation.pdfPage())
    }

    return items.sortedWith(
        compareBy<T, BookPositionKey?>(nullsLast()) { key(it) },
    )
}

private data class BookPositionKey(
    val resourceIndex: Int,
    val progression: Double?,
    val page: Int?,
) : Comparable<BookPositionKey> {
    override fun compareTo(other: BookPositionKey): Int =
        compareValuesBy(
            this,
            other,
            { it.resourceIndex },
            { it.progression ?: Double.MAX_VALUE },
            { it.page ?: Int.MAX_VALUE },
        )
}

/**
 * ¿[currentHref] es el último archivo de [readingOrder]? Lo usa el avance
 * automático en EPUB continuo: al llegar al final del último capítulo hay que
 * pausar, porque `goForward()` de Readium devuelve `true` aunque no avance.
 */
fun isLastResource(currentHref: String, readingOrder: List<String>): Boolean {
    val last = readingOrder.lastOrNull() ?: return true
    return normalizeHref(currentHref) == normalizeHref(last)
}

private fun ReaderLocation.pdfPage(): Int? =
    position ?: fragments.firstNotNullOfOrNull(::pageFromFragment)
