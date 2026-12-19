package com.ereaderjf.ui.reader.comic

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.ereaderjf.EreaderApplication
import com.ereaderjf.reader.comicPageIndex
import com.ereaderjf.reader.toc.toReaderLocation
import com.ereaderjf.ui.reader.ComicTapAction
import com.ereaderjf.ui.reader.ReaderViewer
import com.ereaderjf.ui.reader.SmoothScroller
import com.ereaderjf.ui.reader.comicTapAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.use

/**
 * Visor de cómics (CBZ) propio, en Compose: un `HorizontalPager` con una
 * imagen por página, zoom ([ComicPage]) y lectura de derecha a izquierda
 * (manga). Readium solo abre el archivo y da las páginas (`readingOrder`) y
 * sus posiciones; su `ImageNavigatorFragment` no sabe leer de derecha a
 * izquierda.
 *
 * La posición es el `Locator` de Readium de la página (de `positions()`), así
 * que marcadores, barra inferior y guardado funcionan igual que en PDF.
 */
class ComicReaderFragment : Fragment() {

    // --- Eventos hacia la Activity ------------------------------------------------

    /** Toque en la página, ya traducido según la dirección de lectura. */
    var onTap: ((ComicTapAction) -> Unit)? = null

    /** El usuario empezó a deslizar (el avance automático se pausa). */
    var onUserSwipe: (() -> Unit)? = null

    private val publication: Publication? by lazy {
        (requireActivity().application as EreaderApplication).container.readerRepository
            .get(requireArguments().getLong(ARG_BOOK_ID))?.publication
    }

    private val pages: List<Link> by lazy { publication?.readingOrder.orEmpty() }
    private val pageHrefs: List<String> by lazy { pages.map { it.href.toString() } }

    private var positions: List<Locator> = emptyList()

    private val _currentLocator by lazy { MutableStateFlow(initialLocator()) }
    private var currentPage = 0

    /** Peticiones de salto para el pager (`id` distinto para repetir la misma página). */
    private data class PageRequest(val page: Int, val animated: Boolean, val id: Long)

    private val pageRequests = MutableStateFlow<PageRequest?>(null)
    private var nextRequestId = 0L

    // Estado que cambia la Activity (tema y dirección).
    private var backgroundColor by mutableIntStateOf(android.graphics.Color.BLACK)
    private var contentColor by mutableIntStateOf(android.graphics.Color.WHITE)
    private var readsRightToLeft by mutableStateOf(false)

    /** Adaptador para el código común del lector (guardado, barra, índice, marcadores, avance). */
    val viewer: ReaderViewer = object : ReaderViewer {
        override val currentLocator: StateFlow<Locator> get() = _currentLocator.asStateFlow()
        override val hasFixedPages: Boolean = true

        override fun go(locator: Locator, animated: Boolean): Boolean {
            val page = comicPageIndex(locator.toReaderLocation(), pageHrefs, pages.size) ?: return false
            requestPage(page, animated)
            return true
        }

        override fun go(link: Link, animated: Boolean): Boolean =
            publication?.locatorFromLink(link)?.let { go(it, animated) } ?: false

        override fun goForward(animated: Boolean): Boolean {
            val next = targetPage() + 1
            if (next >= pages.size) return false
            requestPage(next, animated)
            return true
        }

        /** Sin desplazamiento suave: el avance automático pasa página cada N s. */
        override fun smoothScroller(): SmoothScroller? = null
    }

    /** Pasa a la página anterior o siguiente (toques en los bordes). */
    fun goBy(delta: Int) {
        val target = targetPage() + delta
        if (target in pages.indices) requestPage(target, animated = true)
    }

    /** Fondo y color de los textos según el tema de lectura (ARGB). */
    fun setColors(background: Int, content: Int) {
        backgroundColor = background
        contentColor = content
    }

    /** Manga: se lee y se desliza de derecha a izquierda. */
    fun setRightToLeft(value: Boolean) {
        readsRightToLeft = value
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readsRightToLeft = requireArguments().getBoolean(ARG_RIGHT_TO_LEFT)
        // Tras girar la pantalla se vuelve a la página en la que se estaba.
        savedInstanceState?.getString(STATE_LOCATOR)?.let(::parseLocator)?.let { _currentLocator.value = it }
        currentPage = comicPageIndex(_currentLocator.value.toReaderLocation(), pageHrefs, pages.size) ?: 0

        lifecycleScope.launch {
            try {
                positions = publication?.let { withContext(Dispatchers.IO) { it.positions() } }.orEmpty()
                publishPage(currentPage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Sin posiciones se sigue usando el Locator del enlace (ver publishPage).
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                ComicPager(initialPage = currentPage)
            }
        }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_LOCATOR, _currentLocator.value.toJSON().toString())
    }

