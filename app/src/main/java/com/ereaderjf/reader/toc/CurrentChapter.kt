package com.ereaderjf.reader.toc

import java.io.ByteArrayOutputStream

/**
 * Posición del lector reducida a lo que hace falta para encontrar el
 * capítulo, comparar páginas (marcadores) u ordenar. Se construye desde el
 * `Locator` de Readium: `href = locator.href.toString()`,
 * `fragments = locator.locations.fragments`, `position = locator.locations.position`,
 * `progression = locator.locations.progression` (dentro del recurso, 0..1).
 */
data class ReaderLocation(
    val href: String,
    val fragments: List<String> = emptyList(),
    val position: Int? = null,
    val progression: Double? = null,
)

/**
 * Deja solo la ruta del href, de forma comparable:
 * - quita `#ancla` y `?query`;
 * - decodifica `%20` y compañía (un lado puede venir codificado y el otro no);
 * - quita `/` y `./` iniciales y resuelve `.` y `..`.
 *
 * Así `OEBPS/Text/../cap1.xhtml#s2` y `/OEBPS/cap1.xhtml` dan lo mismo.
 */
fun normalizeHref(href: String): String {
    val path = percentDecode(href.substringBefore('#').substringBefore('?'))
    val segments = ArrayDeque<String>()
    for (segment in path.split('/')) {
        when (segment) {
            "", "." -> Unit
            ".." -> segments.removeLastOrNull()
            else -> segments.addLast(segment)
        }
    }
    return segments.joinToString("/")
}

/** El `#fragmento` del href (sin `#`), o `null` si no tiene. */
fun hrefFragment(href: String): String? =
    href.substringAfter('#', missingDelimiterValue = "")
        .takeIf { it.isNotBlank() }
        ?.let(::percentDecode)

/**
 * Página de un enlace de PDF (`archivo.pdf#page=12` → 12). Readium crea así
 * los enlaces del índice de los PDF. `null` si no es un enlace de página.
 */
fun pageFromHref(href: String): Int? =
    hrefFragment(href)?.let(::pageFromFragment)

/** `page=12` (o `page=12&zoom=…`) → 12. */
fun pageFromFragment(fragment: String): Int? =
    fragment.removePrefix("#")
        .split('&')
        .firstOrNull { it.startsWith("page=") }
        ?.removePrefix("page=")
        ?.toIntOrNull()
        ?.takeIf { it > 0 }

/**
 * Índice (en [entries]) del capítulo en el que está el lector, o `null` si no
 * se puede saber (por ejemplo, en la portada antes del primer capítulo).
 *
 * - **PDF** (entradas con `#page=N`): la de mayor página ≤ página actual. Si
 *   hay empate gana la última del árbol aplanado, que es la más profunda.
 * - **EPUB, mismo archivo**: si el locator trae un fragmento que coincide con
 *   el `#ancla` de una entrada, esa; si no, la primera entrada del archivo
 *   (normalmente el capítulo padre). En modo paginado Readium casi nunca da
 *   fragmentos, así que no se distingue entre secciones de un mismo archivo.
 * - **EPUB, archivo fuera del índice** (un capítulo partido en varios archivos
 *   y el índice solo enlaza el primero): la entrada del archivo más cercano
 *   anterior en [readingOrder]; si ese archivo tiene varias, la última.
 *
 * @param readingOrder hrefs de `publication.readingOrder`, en orden.
 */
fun findCurrentTocIndex(
    entries: List<TocEntry>,
    location: ReaderLocation,
    readingOrder: List<String>,
): Int? {
    if (entries.isEmpty()) return null

    val entryPages = entries.map { pageFromHref(it.href) }
    if (entryPages.any { it != null }) {
        val currentPage = location.position
            ?: location.fragments.firstNotNullOfOrNull(::pageFromFragment)
            ?: return null
        return entryPages
            .mapIndexedNotNull { index, page -> page?.let { index to it } }
            .filter { (_, page) -> page <= currentPage }
            .maxWithOrNull(compareBy<Pair<Int, Int>> { it.second }.thenBy { it.first })
            ?.first
    }

    val currentPath = normalizeHref(location.href)
    val entryPaths = entries.map { normalizeHref(it.href) }

    val sameFile = entries.indices.filter { entryPaths[it] == currentPath }
    if (sameFile.isNotEmpty()) {
        val fragments = location.fragments.map { percentDecode(it.removePrefix("#")) }
        return sameFile.firstOrNull { hrefFragment(entries[it].href) in fragments }
            ?: sameFile.first()
    }

    val orderPaths = readingOrder.map(::normalizeHref)
    val currentOrder = orderPaths.indexOf(currentPath)
    if (currentOrder < 0) return null

    return entries.indices
        .map { it to orderPaths.indexOf(entryPaths[it]) }
        .filter { (_, order) -> order in 0..currentOrder }
        .maxWithOrNull(compareBy<Pair<Int, Int>> { it.second }.thenBy { it.first })
        ?.first
}

/**
 * Decodifica secuencias `%XX` como UTF-8. Una secuencia mal formada se deja
 * tal cual en vez de fallar: un href raro no debe romper el lector.
 *
 * No se usa `URLDecoder` porque convierte `+` en espacio (eso es de
 * formularios, no de rutas) y lanza excepción con `%` sueltos.
 */
internal fun percentDecode(text: String): String {
    if ('%' !in text) return text
    val bytes = ByteArrayOutputStream()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        // Se comprueba que sean dos dígitos hexadecimales: toIntOrNull(16)
        // aceptaría también un signo ("%+1").
        val hex = if (c == '%' && i + 2 < text.length && text[i + 1].isHexDigit() && text[i + 2].isHexDigit()) {
            text.substring(i + 1, i + 3).toInt(16)
        } else {
            null
        }
        if (hex != null) {
            bytes.write(hex)
            i += 3
        } else {
            bytes.write(c.toString().toByteArray(Charsets.UTF_8))
            i += 1
        }
    }
    return bytes.toString(Charsets.UTF_8.name())
}

private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
