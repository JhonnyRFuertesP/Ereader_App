package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.AutoAdvanceMode
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.reader.isLastResource
import com.ereaderjf.reader.isSamePage
import com.ereaderjf.reader.toc.toReaderLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.readium.r2.navigator.OverflowableNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * Ejecuta el avance automático sobre el navigator. No decide cuándo empezar
 * o pausar (eso es `autoAdvanceTransition`, puro): solo avanza mientras su
 * corrutina vive y avisa con [onReachedEnd] al llegar al final del libro.
 *
 * Vive en la Activity porque necesita el navigator (un Fragment) y se cancela
 * con su `lifecycleScope`.
 */
@OptIn(ExperimentalReadiumApi::class)
class AutoAdvanceController(
    private val scope: CoroutineScope,
    private val navigator: OverflowableNavigator,
    private val isPdf: Boolean,
    private val readingOrder: List<String>,
    /** Densidad de pantalla: la velocidad está en dp/s y el visor PDF mueve px. */
    private val density: Float,
    private val onReachedEnd: () -> Unit,
    /** El usuario movió el PDF a mano mientras avanzaba (pausa como un arrastre). */
    private val onUserMoved: () -> Unit,
) {

    private var job: Job? = null

    /**
     * Empieza (o reinicia con otra velocidad). Al reiniciar NO se envía el
     * script de parada: podría llegar al WebView después del de arranque y
     * matar el bucle nuevo. No hace falta: el de arranque ya para el anterior.
     */
    fun start(speed: Int) {
        job?.cancel()
        // El visor de PDF se busca cada vez: si no está (p. ej. un cambio en
        // Readium) o no es vertical, se cae al modo por páginas sin fallar.
        val pdfScroller = if (isPdf) pdfSmoothScroller() else null
        val mode = AutoAdvanceMode.from(
            isPdf = isPdf,
            isScrollingEpub = navigator.overflow.value.scroll,
            isVerticalPdf = pdfScroller != null,
        )
        val epub = navigator as? EpubNavigatorFragment
        job = scope.launch {
            when {
                mode == AutoAdvanceMode.SMOOTH_SCROLL && epub != null -> smoothScroll(epub, speed)
                mode == AutoAdvanceMode.PDF_SMOOTH_SCROLL && pdfScroller != null -> pdfSmoothScroll(pdfScroller, speed)
                else -> pageInterval(speed)
            }
        }
    }

    /** `null` si no se encuentra el visor, no es vertical o no hay nada que desplazar. */
    private fun pdfSmoothScroller(): PdfSmoothScroller? {
        val pdfView = PdfSmoothScroller.findPdfView(navigator.publicationView) ?: return null
        return PdfSmoothScroller(pdfView, density).takeIf { it.canScroll }
    }

    /**
     * PDF vertical: desplazamiento suave. Si el visor falla por algo que no
     * esperamos (es una API de una librería ajena), se sigue avanzando por
     * páginas en lugar de cerrar la app.
     */
    private suspend fun pdfSmoothScroll(scroller: PdfSmoothScroller, speed: Int) {
        try {
            scroller.run(speed = speed, onUserMoved = onUserMoved, onReachedEnd = onReachedEnd)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            pageInterval(speed)
        }
    }

    /** Para el avance y el bucle JS (si lo había). */
    fun stop() {
        val wasRunning = job != null
        job?.cancel()
        job = null
        val epub = navigator as? EpubNavigatorFragment
        if (wasRunning && epub != null) {
            scope.launch { epub.evaluateJavascript(AUTO_SCROLL_STOP_SCRIPT) }
        }
    }

    /**
     * EPUB continuo: el desplazamiento suave lo hace el bucle JS. Aquí solo se
     * vigila cada [END_CHECK_MS] si el capítulo llegó al final; entonces se
     * deja leer la última pantalla y se pasa al siguiente capítulo (en modo
     * continuo `goForward()` salta al recurso siguiente). En el último
     * capítulo, `goForward()` devolvería `true` sin avanzar: por eso se mira
     * el `readingOrder`.
     */
    private suspend fun smoothScroll(epub: EpubNavigatorFragment, speed: Int) {
        val pixelsPerSecond = AutoAdvanceSpeed.scrollPixelsPerSecond(speed)
        while (true) {
            epub.evaluateJavascript(autoScrollStartScript(pixelsPerSecond))

            var viewportHeight: Double
            while (true) {
                delay(END_CHECK_MS)
                viewportHeight = epub.evaluateJavascript(AUTO_SCROLL_AT_END_SCRIPT)?.toDoubleOrNull() ?: -1.0
                if (viewportHeight >= 0) break
            }
            epub.evaluateJavascript(AUTO_SCROLL_STOP_SCRIPT)

            delay(AutoAdvanceSpeed.endOfChapterDwellMs(viewportHeight, pixelsPerSecond))
            if (isLastResource(epub.currentLocator.value.href.toString(), readingOrder)) {
                onReachedEnd()
                return
            }
            epub.goForward(animated = false)
            // Deja cargar el capítulo nuevo antes de reiniciar el bucle en él
            // (`evaluateJavascript` espera además a que termine de cargar).
            delay(CHAPTER_CHANGE_SETTLE_MS)
        }
    }

    /**
     * EPUB paginado y PDF: una página cada N segundos. Final del libro:
     * `goForward()` devuelve `false` (PDF en la última página) o la posición
     * no cambió tras pasar página (EPUB, donde siempre devuelve `true`).
     */
    private suspend fun pageInterval(speed: Int) {
        val intervalMs = (AutoAdvanceSpeed.secondsPerPage(speed) * 1000).toLong()
        var wait = intervalMs
        while (true) {
            delay(wait)
            val before = navigator.currentLocator.value.toReaderLocation()
            if (!navigator.goForward(animated = true)) {
                onReachedEnd()
                return
            }
            delay(PAGE_TURN_SETTLE_MS)
            val after = navigator.currentLocator.value.toReaderLocation()
            if (isSamePage(before, after, isPdf)) {
                onReachedEnd()
                return
            }
            // La espera de comprobación ya cuenta como parte del intervalo.
            wait = (intervalMs - PAGE_TURN_SETTLE_MS).coerceAtLeast(0)
        }
    }

    private companion object {
        const val END_CHECK_MS = 500L
        const val CHAPTER_CHANGE_SETTLE_MS = 800L

        /**
         * Tiempo para que el giro de página termine y Readium publique la
         * posición nueva (la publica 100 ms después de quedarse quieta).
         */
        const val PAGE_TURN_SETTLE_MS = 800L
    }
}
