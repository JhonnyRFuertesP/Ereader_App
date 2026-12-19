package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.AutoAdvanceMode
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.reader.isLastResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import org.readium.r2.navigator.Navigator
import org.readium.r2.navigator.OverflowableNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator

/**
 * [ReaderViewer] sobre los navigators de Readium (EPUB y PDF con Pdfium).
 *
 * @param readingOrder hrefs del libro, para saber cuál es el último capítulo.
 * @param density densidad de pantalla (el avance suave del PDF mueve píxeles).
 */
@OptIn(ExperimentalReadiumApi::class)
class ReadiumViewer(
    private val navigator: Navigator,
    private val readingOrder: List<String>,
    private val density: Float,
) : ReaderViewer {

    override val currentLocator: StateFlow<Locator> get() = navigator.currentLocator

    private val isPdf: Boolean = navigator is PdfNavigatorFragment<*, *>

    override val hasFixedPages: Boolean = isPdf

    override fun go(locator: Locator, animated: Boolean): Boolean = navigator.go(locator, animated)

    override fun go(link: Link, animated: Boolean): Boolean = navigator.go(link, animated)

    override fun goForward(animated: Boolean): Boolean =
        (navigator as? OverflowableNavigator)?.goForward(animated) ?: false

    /**
     * EPUB en modo continuo → bucle JS. PDF vertical → mover el visor de
     * Pdfium. El visor de PDF se busca cada vez: si no está (p. ej. un cambio
     * en Readium) o no es vertical, se avanza por páginas sin fallar.
     */
    override fun smoothScroller(): SmoothScroller? {
        val overflowable = navigator as? OverflowableNavigator ?: return null
        val pdfScroller = if (isPdf) {
            PdfSmoothScroller.findPdfView(overflowable.publicationView)
                ?.let { PdfSmoothScroller(it, density) }
                ?.takeIf { it.canScroll }
        } else {
            null
        }
        val mode = AutoAdvanceMode.from(
            isPdf = isPdf,
            isScrollingEpub = overflowable.overflow.value.scroll,
            isVerticalPdf = pdfScroller != null,
        )
        return when (mode) {
            AutoAdvanceMode.SMOOTH_SCROLL ->
                (navigator as? EpubNavigatorFragment)?.let { EpubSmoothScroller(it, readingOrder) }
            AutoAdvanceMode.PDF_SMOOTH_SCROLL -> pdfScroller
            AutoAdvanceMode.PAGE_INTERVAL -> null
        }
    }
}

/**
 * EPUB continuo: el desplazamiento suave lo hace un bucle JS
 * (`AutoScrollScript.kt`). Aquí solo se vigila cada [END_CHECK_MS] si el
 * capítulo llegó al final; entonces se deja leer la última pantalla y se pasa
 * al siguiente capítulo (en modo continuo `goForward()` salta al recurso
 * siguiente). En el último capítulo, `goForward()` devolvería `true` sin
 * avanzar: por eso se mira el `readingOrder`.
 */
@OptIn(ExperimentalReadiumApi::class)
private class EpubSmoothScroller(
    private val epub: EpubNavigatorFragment,
    private val readingOrder: List<String>,
) : SmoothScroller {

    override suspend fun run(speed: Int, onUserMoved: () -> Unit, onReachedEnd: () -> Unit) {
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

    override suspend fun stop() {
        epub.evaluateJavascript(AUTO_SCROLL_STOP_SCRIPT)
    }

    private companion object {
        const val END_CHECK_MS = 500L
        const val CHAPTER_CHANGE_SETTLE_MS = 800L
    }
}
