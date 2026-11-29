package com.ereaderjf.reader.toc

import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication

/**
 * Índice de una publicación preparado para el lector.
 *
 * [entries] (puras, para la UI y la lógica testeada) y [links] (de Readium,
 * para navegar) van en paralelo: `entries[i]` corresponde a `links[i]`.
 */
class ReaderToc(
    val entries: List<TocEntry>,
    val links: List<Link>,
    /** Hrefs de `readingOrder`, para [findCurrentTocIndex]. */
    val readingOrder: List<String>,
)

/**
 * `tableOfContents` ya está en memoria tras abrir la publicación, así que esto
 * es barato (no lee el archivo ni calcula posiciones).
 */
fun Publication.readerToc(): ReaderToc {
    val flat = flattenTree(tableOfContents) { it.children }
    return ReaderToc(
        entries = flat.map { (link, level) ->
            TocEntry(
                title = link.title?.trim()?.takeIf { it.isNotEmpty() },
                href = link.href.toString(),
                level = level,
            )
        },
        links = flat.map { it.node },
        readingOrder = readingOrder.map { it.href.toString() },
    )
}

/** Locator de Readium → posición pura que entiende [findCurrentTocIndex]. */
fun Locator.toReaderLocation(): ReaderLocation = ReaderLocation(
    href = href.toString(),
    fragments = locations.fragments,
    position = locations.position,
    progression = locations.progression,
)
