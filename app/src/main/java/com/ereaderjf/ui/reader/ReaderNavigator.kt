package com.ereaderjf.ui.reader

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentFactory
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.reader.OpenedBook
import org.readium.adapter.pdfium.navigator.PdfiumEngineProvider
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.pdf.PdfNavigatorFactory
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * Crea el [FragmentFactory] con el que el `FragmentManager` instanciará el
 * navigator de Readium.
 *
 * Los navigators tienen el constructor `internal`, así que no se pueden crear
 * a mano: se añade la *clase* al contenedor y es la factory quien construye la
 * instancia con la publicación y la posición inicial.
 */
@OptIn(ExperimentalReadiumApi::class)
fun createNavigatorFactory(opened: OpenedBook): FragmentFactory =
    when (opened.format) {
        BookFormat.EPUB -> EpubNavigatorFactory(opened.publication)
            .createFragmentFactory(initialLocator = opened.initialLocator)

        BookFormat.PDF -> PdfNavigatorFactory(opened.publication, PdfiumEngineProvider())
            .createFragmentFactory(initialLocator = opened.initialLocator)
    }

/**
 * Factory para cuando Android recrea la Activity tras morir el proceso.
 *
 * La publicación vivía solo en memoria, así que el lector se cierra, pero el
 * `FragmentManager` necesita poder instanciar los fragments restaurados: sin
 * una factory válida lanzaría una excepción antes de que podamos llamar a
 * `finish()`. Se cubren EPUB y PDF porque en ese momento ya no sabemos el
 * formato del libro.
 */
@OptIn(ExperimentalReadiumApi::class)
fun createDummyNavigatorFactory(): FragmentFactory = DummyNavigatorFragmentFactory(
    epubFactory = EpubNavigatorFragment.createDummyFactory(),
    pdfFactory = PdfNavigatorFragment.createDummyFactory(PdfiumEngineProvider()),
)

/**
 * Delegación mínima entre las dos factories dummy.
 *
 * No se usa `CompositeFragmentFactory` de Readium porque está marcada como API
 * interna; esto solo depende de API pública y deja claro qué clases atiende.
 */
@OptIn(ExperimentalReadiumApi::class)
private class DummyNavigatorFragmentFactory(
    private val epubFactory: FragmentFactory,
    private val pdfFactory: FragmentFactory,
) : FragmentFactory() {

    override fun instantiate(classLoader: ClassLoader, className: String): Fragment =
        when (className) {
            EpubNavigatorFragment::class.java.name ->
                epubFactory.instantiate(classLoader, className)

            PdfNavigatorFragment::class.java.name ->
                pdfFactory.instantiate(classLoader, className)

            else -> super.instantiate(classLoader, className)
        }
}
