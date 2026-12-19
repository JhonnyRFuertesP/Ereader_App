package com.ereaderjf.ui.reader.pdfx

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.pdf.Highlight
import androidx.pdf.PdfDocument
import androidx.pdf.PdfPoint
import androidx.pdf.PdfRect
import androidx.pdf.SandboxedPdfLoader
import androidx.pdf.selection.ContextMenuComponent
import androidx.pdf.selection.SelectionMenuComponent
import androidx.pdf.selection.model.TextSelection
import androidx.pdf.view.PdfView
import com.ereaderjf.EreaderApplication
import com.ereaderjf.R
import com.ereaderjf.reader.PdfAnchorKeys
import com.ereaderjf.reader.PdfAnchorPoint
import com.ereaderjf.reader.PdfArea
import com.ereaderjf.reader.decodePdfAreas
import com.ereaderjf.reader.decodePdfPoint
import com.ereaderjf.reader.encodePdfPoint
import com.ereaderjf.reader.highlightAt
import com.ereaderjf.reader.pdfPageIndex
import com.ereaderjf.reader.toc.toReaderLocation
import com.ereaderjf.ui.reader.ReaderViewer
import com.ereaderjf.ui.reader.SmoothScroller
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import java.io.File

/** Resaltado ya listo para pintar (tipos propios: la Activity no ve androidx.pdf). */
data class PdfxHighlight(val id: Long, val color: Int, val areas: List<PdfArea>)

/**
 * Visor PDF con `PdfView` de androidx.pdf (en teléfonos compatibles; si no, Readium).
 * Solo se crea tras `PdfxCompatibility.isDeviceSupported()`, y es la única
 * clase (junto con [PdfxSmoothScroller]) que usa tipos de androidx.pdf.
 *
 * La posición es un `Locator` de Readium por página (de `publication.positions()`)
 * con el punto exacto en `otherLocations` ([PdfAnchorKeys.POINT]): compatible
 * con el visor de Readium si el teléfono deja de ser compatible.
 */
class PdfxReaderFragment : Fragment() {

    // --- Eventos hacia la Activity (sin tipos de androidx.pdf) -------------------

    /** Toque simple que no cae en un resaltado. */
    var onSingleTap: (() -> Unit)? = null

    /** Toque sobre un resaltado (abre su editor). */
    var onHighlightTapped: ((Long) -> Unit)? = null

    /** "Resaltar" en el menú de selección: texto y rectángulos. */
    var onHighlightRequested: ((text: String, areas: List<PdfArea>) -> Unit)? = null

    /** Empezó una selección de texto (el avance automático se pausa). */
    var onSelectionStarted: (() -> Unit)? = null

    private val publication: Publication? by lazy {
        (requireActivity().application as EreaderApplication).container.readerRepository
            .get(requireArguments().getLong(ARG_BOOK_ID))?.publication
    }

    private var pdfView: PdfView? = null
    private var document: PdfDocument? = null
    private var positions: List<Locator> = emptyList()
    private var highlights: List<PdfxHighlight> = emptyList()

    /** Destino a aplicar cuando el documento esté pintado (apertura, giro, salto temprano). */
    private var pendingLocator: Locator? = null

    private val _currentLocator by lazy { MutableStateFlow(initialLocator()) }
    private var lastPageIndex = -1
    private var lastEmitMillis = 0L

