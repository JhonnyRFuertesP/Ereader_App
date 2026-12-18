package com.ereaderjf.ui.reader

import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.domain.model.PdfSmoothScrollPolicy
import com.ereaderjf.domain.model.movedByUser
import com.ereaderjf.domain.model.pdfScrollEnded
import com.ereaderjf.domain.model.scrollStep
import com.github.barteksc.pdfviewer.PDFView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Desplazamiento suave de un PDF en eje vertical, moviendo el visor
 * (`PDFView` de AndroidPdfViewer, el que usa Readium por dentro) solo con su
 * API pública:
 *
 * - `moveRelativeTo` en cada fotograma: mueve, pero NO recalcula la página
 *   ni carga las zonas nuevas (solo redibuja).
 * - `setPositionOffset(positionOffset, false)` cada
 *   [PdfSmoothScrollPolicy.PAGE_UPDATE_INTERVAL_MS]: deja la posición igual
 *   y llama a `loadPageByOffset()`, que avisa del cambio de página (Readium
 *   actualiza `currentLocator`: barra, capítulo y guardado) y carga las zonas
 *   nuevas (`loadPages()`), para que no se vean en blanco o borrosas.
 *
 * Es el mismo camino que sigue el visor al desplazar con el dedo, así que el
 * coste por fotograma es el de un arrastre normal (también con el filtro de
 * tema activo).
 */
class PdfSmoothScroller(
    private val pdfView: PDFView,
    private val density: Float,
) : SmoothScroller {

    /** Vertical y con algo que desplazar. */
    val canScroll: Boolean get() = pdfView.isSwipeVertical && !pdfView.documentFitsView()

    /**
     * Avanza hasta que se cancele la corrutina, el usuario mueva el documento
     * ([onUserMoved]) o se llegue al final ([onReachedEnd]).
     *
     * La velocidad es la misma escala que el EPUB continuo, en dp/s; aquí se
     * pasa a píxeles reales con la densidad de pantalla.
     */
    override suspend fun run(speed: Int, onUserMoved: () -> Unit, onReachedEnd: () -> Unit) {
        pdfView.stopFling()
        val pixelsPerSecond = AutoAdvanceSpeed.scrollPixelsPerSecond(speed) * density

        var carry = 0.0
        var lastFrameNanos = awaitFrame()
        var lastPageUpdateNanos = lastFrameNanos
        var expectedOffset = pdfView.currentYOffset.toDouble()

        while (true) {
            val frameNanos = awaitFrame()
            val dtMs = (frameNanos - lastFrameNanos) / 1_000_000.0
            lastFrameNanos = frameNanos

            // ¿Lo movió alguien más (dedo, pellizco) desde el último fotograma?
            val before = pdfView.currentYOffset.toDouble()
            if (movedByUser(expectedOffset, before)) {
                onUserMoved()
                return
            }

            val step = scrollStep(carry, pixelsPerSecond, dtMs)
            carry = step.carry
            var after = before
            if (step.pixels > 0) {
                // Hacia abajo en el documento = desplazamiento más negativo.
                pdfView.moveRelativeTo(0f, -step.pixels.toFloat())
                after = pdfView.currentYOffset.toDouble()
                if (pdfScrollEnded(before, after, step.pixels, pdfView.positionOffset)) {
                    updatePage()
                    onReachedEnd()
                    return
                }
            }
            expectedOffset = after

            if ((frameNanos - lastPageUpdateNanos) / 1_000_000 >= PdfSmoothScrollPolicy.PAGE_UPDATE_INTERVAL_MS) {
                updatePage()
                lastPageUpdateNanos = frameNanos
                // El paso por la fracción Float puede mover algún píxel: la
                // referencia es lo que quedó de verdad.
                expectedOffset = pdfView.currentYOffset.toDouble()
            }
        }
    }

    /** Página actual + zonas nuevas, sin mover (ver la descripción de la clase). */
    private fun updatePage() {
        pdfView.setPositionOffset(pdfView.positionOffset, false)
    }

    /**
     * Espera al próximo fotograma y devuelve su hora (ns). Así el avance usa
     * el tiempo real entre fotogramas y va al ritmo de la pantalla.
     */
    private suspend fun awaitFrame(): Long = suspendCancellableCoroutine { continuation ->
        val callback = Choreographer.FrameCallback { frameTimeNanos -> continuation.resume(frameTimeNanos) }
        val choreographer = Choreographer.getInstance()
        choreographer.postFrameCallback(callback)
        continuation.invokeOnCancellation { choreographer.removeFrameCallback(callback) }
    }

    companion object {
        /**
         * Busca el visor dentro de la vista del navigator PDF de Readium.
         * `null` si no está (p. ej. si Readium cambia cómo lo construye): el
         * avance vuelve entonces a pasar de página por tiempo.
         */
        fun findPdfView(root: View): PDFView? {
            if (root is PDFView) return root
            if (root !is ViewGroup) return null
            for (index in 0 until root.childCount) {
                findPdfView(root.getChildAt(index))?.let { return it }
            }
            return null
        }
    }
}
