package com.ereaderjf.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ereaderjf.data.preferences.ReaderPreferencesRepository
import com.ereaderjf.data.repository.BookRepository
import com.ereaderjf.domain.model.EpubReadingMode
import com.ereaderjf.domain.model.PageMargins
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTextAlign
import com.ereaderjf.domain.model.ReaderTheme
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.reader.ReaderRepository
import com.ereaderjf.reader.toc.ReaderToc
import com.ereaderjf.reader.toc.findCurrentTocIndex
import com.ereaderjf.reader.toc.readerToc
import com.ereaderjf.reader.toc.toReaderLocation
import com.ereaderjf.reader.totalProgressionToPercent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.positions

/**
 * Estado del lector: título, ajustes de lectura, índice y progreso, guardar
 * la posición y cerrar la publicación al salir.
 *
 * El libro lo pinta el navigator por su cuenta; aquí solo está lo que necesitan
 * los controles superpuestos (barras superior e inferior, ajustes e índice).
 */
class ReaderViewModel(
    private val bookId: Long,
    private val readerRepository: ReaderRepository,
    private val bookRepository: BookRepository,
    private val preferencesRepository: ReaderPreferencesRepository,
    private val applicationScope: CoroutineScope,
) : ViewModel() {

    val settings: StateFlow<ReaderSettings> = preferencesRepository.settings

    private val _bookTitle = MutableStateFlow<String?>(null)

    /** `null` mientras se carga (o si el libro ya no existe). */
    val bookTitle: StateFlow<String?> = _bookTitle.asStateFlow()

    private val _controlsVisible = MutableStateFlow(false)

    /** Barra superior visible. Vive aquí para sobrevivir a una rotación. */
    val controlsVisible: StateFlow<Boolean> = _controlsVisible.asStateFlow()

    fun toggleControls() {
        _controlsVisible.value = !_controlsVisible.value
    }

    fun hideControls() {
        _controlsVisible.value = false
    }

    // --- Índice y progreso ------------------------------------------------

    /**
     * La publicación ya está abierta: el ViewModel solo se crea cuando
     * `ReaderRepository.get()` la tiene (en el camino "publicación no
     * disponible" la Activity hace finish() antes de crearlo).
     */
    private val opened = readerRepository.get(bookId)
    private val toc: ReaderToc = opened?.publication?.readerToc()
        ?: ReaderToc(entries = emptyList(), links = emptyList(), readingOrder = emptyList())

    private val currentLocator = MutableStateFlow<Locator?>(null)

    /** Un locator por página. Solo se calcula en PDF (ver [loadPdfPositions]). */
    private val pdfPositions = MutableStateFlow<List<Locator>>(emptyList())

    /**
     * Se recalcula cada vez que cambia la página o llegan las posiciones del
     * PDF. En `Dispatchers.Default` para no buscar en el índice en el hilo
     * principal mientras el usuario pasa páginas.
     */
    val navigation: StateFlow<ReaderNavigationUiState> =
        combine(currentLocator, pdfPositions) { locator, positions ->
            navigationState(locator, positions.size)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = ReaderNavigationUiState(entries = toc.entries),
            )

    init {
        viewModelScope.launch {
            _bookTitle.value = bookRepository.findById(bookId)?.title
        }
        loadPdfPositions()
    }

    /**
     * `positions()` solo en PDF: allí es una lista de páginas que Pdfium ya
     * conoce. En EPUB recorre el libro entero para calcular posiciones y puede
     * tardar mucho en libros grandes, y no lo necesitamos (el porcentaje ya
     * viene en `totalProgression`).
     */
    private fun loadPdfPositions() {
        val publication = opened?.publication ?: return
        if (opened.format != BookFormat.PDF) return

        viewModelScope.launch {
            pdfPositions.value = withContext(Dispatchers.IO) { publication.positions() }
        }
    }

    /** La Activity reenvía aquí cada cambio de `navigator.currentLocator`. */
    fun onLocatorChanged(locator: Locator) {
        currentLocator.value = locator
    }

    /**
     * Destino de una entrada del índice. `null` si el enlace no apunta a nada
     * del libro (`locatorFromLink` no encuentra el recurso): la UI no navega.
     */
    fun locatorForEntry(index: Int): Locator? {
        val link = toc.links.getOrNull(index) ?: return null
        return opened?.publication?.locatorFromLink(link)
    }

    /** Destino de una página (1-based) en la lista de páginas del PDF. */
    fun locatorForPage(page: Int): Locator? = pdfPositions.value.getOrNull(page - 1)

    private fun navigationState(locator: Locator?, pageCount: Int): ReaderNavigationUiState {
        if (locator == null) {
            return ReaderNavigationUiState(entries = toc.entries, pageCount = pageCount)
        }

        val currentIndex = findCurrentTocIndex(
            entries = toc.entries,
            location = locator.toReaderLocation(),
            readingOrder = toc.readingOrder,
        )
        val isPdf = opened?.format == BookFormat.PDF

        return ReaderNavigationUiState(
            entries = toc.entries,
            currentIndex = currentIndex,
            chapterTitle = currentIndex?.let { toc.entries[it].title } ?: locator.title,
            percent = locator.locations.totalProgression?.let(::totalProgressionToPercent),
            page = if (isPdf) locator.locations.position else null,
            pageCount = pageCount,
        )
    }

    // Los ajustes se escriben en applicationScope: si el usuario cambia el tema
    // y sale enseguida, la escritura no debe cancelarse con el ViewModel.

    fun increaseFontSize() {
        val newSize = settings.value.increaseFontSize().fontSize
        applicationScope.launch { preferencesRepository.setFontSize(newSize) }
    }

    fun decreaseFontSize() {
        val newSize = settings.value.decreaseFontSize().fontSize
        applicationScope.launch { preferencesRepository.setFontSize(newSize) }
    }

    fun setTheme(theme: ReaderTheme) {
        applicationScope.launch { preferencesRepository.setTheme(theme) }
    }

    fun setFontFamily(fontFamily: ReaderFontFamily) {
        applicationScope.launch { preferencesRepository.setFontFamily(fontFamily) }
    }

    fun increaseLineHeight() {
        val newValue = settings.value.increaseLineHeight().lineHeight
        applicationScope.launch { preferencesRepository.setLineHeight(newValue) }
    }

    fun decreaseLineHeight() {
        val newValue = settings.value.decreaseLineHeight().lineHeight
        applicationScope.launch { preferencesRepository.setLineHeight(newValue) }
    }

    fun setOriginalLineHeight() {
        applicationScope.launch { preferencesRepository.setLineHeight(null) }
    }

    fun setPageMargins(margins: PageMargins) {
        applicationScope.launch { preferencesRepository.setPageMargins(margins) }
    }

    fun setTextAlign(textAlign: ReaderTextAlign) {
        applicationScope.launch { preferencesRepository.setTextAlign(textAlign) }
    }

    fun setReadingMode(mode: EpubReadingMode) {
        applicationScope.launch { preferencesRepository.setReadingMode(mode) }
    }

    /** Texto y Página a sus valores por defecto; el tema se mantiene. */
    fun resetEpubSettings() {
        applicationScope.launch { preferencesRepository.resetEpubTextAndPage() }
    }

    fun setPdfScrollAxis(axis: PdfScrollAxis) {
        applicationScope.launch { preferencesRepository.setPdfScrollAxis(axis) }
    }

    /**
     * Serializa el locator aquí (síncrono) y escribe con [applicationScope].
     *
     * El JSON se construye antes de lanzar la corrutina para que el guardado no
     * dependa de la publicación: `onCleared()` la cierra y ese cierre no puede
     * afectar a una escritura que solo necesita el texto del locator. Además,
     * `applicationScope` no se cancela al cerrar la Activity, así que el último
     * guardado no se pierde justo al salir del lector.
     */
    fun savePosition(locator: Locator) {
        val locatorJson = locator.toJSON().toString()
        val progress = (locator.locations.totalProgression ?: 0.0).toFloat()

        applicationScope.launch {
            bookRepository.saveReadingPosition(bookId, locatorJson, progress)
        }
    }

    override fun onCleared() {
        readerRepository.close(bookId)
    }

    companion object {
        fun factory(
            bookId: Long,
            readerRepository: ReaderRepository,
            bookRepository: BookRepository,
            preferencesRepository: ReaderPreferencesRepository,
            applicationScope: CoroutineScope,
        ) = viewModelFactory {
            initializer {
                ReaderViewModel(
                    bookId = bookId,
                    readerRepository = readerRepository,
                    bookRepository = bookRepository,
                    preferencesRepository = preferencesRepository,
                    applicationScope = applicationScope,
                )
            }
        }
    }
}
