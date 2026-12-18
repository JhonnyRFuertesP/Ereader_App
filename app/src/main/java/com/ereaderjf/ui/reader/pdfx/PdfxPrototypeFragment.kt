package com.ereaderjf.ui.reader.pdfx

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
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
import com.ereaderjf.R
import androidx.pdf.Highlight
import androidx.pdf.PdfDocument
import androidx.pdf.PdfRect
import androidx.pdf.SandboxedPdfLoader
import androidx.pdf.selection.ContextMenuComponent
import androidx.pdf.selection.SelectionMenuComponent
import androidx.pdf.selection.model.TextSelection
import androidx.pdf.view.PdfView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * PROTOTIPO (rama experimento/androidx-pdf): muestra un PDF con `PdfView` de
 * androidx.pdf para comprobar en un teléfono real:
 * - selección y copia de texto (menú propio del visor);
 * - "Resaltar" añadido al menú de selección, leyendo texto y rectángulos;
 * - `setHighlights` (un resaltado de prueba en la página 1 + los creados);
 * - toque simple (muestra/oculta la barra del lector);
 * - filtro de tema (lo aplica la Activity sobre la vista de este Fragment).
 *
 * Es la ÚNICA clase que usa tipos de androidx.pdf. La Activity solo la crea
 * después de `PdfxCompatibility.isDeviceSupported()`.
 */
class PdfxPrototypeFragment : Fragment() {

    /** Toque simple sobre el PDF (la Activity muestra u oculta la barra). */
    var onSingleTap: (() -> Unit)? = null

    private var pdfView: PdfView? = null
    private var document: PdfDocument? = null
    private val highlights = mutableListOf<Highlight>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        // PdfView arrastra Material Components: se le da un tema Material para
        // que no dependa del tema de la Activity (que no es AppCompat).
        val themedContext = ContextThemeWrapper(requireContext(), R.style.Theme_EreaderJF_Pdfx)
        val view = PdfView(themedContext).also { pdfView = it }
        addHighlightToSelectionMenu(view)
        return TapObservingLayout(themedContext) { onSingleTap?.invoke() }.apply {
            addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val path = requireArguments().getString(ARG_FILE_PATH).orEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val loader = SandboxedPdfLoader(requireContext().applicationContext, Dispatchers.IO)
                val loaded = loader.openDocument(Uri.fromFile(File(path)), null)
                document = loaded
                pdfView?.pdfDocument = loaded
                // Resaltado de prueba: un rectángulo arriba a la izquierda de la página 1.
                highlights += Highlight(PdfRect(0, 40f, 40f, 300f, 90f), TEST_HIGHLIGHT_COLOR)
                pdfView?.setHighlights(highlights.toList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(getString(R.string.pdfx_load_error, e.javaClass.simpleName + ": " + e.message))
            }
        }
    }

    override fun onDestroyView() {
        pdfView = null
        document?.close()
        document = null
        super.onDestroyView()
    }

    /**
     * "Resaltar" en el menú de selección del propio visor. Lee la selección
     * actual (texto y rectángulos por página), la pinta y la quita.
     */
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
                                highlightCurrentSelection(view)
                                close()
                            },
                        ),
                    )
                }
            },
        )
    }

    private fun highlightCurrentSelection(view: PdfView) {
        val selection = view.currentSelection as? TextSelection
        if (selection == null) {
            toast(getString(R.string.pdfx_selection_empty))
            return
        }
        highlights += selection.bounds.map { Highlight(it, SELECTION_HIGHLIGHT_COLOR) }
        view.setHighlights(highlights.toList())
        view.clearCurrentSelection()
        val pages = selection.bounds.map { it.pageNum + 1 }.distinct().joinToString()
        toast(getString(R.string.pdfx_selection_info, selection.text.length, selection.bounds.size, pages))
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
    }

    /**
     * Contenedor que OBSERVA los toques (no los consume) para detectar un toque
     * simple. `dispatchTouchEvent` ve todos los eventos aunque el `PdfView`
     * bloquee la intercepción durante el scroll o el zoom; `onSingleTapConfirmed`
     * descarta el doble toque (zoom) y la pulsación larga (selección).
     */
    @SuppressLint("ViewConstructor")
    private class TapObservingLayout(context: Context, onTap: () -> Unit) : FrameLayout(context) {
        private val detector = GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    onTap()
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
        private const val ARG_FILE_PATH = "file_path"
        private const val MENU_KEY_HIGHLIGHT = "ereader_highlight"
        private const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
        private const val TEST_HIGHLIGHT_COLOR = 0x80FF80AB.toInt()
        private const val SELECTION_HIGHLIGHT_COLOR = 0x80FFEB3B.toInt()

        fun arguments(filePath: String): Bundle = bundleOf(ARG_FILE_PATH to filePath)
    }
}
