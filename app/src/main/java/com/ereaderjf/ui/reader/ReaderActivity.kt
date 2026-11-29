package com.ereaderjf.ui.reader

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commitNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.ereaderjf.EreaderApplication
import com.ereaderjf.R
import com.ereaderjf.domain.model.BookFormat
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.readium.r2.navigator.Navigator
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator

/**
 * Pantalla de lectura.
 *
 * Recibe solo el `bookId`: la publicación ya está abierta en
 * `ReaderRepository`, que es lo que permite tener el `FragmentFactory` listo
 * antes de `super.onCreate()` (momento en que el `FragmentManager` restaura
 * los fragments si el proceso murió).
 *
 * Es una `FragmentActivity` y no una Activity de Compose porque los navigators
 * de Readium (EPUB y PDF) son Fragments.
 */
class ReaderActivity : FragmentActivity() {

    private val bookId: Long by lazy { intent.getLongExtra(EXTRA_BOOK_ID, 0L) }

    private val container by lazy { (application as EreaderApplication).container }

    private val viewModel: ReaderViewModel by viewModels {
        ReaderViewModel.factory(
            bookId = bookId,
            readerRepository = container.readerRepository,
            bookRepository = container.bookRepository,
            applicationScope = container.applicationScope,
        )
    }

    private var navigator: Navigator? = null

    /**
     * Se cierra por falta de publicación (el proceso murió y vivía en memoria).
     *
     * En ese camino no hay nada que guardar: escribir en `onStop` sobrescribiría
     * la última posición con una posición que no existe.
     */
    private var closingWithoutPublication = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val opened = container.readerRepository.get(bookId)

        // La factory tiene que estar puesta ANTES de super.onCreate(): ahí es
        // donde el FragmentManager intenta recrear los fragments restaurados.
        supportFragmentManager.fragmentFactory = if (opened != null) {
            createNavigatorFactory(opened)
        } else {
            createDummyNavigatorFactory()
        }

        if (opened == null) {
            // Se pasa `null` a propósito: restaurar los fragments instanciaría
            // un navigator dummy, y el ViewModel del PDF hace
            // `readingOrder.first()` sobre la publicación dummy (vacía) y
            // lanzaría NoSuchElementException. Sin estado que restaurar no se
            // crea ninguno. La dummy factory queda como respaldo.
            closingWithoutPublication = true
            super.onCreate(null)
            finish()
            return
        }

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reader)

        if (savedInstanceState == null) {
            // Se añade la clase, no una instancia: el constructor del navigator
            // es `internal` y es la factory la que lo construye.
            supportFragmentManager.commitNow {
                add(
                    R.id.reader_fragment_container,
                    navigatorClass(opened.format),
                    null,
                    NAVIGATOR_TAG,
                )
            }
        }

        bindNavigator()
    }

    /**
     * Los navigators de Readium están marcados como API experimental, así que
     * el opt-in se limita a esta función y no al archivo entero.
     */
    @OptIn(ExperimentalReadiumApi::class)
    private fun navigatorClass(format: BookFormat): Class<out Fragment> = when (format) {
        BookFormat.EPUB -> EpubNavigatorFragment::class.java
        BookFormat.PDF -> PdfNavigatorFragment::class.java
    }

    /**
     * Guarda la posición cuando el navigator deja de moverse un segundo.
     *
     * El debounce evita escribir en Room en cada página o cada píxel de scroll.
     */
    @OptIn(FlowPreview::class)
    private fun bindNavigator() {
        val navigator = supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG) as? Navigator
            ?: return
        this.navigator = navigator

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                navigator.currentLocator
                    .debounce(POSITION_SAVE_DELAY_MS)
                    .collect { locator -> viewModel.savePosition(locator) }
            }
        }
    }

    override fun onStop() {
        // Sin publicación no se escribe nada: no hay posición que guardar y
        // sobrescribiría la última posición válida.
        if (closingWithoutPublication) {
            super.onStop()
            return
        }

        // El debounce puede descartarse si el usuario sale enseguida; este
        // guardado se lanza igualmente en `applicationScope`, que no se cancela
        // con la Activity.
        navigator?.currentLocator?.value?.let(viewModel::savePosition)
        super.onStop()
    }

    companion object {
        private const val EXTRA_BOOK_ID = "com.ereaderjf.extra.BOOK_ID"
        private const val NAVIGATOR_TAG = "reader_navigator"
        private const val POSITION_SAVE_DELAY_MS = 1000L

        fun intent(context: Context, bookId: Long): Intent =
            Intent(context, ReaderActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
    }
}
