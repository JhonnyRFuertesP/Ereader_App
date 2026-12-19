package com.ereaderjf.ui.reader

import kotlinx.coroutines.flow.StateFlow
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator

/**
 * Lo mínimo que el código común del lector necesita de un visor: guardado de
 * posición, barra inferior, índice, marcadores y avance automático.
 *
 * Implementaciones: [ReadiumViewer] (navigators EPUB y PDF de Readium), la
 * del visor PDF de androidx.pdf (`ui/reader/pdfx/`) y la del visor de
 * cómics (`ui/reader/comic/`). La posición
 * es siempre un `Locator` de Readium, así los dos visores leen y guardan lo
 * mismo y se puede pasar de uno a otro sin perder el sitio.
 */
interface ReaderViewer {

    /** Posición actual; cambia al pasar de página o desplazarse. */
    val currentLocator: StateFlow<Locator>

    /**
     * Páginas fijas (PDF, CBZ): la posición es una página, así se comparan
     * páginas en marcadores y en el avance automático.
     */
    val hasFixedPages: Boolean

    fun go(locator: Locator, animated: Boolean = false): Boolean

    fun go(link: Link, animated: Boolean = false): Boolean

    /** Página siguiente (avance por tiempo). `false` si no pudo avanzar. */
    fun goForward(animated: Boolean): Boolean

    /**
     * Desplazamiento suave para el avance automático, si este visor lo admite
     * ahora mismo (EPUB continuo, PDF vertical). `null` = avanzar por páginas.
     */
    fun smoothScroller(): SmoothScroller?
}

/** Una forma de avanzar de forma continua. */
interface SmoothScroller {

    /**
     * Avanza hasta que se cancele la corrutina, el usuario mueva el contenido
     * ([onUserMoved]) o se llegue al final del libro ([onReachedEnd]).
     */
    suspend fun run(speed: Int, onUserMoved: () -> Unit, onReachedEnd: () -> Unit)

    /** Limpieza al pausar (p. ej. parar el bucle JS del EPUB). */
    suspend fun stop() = Unit
}