    /** Adaptador para el código común del lector (guardado, barra, índice, marcadores, avance). */
    val viewer: ReaderViewer = object : ReaderViewer {
        override val currentLocator: StateFlow<Locator> get() = _currentLocator.asStateFlow()
        override val hasFixedPages: Boolean = true

        override fun go(locator: Locator, animated: Boolean): Boolean {
            val view = pdfView
            if (view == null || view.pdfDocument == null) {
                pendingLocator = locator
                return true
            }
            return scrollTo(view, locator)
        }

        override fun go(link: Link, animated: Boolean): Boolean =
            publication?.locatorFromLink(link)?.let { go(it, animated) } ?: false

        override fun goForward(animated: Boolean): Boolean {
            val view = pdfView ?: return false
            val pageCount = view.pdfDocument?.pageCount ?: return false
            val next = view.firstVisiblePage + 1
            if (next >= pageCount) return false
            view.scrollToPage(next)
            return true
        }

        override fun smoothScroller(): SmoothScroller? {
            val view = pdfView ?: return null
            if (view.pdfDocument == null || !view.canScrollVertically(1)) return null
            return PdfxSmoothScroller(view, resources.displayMetrics.density)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tras girar la pantalla se vuelve donde se estaba (el visor se recrea).
        savedInstanceState?.getString(STATE_LOCATOR)?.let(::parseLocator)?.let { _currentLocator.value = it }
        pendingLocator = _currentLocator.value
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        // PdfView usa Material Components: tema propio para no depender del de la Activity.
        val themedContext = ContextThemeWrapper(requireContext(), R.style.Theme_EreaderJF_Pdfx)
        val view = PdfView(themedContext).also { pdfView = it }
        addHighlightToSelectionMenu(view)
        view.addOnSelectionChangedListener(
            object : PdfView.OnSelectionChangedListener {
                override fun onSelectionChanged(selection: androidx.pdf.selection.Selection?) {
                    if (selection != null) onSelectionStarted?.invoke()
                }
            },
        )
        view.addOnViewportChangedListener(
            object : PdfView.OnViewportChangedListener {
                override fun onViewportChanged(
                    firstVisiblePage: Int,
                    visiblePagesCount: Int,
                    pageLocations: android.util.SparseArray<android.graphics.RectF>,
                    zoomLevel: Float,
                ) = onViewportChanged(view)
            },
        )
        view.addOnFirstContentLoadListener(
            object : PdfView.OnFirstContentLoadListener {
                override fun onFirstContentLoad() {
                    pendingLocator?.let { scrollTo(view, it) }
                    pendingLocator = null
                }
            },
        )
        return TapObservingLayout(themedContext) { x, y -> onTap(view, x, y) }.apply {
            addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val path = requireArguments().getString(ARG_FILE_PATH).orEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Una posición de Readium por página: mapa página ↔ Locator.
                positions = publication?.let { withContext(Dispatchers.IO) { it.positions() } }.orEmpty()
                val loaded = SandboxedPdfLoader(requireContext().applicationContext, Dispatchers.IO)
                    .openDocument(Uri.fromFile(File(path)), null)
                document = loaded
                pdfView?.pdfDocument = loaded
                drawHighlights()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.pdfx_load_error, e.javaClass.simpleName + ": " + e.message),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_LOCATOR, _currentLocator.value.toJSON().toString())
    }

    override fun onDestroyView() {
        pdfView = null
        document?.close()
        document = null
        super.onDestroyView()
    }

    /** La Activity pasa aquí los resaltados del libro (ya con su color). */
    fun setHighlights(items: List<PdfxHighlight>) {
        highlights = items
        drawHighlights()
    }

    private fun drawHighlights() {
        val view = pdfView ?: return
        if (view.pdfDocument == null) return
        view.setHighlights(
            highlights.flatMap { item ->
                item.areas.map { Highlight(PdfRect(it.pageIndex, it.left, it.top, it.right, it.bottom), item.color) }
            },
        )
    }

    // --- Posición ---------------------------------------------------------------

    /**
     * La página "actual" es la del centro de la pantalla, y se guarda ese punto:
     * `scrollToPosition` centra en vertical, así que al volver se ve lo mismo.
     * Se publica al cambiar de página y, dentro de la misma, como mucho cada
     * [POSITION_EMIT_INTERVAL_MS] (no en cada fotograma de scroll).
     */
    private fun onViewportChanged(view: PdfView) {
        if (positions.isEmpty() || view.pdfDocument == null) return
        val center = view.viewToPdfPoint(view.width / 2f, view.height / 2f) ?: return
        val now = SystemClock.uptimeMillis()
        if (center.pageNum == lastPageIndex && now - lastEmitMillis < POSITION_EMIT_INTERVAL_MS) return
        val base = positions.getOrNull(center.pageNum) ?: return
        lastPageIndex = center.pageNum
        lastEmitMillis = now
        val point = encodePdfPoint(PdfAnchorPoint(center.pageNum, center.x, center.y))
        _currentLocator.value = base.copy(
            locations = base.locations.copy(otherLocations = base.locations.otherLocations + (PdfAnchorKeys.POINT to point)),
        )
    }