    @Composable
    private fun ComicPager(initialPage: Int) {
        val pagerState = rememberPagerState(initialPage = initialPage) { pages.size }
        var zoomed by remember { mutableStateOf(false) }

        // Página asentada (no a mitad de deslizar) → posición actual.
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect(::publishPage)
        }
        // Saltos pedidos por el lector (índice, marcadores, avance, toques).
        LaunchedEffect(pagerState) {
            pageRequests.filterNotNull().collect { request ->
                // Si el pager aún está terminando un deslizamiento del usuario,
                // se espera a que pare: ese movimiento tiene prioridad y nuestro
                // salto se cancelaría.
                snapshotFlow { pagerState.isScrollInProgress }.first { !it }
                try {
                    if (request.animated) {
                        pagerState.animateScrollToPage(request.page)
                    } else {
                        pagerState.scrollToPage(request.page)
                    }
                } catch (e: CancellationException) {
                    // Si se cancela el LaunchedEffect, se propaga. Si solo se
                    // interrumpió el salto (el usuario deslizó), se sigue
                    // escuchando: antes este bucle moría y los toques dejaban
                    // de pasar página.
                    currentCoroutineContext().ensureActive()
                }
                // Hecha: si la vista se recrea no se repite.
                pageRequests.compareAndSet(request, null)
            }
        }
        // Deslizar a mano pausa el avance automático.
        LaunchedEffect(pagerState) {
            pagerState.interactionSource.interactions
                .filterIsInstance<DragInteraction.Start>()
                .collect { onUserSwipe?.invoke() }
        }

        HorizontalPager(
            state = pagerState,
            reverseLayout = readsRightToLeft,
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            key = { pageHrefs[it] },
            modifier = Modifier
                .fillMaxSize()
                .background(Color(backgroundColor)),
        ) { page ->
            val image by produceState<ComicPageImage>(ComicPageImage.Loading, page) {
                value = loadPage(page)
            }
            ComicPage(
                image = image,
                isCurrent = page == pagerState.currentPage,
                onZoomChanged = { if (page == pagerState.currentPage) zoomed = it },
                onTap = { x, width ->
                    onTap?.invoke(comicTapAction(x.toDouble(), width.toDouble(), readsRightToLeft))
                },
                textColor = Color(contentColor),
            )
        }
    }

    private suspend fun loadPage(page: Int): ComicPageImage {
        val link = pages.getOrNull(page) ?: return ComicPageImage.Failed
        val bytes = withContext(Dispatchers.IO) {
            try {
                publication?.get(link)?.use { it.read().getOrNull() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
        return if (bytes != null && bytes.isNotEmpty()) {
            ComicPageImage.Loaded(bytes, cacheKey = "comic:${requireArguments().getLong(ARG_BOOK_ID)}:${pageHrefs[page]}")
        } else {
            ComicPageImage.Failed
        }
    }

    /** Página a la que se va (si hay un salto pendiente) o la actual: dos toques rápidos pasan dos páginas. */
    private fun targetPage(): Int = pageRequests.value?.page ?: currentPage

    private fun requestPage(page: Int, animated: Boolean) {
        pageRequests.value = PageRequest(page, animated, nextRequestId++)
    }

    /**
     * Publica el `Locator` de [page]: el de `positions()` (con `position` y
     * `totalProgression`) o, si aún no han cargado, el del enlace.
     */
    private fun publishPage(page: Int) {
        currentPage = page
        val locator = positions.getOrNull(page)
            ?: pages.getOrNull(page)?.let { publication?.locatorFromLink(it) }
            ?: return
        // Antes de cargar las posiciones no se pisa un Locator más completo de la misma página.
        val current = _currentLocator.value
        if (positions.isEmpty() && comicPageIndex(current.toReaderLocation(), pageHrefs, pages.size) == page) return
        _currentLocator.value = locator
    }

    /**
     * La Activity solo crea este Fragment con un `Locator` inicial válido (el
     * guardado o el de la primera página), así que aquí no puede faltar.
     */
    private fun initialLocator(): Locator =
        checkNotNull(requireArguments().getString(ARG_INITIAL_LOCATOR)?.let(::parseLocator)) {
            "ReaderActivity siempre pasa un Locator inicial válido al visor de cómics"
        }

    private fun parseLocator(json: String): Locator? =
        runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()

    companion object {
        private const val ARG_BOOK_ID = "book_id"
        private const val ARG_INITIAL_LOCATOR = "initial_locator"
        private const val ARG_RIGHT_TO_LEFT = "right_to_left"
        private const val STATE_LOCATOR = "current_locator"

        /** [rightToLeft]: dirección inicial, para no pintar la primera página al revés. */
        fun arguments(bookId: Long, initialLocatorJson: String, rightToLeft: Boolean): Bundle = bundleOf(
            ARG_BOOK_ID to bookId,
            ARG_INITIAL_LOCATOR to initialLocatorJson,
            ARG_RIGHT_TO_LEFT to rightToLeft,
        )
    }
}
