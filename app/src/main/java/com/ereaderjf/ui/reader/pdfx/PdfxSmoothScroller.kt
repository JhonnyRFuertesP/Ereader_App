package com.ereaderjf.ui.reader.pdfx

import android.view.Choreographer
import androidx.pdf.view.PdfView
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.domain.model.movedByUser
import com.ereaderjf.domain.model.scrollStep
import com.ereaderjf.ui.reader.SmoothScroller
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Avance suave sobre `PdfView` de androidx.pdf. Es una `View` normal: basta
 * `scrollBy` por fotograma, y su listener de viewport actualiza la posición
 * (no hace falta forzar el cambio de página como con el visor de Readium).
 *
 * Misma lógica pura que el resto: tiempo real entre fotogramas, fracción de
 * píxel acumulada ([scrollStep]), velocidad en dp/s × densidad, y pausa si el
 * contenido se movió sin nosotros ([movedByUser]: dedo o pellizco).
 */
class PdfxSmoothScroller(
    private val pdfView: PdfView,
    private val density: Float,
) : SmoothScroller {

    override suspend fun run(speed: Int, onUserMoved: () -> Unit, onReachedEnd: () -> Unit) {
        val pixelsPerSecond = AutoAdvanceSpeed.scrollPixelsPerSecond(speed) * density
        var carry = 0.0
        var lastFrameNanos = awaitFrame()
        var expectedScrollY = pdfView.scrollY.toDouble()

        while (true) {
            val frameNanos = awaitFrame()
            val dtMs = (frameNanos - lastFrameNanos) / 1_000_000.0
            lastFrameNanos = frameNanos

            val before = pdfView.scrollY.toDouble()
            if (movedByUser(expectedScrollY, before)) {
                onUserMoved()
                return
            }

            val step = scrollStep(carry, pixelsPerSecond, dtMs)
            carry = step.carry
            if (step.pixels > 0) {
                if (!pdfView.canScrollVertically(1)) {
                    onReachedEnd()
                    return
                }
                pdfView.scrollBy(0, step.pixels)
            }
            expectedScrollY = pdfView.scrollY.toDouble()
        }
    }

    /** Hora del próximo fotograma (ns): avance al ritmo real de la pantalla. */
    private suspend fun awaitFrame(): Long = suspendCancellableCoroutine { continuation ->
        val callback = Choreographer.FrameCallback { frameTimeNanos -> continuation.resume(frameTimeNanos) }
        val choreographer = Choreographer.getInstance()
        choreographer.postFrameCallback(callback)
        continuation.invokeOnCancellation { choreographer.removeFrameCallback(callback) }
    }
}