    /**
     * Punto exacto si lo hay; si no, el centro del primer rectángulo (saltar a
     * un resaltado); si no, la página.
     */
    private fun scrollTo(view: PdfView, locator: Locator): Boolean {
        val page = pdfPageIndex(locator.toReaderLocation()) ?: return false
        val other = locator.locations.otherLocations
        val point = decodePdfPoint(other[PdfAnchorKeys.POINT])?.takeIf { it.pageIndex == page }
            ?: decodePdfAreas(other[PdfAnchorKeys.AREAS]).firstOrNull()?.let {
                PdfAnchorPoint(it.pageIndex, (it.left + it.right) / 2, (it.top + it.bottom) / 2)
            }
        if (point != null) {
            view.scrollToPosition(PdfPoint(point.pageIndex, point.x, point.y))
        } else {
            view.scrollToPage(page)
        }
        return true
    }

    /**
     * La Activity solo crea este Fragment si pudo calcular un `Locator` inicial
     * válido (si no, usa el visor de Readium), así que aquí no puede faltar.
     */
    private fun initialLocator(): Locator =
        checkNotNull(requireArguments().getString(ARG_INITIAL_LOCATOR)?.let(::parseLocator)) {
            "ReaderActivity siempre pasa un Locator inicial válido al visor androidx.pdf"
        }

    private fun parseLocator(json: String): Locator? =
        runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()

    // --- Toques y selección -----------------------------------------------------

    /** Un toque en un resaltado abre su editor; en el resto, el toque normal del lector. */
    private fun onTap(view: PdfView, x: Float, y: Float) {
        val point = view.viewToPdfPoint(x, y)
        val tapped = point?.let { highlightAt(it.pageNum, it.x, it.y, highlights) { item -> item.areas } }
        if (tapped != null) onHighlightTapped?.invoke(tapped.id) else onSingleTap?.invoke()
    }

    /** "Resaltar" en el menú de selección del visor (Copiar lo trae el propio visor). */
    private fun addHighlightToSelectionMenu(view: PdfView) {
        view.addSelectionMenuItemPreparer(
            object : PdfView.SelectionMenuItemPreparer {
                override fun onPrepareSelectionMenuItems(components: MutableList<ContextMenuComponent>) {
                    components.add(
                        SelectionMenuComponent(
                            key = MENU_KEY_HIGHLIGHT,
                            label = getString(R.string.reader_selection_highlight),
                            contentDescription = getString(R.string.reader_selection_highlight),
                            // Lambda con receptor SelectionMenuSession: close() cierra el menú.
                            onClick = {
                                val selection = view.currentSelection as? TextSelection
                                if (selection != null && selection.text.isNotBlank()) {
                                    onHighlightRequested?.invoke(
                                        selection.text.toString(),
                                        selection.bounds.map { PdfArea(it.pageNum, it.left, it.top, it.right, it.bottom) },
                                    )
                                }
                                view.clearCurrentSelection()
                                close()
                            },
                        ),
                    )
                }
            },
        )
    }

    /**
     * Contenedor que OBSERVA los toques (no los consume): `dispatchTouchEvent`
     * ve todos los eventos aunque el `PdfView` bloquee la intercepción, y
     * `onSingleTapConfirmed` descarta doble toque (zoom) y pulsación larga
     * (selección). Las coordenadas coinciden con las del `PdfView`.
     */
    @SuppressLint("ViewConstructor")
    private class TapObservingLayout(context: Context, onTap: (Float, Float) -> Unit) : FrameLayout(context) {
        private val detector = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    onTap(e.x, e.y)
                    return false
                }
            },
        )

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            detector.onTouchEvent(event)
            return super.dispatchTouchEvent(event)
        }
    }

    companion object {
        private const val ARG_BOOK_ID = "book_id"
        private const val ARG_FILE_PATH = "file_path"
        private const val ARG_INITIAL_LOCATOR = "initial_locator"
        private const val STATE_LOCATOR = "current_locator"
        private const val MENU_KEY_HIGHLIGHT = "ereader_highlight"
        private const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
        private const val POSITION_EMIT_INTERVAL_MS = 500L

        fun arguments(bookId: Long, filePath: String, initialLocatorJson: String): Bundle = bundleOf(
            ARG_BOOK_ID to bookId,
            ARG_FILE_PATH to filePath,
            ARG_INITIAL_LOCATOR to initialLocatorJson,
        )
    }
}
