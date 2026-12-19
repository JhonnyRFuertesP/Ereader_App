package com.ereaderjf.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ereaderjf.data.preferences.ReaderPreferencesRepository
import com.ereaderjf.data.repository.BookReaderSettingsRepository
import com.ereaderjf.data.repository.BookRepository
import com.ereaderjf.data.repository.BookmarkRepository
import com.ereaderjf.data.repository.HighlightRepository
import com.ereaderjf.domain.model.ComicReadingDirection
import com.ereaderjf.domain.model.EpubReadingMode
import com.ereaderjf.domain.model.PageMargins
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTextAlign
import com.ereaderjf.domain.model.ReaderTheme
import com.ereaderjf.domain.model.autoAdvanceTransition
import com.ereaderjf.domain.model.effectiveReaderSettings
import com.ereaderjf.domain.model.generalAfterApplyToAll
import com.ereaderjf.domain.model.AutoAdvanceEvent
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.domain.model.hasFixedPages
import com.ereaderjf.domain.model.Bookmark
import com.ereaderjf.domain.model.Highlight
import com.ereaderjf.domain.model.HighlightColor
import com.ereaderjf.reader.PdfAnchorKeys
import com.ereaderjf.reader.PdfArea
import com.ereaderjf.reader.ReaderRepository
import com.ereaderjf.reader.decodePdfAreas
import com.ereaderjf.reader.encodePdfAreas
import com.ereaderjf.reader.decodeOrNull
import com.ereaderjf.reader.isSamePage
import com.ereaderjf.reader.sortedByBookPosition
import com.ereaderjf.reader.toc.ReaderLocation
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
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
    private val bookSettingsRepository: BookReaderSettingsRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val highlightRepository: HighlightRepository,
    private val applicationScope: CoroutineScope,
) : ViewModel() {

    /**
     * La publicación ya está abierta: el ViewModel solo se crea cuando
     * `ReaderRepository.get()` la tiene (en el camino "publicación no
     * disponible" la Activity hace finish() antes de crearlo).
     *
     * Va lo primero: Kotlin inicializa las propiedades en orden, y los ajustes
     * de abajo ya la necesitan.
     */
    private val opened = readerRepository.get(bookId)

    // --- Ajustes de lectura ---------------------------------------------------

    private val generalSettings: StateFlow<ReaderSettings> = preferencesRepository.settings

    /**
     * Ajustes propios del libro (`null` = usa los generales). Empieza con la
     * foto leída al abrir, así el primer valor ya es el correcto.
     */
    private val bookSettings: StateFlow<ReaderSettings?> = bookSettingsRepository.observe(bookId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, opened?.bookSettings)

    /** Los ajustes con los que se lee: generales o del libro, con el tema general. */
    val settings: StateFlow<ReaderSettings> =
        combine(generalSettings, bookSettings, ::effectiveReaderSettings)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = effectiveReaderSettings(generalSettings.value, opened?.bookSettings),
            )

    /** Para el indicador del panel: "Ajustes de este libro" o "Ajustes generales". */
    val usesBookSettings: StateFlow<Boolean> = bookSettings
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, opened?.bookSettings != null)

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

    private val toc: ReaderToc = opened?.publication?.readerToc()
        ?: ReaderToc(entries = emptyList(), links = emptyList(), readingOrder = emptyList())

    private val currentLocator = MutableStateFlow<Locator?>(null)

    /**
     * Resaltados con su `Locator` decodificado, ordenados por posición en el
     * libro y con su capítulo. Igual que los marcadores: se calcula una vez
     * por cambio en Room, en un hilo de fondo. Solo EPUB tiene resaltados.
     */
    private val parsedHighlights: StateFlow<List<ParsedHighlight>> = highlightRepository.observe(bookId)
        .map { list ->
            val parsed = list.map { highlight ->
                val locator = decodeOrNull(highlight.locatorJson) { Locator.fromJSON(JSONObject(it)) }
                val location = locator?.toReaderLocation()
                val chapterIndex = location?.let { findCurrentTocIndex(toc.entries, it, toc.readingOrder) }
                ParsedHighlight(
                    item = HighlightUiItem(
                        highlight = highlight,
                        text = highlightPreviewText(locator?.text?.highlight.orEmpty()),
                        chapterTitle = chapterIndex?.let { toc.entries[it].title } ?: locator?.title,
                    ),
                    locator = locator,
                    location = location,
                    pdfAreas = decodePdfAreas(locator?.locations?.otherLocations?.get(PdfAnchorKeys.AREAS)),
                )
            }
            sortedByBookPosition(parsed, toc.readingOrder) { it.location }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Resaltados de PDF para el visor de androidx.pdf: color y rectángulos
     * por página (guardados en el `Locator`, ver `PdfAnchorKeys.AREAS`). El
     * tinte lo decide la Activity.
     */
    val pdfHighlights: StateFlow<List<PdfHighlightAreas>> = parsedHighlights
        .map { list ->
            list.filter { it.pdfAreas.isNotEmpty() }
                .map { PdfHighlightAreas(it.item.highlight.id, it.item.highlight.color, it.pdfAreas) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Resaltados para la pestaña del panel, ya ordenados. */
    val highlights: StateFlow<List<HighlightUiItem>> = parsedHighlights
        .map { list -> list.map { it.item } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Decoraciones de Readium: una por resaltado con el color del tema actual
     * (cambiar de tema las repinta). Los que tienen el JSON dañado se omiten.
     */
    val highlightDecorations: StateFlow<List<Decoration>> =
        combine(parsedHighlights, settings.map { it.theme }) { list, theme ->
            list.mapNotNull { parsed ->
                parsed.locator?.let { locator ->
                    Decoration(
                        id = parsed.item.highlight.id.toString(),
                        locator = locator,
                        style = Decoration.Style.Highlight(tint = highlightTint(parsed.item.highlight.color, theme)),
                    )
                }
            }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val selectedHighlightId = MutableStateFlow<Long?>(null)

    /**
     * Resaltado tocado en el libro (abre su editor), o `null`. Si se borra,
     * pasa a `null` solo y el editor se cierra.
     */
    val selectedHighlight: StateFlow<HighlightUiItem?> =
        combine(highlights, selectedHighlightId) { list, id ->
            id?.let { selected -> list.firstOrNull { it.highlight.id == selected } }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Marcadores con su `Locator` ya decodificado. Se decodifica una vez por
     * cambio en Room (no en cada página), y en un hilo de fondo. Un JSON
     * dañado deja `locator = null`: el marcador se lista pero no se puede
     * saltar a él ni coincide con ninguna página.
     */
    private val parsedBookmarks: StateFlow<List<ParsedBookmark>> = bookmarkRepository.observe(bookId)
        .map { list ->
            list.map { bookmark ->
                val locator = decodeOrNull(bookmark.locatorJson) { Locator.fromJSON(JSONObject(it)) }
                ParsedBookmark(bookmark, locator, locator?.toReaderLocation())
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Un locator por página. Solo en PDF y CBZ (ver [loadPagePositions]). */
    private val pagePositions = MutableStateFlow<List<Locator>>(emptyList())

    /**
     * Se recalcula cada vez que cambia la página o llegan las posiciones del
     * PDF. En `Dispatchers.Default` para no buscar en el índice en el hilo
     * principal mientras el usuario pasa páginas.
     */
    val navigation: StateFlow<ReaderNavigationUiState> =
        combine(currentLocator, pagePositions, parsedBookmarks) { locator, positions, bookmarks ->
            navigationState(locator, positions.size, bookmarks)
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
        loadPagePositions()
    }

    /**
     * `positions()` solo con páginas fijas: en PDF es una lista de páginas que
     * Pdfium ya conoce y en CBZ, una por imagen. En EPUB recorre el libro
     * entero para calcular posiciones y puede tardar mucho en libros grandes, y
     * no lo necesitamos (el porcentaje ya viene en `totalProgression`).
     */
    private fun loadPagePositions() {
        val publication = opened?.publication ?: return
        if (!opened.format.hasFixedPages) return

        viewModelScope.launch {
            pagePositions.value = withContext(Dispatchers.IO) { publication.positions() }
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

    /** Destino de una página (1-based) en la lista de páginas (PDF y CBZ). */
    fun locatorForPage(page: Int): Locator? = pagePositions.value.getOrNull(page - 1)

    private fun navigationState(
        locator: Locator?,
        pageCount: Int,
        bookmarks: List<ParsedBookmark>,
    ): ReaderNavigationUiState {
        val isPdf = opened?.format?.hasFixedPages == true
        val currentLocation = locator?.toReaderLocation()

        // Ordenados por posición en el libro (lógica pura con tests) y marcando
        // los de la página actual con la misma tolerancia que el botón.
        val bookmarkItems = sortedByBookPosition(bookmarks, toc.readingOrder) { it.location }
            .map { parsed ->
                BookmarkUiItem(
                    bookmark = parsed.bookmark,
                    percent = parsed.bookmark.progression?.let(::totalProgressionToPercent),
                    isOnCurrentPage = currentLocation != null && parsed.location != null &&
                        isSamePage(parsed.location, currentLocation, isPdf),
                )
            }

        if (locator == null || currentLocation == null) {
            return ReaderNavigationUiState(
                entries = toc.entries,
                pageCount = pageCount,
                bookmarks = bookmarkItems,
            )
        }

        val currentIndex = findCurrentTocIndex(
            entries = toc.entries,
            location = currentLocation,
            readingOrder = toc.readingOrder,
        )

        return ReaderNavigationUiState(
            entries = toc.entries,
            currentIndex = currentIndex,
            chapterTitle = currentIndex?.let { toc.entries[it].title } ?: locator.title,
            percent = locator.locations.totalProgression?.let(::totalProgressionToPercent),
            page = if (isPdf) locator.locations.position else null,
            pageCount = pageCount,
            bookmarks = bookmarkItems,
            currentPageBookmarked = bookmarkItems.any { it.isOnCurrentPage },
        )
    }

    // --- Marcadores -----------------------------------------------------------

    /**
     * Botón de la barra: si la página actual tiene marcador(es) se borran
     * directamente; si no, se crea uno con la posición, el capítulo y el
     * porcentaje actuales. El JSON se serializa aquí (síncrono), como al
     * guardar la posición, para que cerrar la publicación no le afecte.
     */
    fun toggleBookmark() {
        val locator = currentLocator.value ?: return
        val state = navigation.value
        val onPage = state.bookmarks.filter { it.isOnCurrentPage }.map { it.bookmark }

        if (onPage.isNotEmpty()) {
            applicationScope.launch { bookmarkRepository.delete(onPage) }
        } else {
            val locatorJson = locator.toJSON().toString()
            val chapterTitle = state.chapterTitle
            val progression = locator.locations.totalProgression
            applicationScope.launch {
                bookmarkRepository.add(bookId, locatorJson, chapterTitle, progression)
            }
        }
    }

    /** Borrar desde la lista. La UI guarda el marcador para poder deshacer. */
    fun deleteBookmark(bookmark: Bookmark) {
        applicationScope.launch { bookmarkRepository.delete(listOf(bookmark)) }
    }

    /** "Deshacer": vuelve con su mismo `id`. */
    fun restoreBookmark(bookmark: Bookmark) {
        applicationScope.launch { bookmarkRepository.restore(listOf(bookmark)) }
    }

    // --- Resaltados ------------------------------------------------------------

    /**
     * "Resaltar" en el menú de selección: se guarda en amarillo. El JSON del
     * locator (con el texto) se serializa aquí, síncrono, como los marcadores.
     */
    fun addHighlight(selectionLocator: Locator) {
        val locatorJson = selectionLocator.toJSON().toString()
        applicationScope.launch {
            highlightRepository.add(bookId, locatorJson, HighlightColor.DEFAULT)
        }
    }

    /**
     * "Resaltar" en el visor de androidx.pdf: se guarda en la misma tabla, con
     * el `Locator` de Readium de la página (compatible con el otro visor), el
     * texto y los rectángulos en `otherLocations`. Sin posiciones aún cargadas
     * no se puede construir el `Locator`, y no se guarda.
     */
    fun addPdfHighlight(text: String, areas: List<PdfArea>) {
        val firstArea = areas.minWithOrNull(compareBy<PdfArea> { it.pageIndex }.thenBy { it.top }) ?: return
        val base = pagePositions.value.getOrNull(firstArea.pageIndex) ?: return
        val locator = base.copy(
            text = Locator.Text(highlight = text),
            locations = base.locations.copy(
                otherLocations = base.locations.otherLocations + (PdfAnchorKeys.AREAS to encodePdfAreas(areas)),
            ),
        )
        addHighlight(locator)
    }

    /**
     * Toque sobre un resaltado en el libro (listener de decoraciones). El id
     * de la decoración es el del resaltado. Devuelve `true` si lo atiende, y
     * entonces Readium no pasa el toque a `onTap` (no se muestran los
     * controles ni se pasa página).
     */
    fun onHighlightTapped(decorationId: String): Boolean {
        val id = decorationId.toLongOrNull() ?: return false
        // Abre un panel (el editor): si estaba avanzando, se pausa.
        onAutoAdvanceEvent(AutoAdvanceEvent.PANEL_OPENED)
        selectedHighlightId.value = id
        return true
    }

    fun dismissHighlightEditor() {
        selectedHighlightId.value = null
    }

    fun setHighlightColor(highlight: Highlight, color: HighlightColor) {
        applicationScope.launch { highlightRepository.setColor(highlight.id, color) }
    }

    fun setHighlightNote(highlight: Highlight, note: String?) {
        applicationScope.launch { highlightRepository.setNote(highlight.id, note) }
    }

    private val _highlightPendingUndo = MutableStateFlow<Highlight?>(null)

    /**
     * Resaltado borrado desde el editor, pendiente de ofrecer "Deshacer" en el
     * lector (el editor se cierra al borrar). Desde la pestaña del panel no se
     * usa: el panel tiene su propio Snackbar.
     */
    val highlightPendingUndo: StateFlow<Highlight?> = _highlightPendingUndo.asStateFlow()

    /**
     * @param offerUndoInReader `true` al borrar desde el editor: el Snackbar
     *        sale en el lector. Desde el panel, `false` (lo gestiona el panel).
     */
    fun deleteHighlight(highlight: Highlight, offerUndoInReader: Boolean) {
        if (selectedHighlightId.value == highlight.id) selectedHighlightId.value = null
        if (offerUndoInReader) _highlightPendingUndo.value = highlight
        applicationScope.launch { highlightRepository.delete(highlight) }
    }

    /** El Snackbar del lector ya se mostró (con o sin "Deshacer"). */
    fun consumeHighlightUndo() {
        _highlightPendingUndo.value = null
    }

    /** "Deshacer": vuelve con su mismo `id` (y su color y nota). */
    fun restoreHighlight(highlight: Highlight) {
        applicationScope.launch { highlightRepository.restore(highlight) }
    }

    /** `null` si el JSON está dañado: la UI no navega. */
    fun locatorForHighlight(highlight: Highlight): Locator? =
        parsedHighlights.value.firstOrNull { it.item.highlight.id == highlight.id }?.locator

    /** `null` si el JSON está dañado: la UI no navega. */
    fun locatorForBookmark(bookmark: Bookmark): Locator? =
        parsedBookmarks.value.firstOrNull { it.bookmark.id == bookmark.id }?.locator

    // Los ajustes se escriben en applicationScope: si el usuario cambia algo y
    // sale enseguida, la escritura no debe cancelarse con el ViewModel.

    /**
     * Cualquier cambio dentro de un libro (salvo el tema) es SOLO de ese libro:
     * se guarda la fila completa con los ajustes actuales más el cambio. Si el
     * libro usaba los generales, desde aquí tiene ajustes propios.
     */
    private fun updateBookSettings(change: (ReaderSettings) -> ReaderSettings) {
        val newSettings = change(settings.value)
        applicationScope.launch { bookSettingsRepository.save(bookId, newSettings) }
    }

    fun increaseFontSize() = updateBookSettings { it.increaseFontSize() }

    fun decreaseFontSize() = updateBookSettings { it.decreaseFontSize() }

    fun setFontFamily(fontFamily: ReaderFontFamily) = updateBookSettings { it.copy(fontFamily = fontFamily) }

    fun increaseLineHeight() = updateBookSettings { it.increaseLineHeight() }

    fun decreaseLineHeight() = updateBookSettings { it.decreaseLineHeight() }

    fun setOriginalLineHeight() = updateBookSettings { it.originalLineHeight() }

    fun setPageMargins(margins: PageMargins) = updateBookSettings { it.copy(pageMargins = margins) }

    fun setTextAlign(textAlign: ReaderTextAlign) = updateBookSettings { it.copy(textAlign = textAlign) }

    fun setReadingMode(mode: EpubReadingMode) = updateBookSettings { it.copy(readingMode = mode) }

    fun setPdfScrollAxis(axis: PdfScrollAxis) = updateBookSettings { it.copy(pdfScrollAxis = axis) }

    fun setPdfApplyTheme(apply: Boolean) = updateBookSettings { it.copy(pdfApplyTheme = apply) }

    fun setComicReadingDirection(direction: ComicReadingDirection) =
        updateBookSettings { it.copy(comicReadingDirection = direction) }

    /** "Valores originales": Texto y Página por defecto, solo en este libro. */
    fun restoreOriginalValues() = updateBookSettings { it.resetEpub() }

    /** El tema es siempre global. */
    fun setTheme(theme: ReaderTheme) {
        applicationScope.launch { preferencesRepository.setTheme(theme) }
    }

    /**
     * "Aplicar a todos los libros": los ajustes de este libro pasan a ser los
     * generales (sin tocar el tema). El libro conserva su fila y los demás
     * libros con ajustes propios no cambian.
     */
    fun applyToAllBooks() {
        val book = bookSettings.value ?: return
        val newGeneral = generalAfterApplyToAll(generalSettings.value, book)
        applicationScope.launch { preferencesRepository.saveTextAndPage(newGeneral) }
    }

    /** "Usar ajustes generales": borra los ajustes propios del libro. */
    fun useGeneralSettings() {
        applicationScope.launch { bookSettingsRepository.delete(bookId) }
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
        // Misma posición que la última guardada (p. ej. guardado al pausar y
        // luego el debounce, u onStop sin haberse movido): no se escribe otra vez.
        if (locatorJson == lastSavedLocatorJson) return
        lastSavedLocatorJson = locatorJson
        val progress = (locator.locations.totalProgression ?: 0.0).toFloat()

        applicationScope.launch {
            bookRepository.saveReadingPosition(bookId, locatorJson, progress)
        }
    }

    /** Solo se toca desde el hilo principal (Activity y colectores de UI). */
    private var lastSavedLocatorJson: String? = null

    // --- Avance automático -----------------------------------------------------

    /** Velocidad 1..10, ajuste general (no por libro). */
    val autoAdvanceSpeed: StateFlow<Int> = preferencesRepository.autoAdvanceSpeed

    private val _autoAdvancePlaying = MutableStateFlow(false)

    /** Empieza siempre en pausa: solo se reanuda con el botón. */
    val autoAdvancePlaying: StateFlow<Boolean> = _autoAdvancePlaying.asStateFlow()

    /** Archivos del libro en orden, para que el avance sepa cuál es el último. */
    val readingOrder: List<String> get() = toc.readingOrder

    /**
     * Aplica un evento a la máquina de estados pura y ejecuta sus efectos.
     * Devuelve si el toque debe consumirse (avanzando, un toque solo pausa).
     */
    fun onAutoAdvanceEvent(event: AutoAdvanceEvent): Boolean {
        val transition = autoAdvanceTransition(_autoAdvancePlaying.value, event)
        _autoAdvancePlaying.value = transition.isPlaying
        if (transition.showControls) _controlsVisible.value = true
        if (transition.hideControls) _controlsVisible.value = false
        if (transition.saveNow) currentLocator.value?.let(::savePosition)
        return transition.consumeTap
    }

    /** Botón reproducir / pausa de la barra inferior. */
    fun toggleAutoAdvance() {
        onAutoAdvanceEvent(
            if (_autoAdvancePlaying.value) AutoAdvanceEvent.PAUSE_PRESSED else AutoAdvanceEvent.PLAY_PRESSED,
        )
    }

    fun increaseAutoAdvanceSpeed() = changeAutoAdvanceSpeed(+1)

    fun decreaseAutoAdvanceSpeed() = changeAutoAdvanceSpeed(-1)

    private fun changeAutoAdvanceSpeed(delta: Int) {
        val newSpeed = AutoAdvanceSpeed.normalize(autoAdvanceSpeed.value + delta)
        applicationScope.launch { preferencesRepository.setAutoAdvanceSpeed(newSpeed) }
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
            bookSettingsRepository: BookReaderSettingsRepository,
            bookmarkRepository: BookmarkRepository,
            highlightRepository: HighlightRepository,
            applicationScope: CoroutineScope,
        ) = viewModelFactory {
            initializer {
                ReaderViewModel(
                    bookId = bookId,
                    readerRepository = readerRepository,
                    bookRepository = bookRepository,
                    preferencesRepository = preferencesRepository,
                    bookSettingsRepository = bookSettingsRepository,
                    bookmarkRepository = bookmarkRepository,
                    highlightRepository = highlightRepository,
                    applicationScope = applicationScope,
                )
            }
        }
    }
}

/** Marcador con su posición ya decodificada (ver `parsedBookmarks`). */
private data class ParsedBookmark(
    val bookmark: Bookmark,
    val locator: Locator?,
    val location: ReaderLocation?,
)

/** Resaltado con su posición ya decodificada (ver `parsedHighlights`). */
private data class ParsedHighlight(
    val item: HighlightUiItem,
    val locator: Locator?,
    val location: ReaderLocation?,
    /** Solo resaltados creados con el visor de androidx.pdf. */
    val pdfAreas: List<PdfArea>,
)

/** Resaltado de PDF listo para pintar en el visor de androidx.pdf. */
data class PdfHighlightAreas(val id: Long, val color: HighlightColor, val areas: List<PdfArea>)
