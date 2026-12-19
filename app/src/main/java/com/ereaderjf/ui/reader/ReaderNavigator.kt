package com.ereaderjf.ui.reader

import android.view.ActionMode
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentFactory
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.reader.OpenedBook
import org.readium.adapter.pdfium.navigator.PdfiumEngineProvider
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.adapter.pdfium.navigator.PdfiumSettings
import org.readium.r2.navigator.Navigator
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
 *
 * Los ajustes se pasan ya como preferencias iniciales para que el libro se
 * pinte directamente con el tema y la letra elegidos (sin parpadeo). Los
 * cambios posteriores llegan con `submitPreferences` desde la Activity.
 */
@OptIn(ExperimentalReadiumApi::class)
fun createNavigatorFactory(
    opened: OpenedBook,
    settings: ReaderSettings,
    selectionCallback: ActionMode.Callback,
): FragmentFactory =
    when (opened.format) {
        // Solo EPUB lleva el menú de selección propio: el navigator PDF de
        // Readium no permite seleccionar ni resaltar.
        BookFormat.EPUB -> EpubNavigatorFactory(opened.publication)
            .createFragmentFactory(
                initialLocator = opened.initialLocator,
                initialPreferences = settings.toEpubPreferences(),
                configuration = EpubNavigatorFragment.Configuration(
                    selectionActionModeCallback = selectionCallback,
                ),
            )

        BookFormat.PDF -> PdfNavigatorFactory(opened.publication, PdfiumEngineProvider())
            .createFragmentFactory(
                initialLocator = opened.initialLocator,
                initialPreferences = settings.toPdfiumPreferences(),
            )

        // Visor propio (`ComicReaderFragment`), con constructor sin argumentos:
        // basta la factory por defecto.
        BookFormat.CBZ -> FragmentFactory()
    }

/**
 * Aplica los ajustes a un navigator ya creado (cambios en vivo).
 *
 * El cast del PDF es seguro: solo creamos `PdfNavigatorFragment` con
 * [PdfiumEngineProvider], así que sus tipos genéricos son siempre los de Pdfium.
 */
@OptIn(ExperimentalReadiumApi::class)
fun Navigator.submitSettings(settings: ReaderSettings) {
    when (this) {
        is EpubNavigatorFragment -> submitPreferences(settings.toEpubPreferences())

        is PdfNavigatorFragment<*, *> -> {
            @Suppress("UNCHECKED_CAST")
            (this as PdfNavigatorFragment<PdfiumSettings, PdfiumPreferences>)
                .submitPreferences(settings.toPdfiumPreferences())
        }
    }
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
