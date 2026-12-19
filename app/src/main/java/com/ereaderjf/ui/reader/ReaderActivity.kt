package com.ereaderjf.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.view.ActionMode
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commitNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.ereaderjf.EreaderApplication
import com.ereaderjf.R
import com.ereaderjf.domain.model.AutoAdvanceEvent
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.domain.model.ComicReadingDirection
import com.ereaderjf.domain.model.HighlightColor
import com.ereaderjf.domain.model.ReaderTheme
import com.ereaderjf.ui.reader.comic.ComicReaderFragment
import com.ereaderjf.ui.reader.pdfx.PdfxCompatibility
import com.ereaderjf.ui.reader.pdfx.PdfxHighlight
import com.ereaderjf.ui.reader.pdfx.PdfxReaderFragment
import com.ereaderjf.domain.model.PositionSavePolicy
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.effectiveReaderSettings
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Navigator
import org.readium.r2.navigator.OverflowableNavigator
import org.readium.r2.navigator.SelectableNavigator
import org.readium.r2.navigator.VisualNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.DragEvent
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.pdf.PdfNavigatorFragment
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.epub.EpubLayout
import org.readium.r2.shared.publication.presentation.presentation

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
            preferencesRepository = container.readerPreferencesRepository,
            bookSettingsRepository = container.bookReaderSettingsRepository,
            bookmarkRepository = container.bookmarkRepository,
            highlightRepository = container.highlightRepository,
            applicationScope = container.applicationScope,
        )
    }

    /** Navigator de Readium, para lo que es exclusivo de Readium (toques, decoraciones, ajustes, selección). */
    private var navigator: Navigator? = null

    /** Visor en uso (Readium o androidx.pdf), para el código común. */
    private var viewer: ReaderViewer? = null

    private var autoAdvanceController: AutoAdvanceController? = null

    /**
     * Últimos ajustes que tiene el navigator (los iniciales de la factory o los
     * últimos enviados). Sirve para no llamar a `submitPreferences` si nada
     * cambió: el `StateFlow` reemite su valor cada vez que la Activity vuelve
     * a STARTED.
     */
    private var appliedSettings: ReaderSettings? = null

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
        //
        // Las preferencias iniciales salen de los ajustes generales
        // (`settings.value`) y de los del libro, que `ReaderRepository.open()`
        // leyó de Room antes de navegar (aquí no se puede consultar Room). No hay riesgo de
        // pintar con un tema equivocado al recrear la Activity tras morir el
        // proceso: ese caso es justo el de "publicación no disponible"
        // (super.onCreate(null) + finish), que no muestra ningún libro. En una
        // apertura normal, DataStore ya cargó mientras la biblioteca abría la
        // publicación (`SharingStarted.Eagerly`).
        supportFragmentManager.fragmentFactory = if (opened != null) {
            // Generales o del libro (leídos al abrir), con el tema general.
            val initialSettings = effectiveReaderSettings(
                general = container.readerPreferencesRepository.settings.value,
                book = opened.bookSettings,
            )
            appliedSettings = initialSettings
            createNavigatorFactory(
                opened = opened,
                settings = initialSettings,
                // Solo se usa al seleccionar texto, cuando el navigator y el
                // ViewModel ya existen; crearlo aquí no los necesita aún.
                selectionCallback = SelectionActionModeCallback(
                    onAction = ::onSelectionAction,
                    onSelectionStarted = { viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.SELECTION_STARTED) },
                ),
            )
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

        // Diseño fijo: Readium ajusta la página al ANCHO (modo "overview" del
        // WebView), así que en horizontal una página vertical sale cortada y
        // no se puede desplazar. Se lee siempre en vertical.
        val isFixedLayout = opened.format == BookFormat.EPUB &&
            opened.publication.metadata.presentation.layout == EpubLayout.FIXED
        if (isFixedLayout) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT

        // Experimento: PDF con androidx.pdf si el teléfono es compatible (y hay
        // una posición inicial que darle); si no, el visor de Readium de
        // siempre. EPUB no cambia.
        val pdfxInitialLocator = if (opened.format == BookFormat.PDF && PdfxCompatibility.isDeviceSupported()) {
            opened.initialLocator
                ?: opened.publication.readingOrder.firstOrNull()?.let(opened.publication::locatorFromLink)
        } else {
            null
        }
        val usePdfx = pdfxInitialLocator != null

        // CBZ: visor propio. Necesita una página inicial (la guardada o la primera).
        val comicInitialLocator = if (opened.format == BookFormat.CBZ) {
            opened.initialLocator
                ?: opened.publication.readingOrder.firstOrNull()?.let(opened.publication::locatorFromLink)
                ?: run {
                    Toast.makeText(this, R.string.comic_open_error, Toast.LENGTH_LONG).show()
                    closingWithoutPublication = true
                    finish()
                    return
                }
        } else {
            null
        }

        if (savedInstanceState == null) {
            if (opened.format == BookFormat.PDF) showPdfxDeviceInfo(usePdfx)
            supportFragmentManager.commitNow {
                if (comicInitialLocator != null) {
                    add(
                        R.id.reader_fragment_container,
                        ComicReaderFragment::class.java,
                        ComicReaderFragment.arguments(
                            bookId = bookId,
                            initialLocatorJson = comicInitialLocator.toJSON().toString(),
                            rightToLeft = appliedSettings?.comicReadingDirection ==
                                ComicReadingDirection.RIGHT_TO_LEFT,
                        ),
                        COMIC_TAG,
                    )
                } else if (pdfxInitialLocator != null) {
                    add(
                        R.id.reader_fragment_container,
                        PdfxReaderFragment::class.java,
                        PdfxReaderFragment.arguments(
                            bookId = bookId,
                            filePath = opened.filePath,
                            initialLocatorJson = pdfxInitialLocator.toJSON().toString(),
                        ),
                        PDFX_TAG,
                    )
                } else {
                    // Se añade la clase, no una instancia: el constructor del
                    // navigator es `internal` y es la factory la que lo construye.
                    add(
                        R.id.reader_fragment_container,
                        navigatorClass(opened.format),
                        null,
                        NAVIGATOR_TAG,
                    )
                }
            }
        }

        bindNavigator()
        bindPdfx()
        bindComic()
        bindControls(
            format = opened.format,
            usesPdfxViewer = usePdfx,
            isFixedLayout = isFixedLayout,
        )
    }

    /**
     * Barra superior y panel de ajustes en Compose, encima del navigator.
     *
     * Los colores de los controles siguen al tema de lectura
     * ([ReaderControlsTheme]): claro, sepia cálido u oscuro, para que barras y
     * paneles casen con la página.
     */
    private fun bindControls(format: BookFormat, usesPdfxViewer: Boolean, isFixedLayout: Boolean) {
        // Fuentes de muestra del panel: se preparan una vez aquí porque
        // necesitan `assets`, y los composables no deben tocar el Context.
        val fontPreviews = previewFontFamilies(assets)
        val settingsActions = ReaderSettingsActions(
            onDecreaseFontSize = viewModel::decreaseFontSize,
            onIncreaseFontSize = viewModel::increaseFontSize,
            onFontFamilySelected = viewModel::setFontFamily,
            onDecreaseLineHeight = viewModel::decreaseLineHeight,
            onIncreaseLineHeight = viewModel::increaseLineHeight,
            onOriginalLineHeight = viewModel::setOriginalLineHeight,
            onTextAlignSelected = viewModel::setTextAlign,
            onPageMarginsSelected = viewModel::setPageMargins,
            onReadingModeSelected = viewModel::setReadingMode,
            onThemeSelected = viewModel::setTheme,
            onPdfScrollAxisSelected = viewModel::setPdfScrollAxis,
            onPdfApplyThemeChanged = viewModel::setPdfApplyTheme,
            onComicReadingDirectionSelected = viewModel::setComicReadingDirection,
            onRestoreOriginal = viewModel::restoreOriginalValues,
            onApplyToAll = viewModel::applyToAllBooks,
            onUseGeneral = viewModel::useGeneralSettings,
        )

        val highlightActions = HighlightActions(
            onSelected = { highlight -> goTo(viewModel.locatorForHighlight(highlight)) },
            onColorSelected = viewModel::setHighlightColor,
            onSaveNote = viewModel::setHighlightNote,
            onDeleteFromEditor = { highlight -> viewModel.deleteHighlight(highlight, offerUndoInReader = true) },
            onDeleteFromList = { highlight -> viewModel.deleteHighlight(highlight, offerUndoInReader = false) },
            onRestore = viewModel::restoreHighlight,
            onDismissEditor = viewModel::dismissHighlightEditor,
        )

        findViewById<ComposeView>(R.id.reader_controls).setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val usesBookSettings by viewModel.usesBookSettings.collectAsStateWithLifecycle()
            val title by viewModel.bookTitle.collectAsStateWithLifecycle()
            val controlsVisible by viewModel.controlsVisible.collectAsStateWithLifecycle()
            val navigation by viewModel.navigation.collectAsStateWithLifecycle()
            val highlights by viewModel.highlights.collectAsStateWithLifecycle()
            val selectedHighlight by viewModel.selectedHighlight.collectAsStateWithLifecycle()

            ReaderControlsTheme(readerTheme = settings.theme) {
                ReaderControls(
                    visible = controlsVisible,
                    title = title,
                    format = format,
                    usesPdfxViewer = usesPdfxViewer,
                    isFixedLayout = isFixedLayout,
                    settings = settings,
                    usesBookSettings = usesBookSettings,
                    fontPreviews = fontPreviews,
                    settingsActions = settingsActions,
                    navigation = navigation,
                    onBack = ::finish,
                    onToggleBookmark = viewModel::toggleBookmark,
                    onTocEntrySelected = { index -> goTo(viewModel.locatorForEntry(index)) },
                    onPageSelected = { page -> goTo(viewModel.locatorForPage(page)) },
                    onBookmarkSelected = { bookmark -> goTo(viewModel.locatorForBookmark(bookmark)) },
                    onDeleteBookmark = viewModel::deleteBookmark,
                    onRestoreBookmark = viewModel::restoreBookmark,
                    highlights = highlights,
                    selectedHighlight = selectedHighlight,
                    highlightActions = highlightActions,
                    onPanelOpened = { viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.PANEL_OPENED) },
                )
            }
        }

        findViewById<ComposeView>(R.id.reader_progress).setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val controlsVisible by viewModel.controlsVisible.collectAsStateWithLifecycle()
            val navigation by viewModel.navigation.collectAsStateWithLifecycle()

            val pendingUndo by viewModel.highlightPendingUndo.collectAsStateWithLifecycle()
            val autoAdvancePlaying by viewModel.autoAdvancePlaying.collectAsStateWithLifecycle()
            val autoAdvanceSpeed by viewModel.autoAdvanceSpeed.collectAsStateWithLifecycle()

            ReaderControlsTheme(readerTheme = settings.theme) {
                ReaderBottomArea(
                    controlsVisible = controlsVisible,
                    navigation = navigation,
                    autoAdvance = AutoAdvanceUiState(
                        isPlaying = autoAdvancePlaying,
                        speed = autoAdvanceSpeed,
                        onTogglePlay = viewModel::toggleAutoAdvance,
                        onSlower = viewModel::decreaseAutoAdvanceSpeed,
                        onFaster = viewModel::increaseAutoAdvanceSpeed,
                    ),
                    highlightPendingUndo = pendingUndo,
                    onUndoHighlight = viewModel::restoreHighlight,
                    onUndoShown = viewModel::consumeHighlightUndo,
                )
            }
        }
    }

    /**
     * Los navigators de Readium están marcados como API experimental, así que
     * el opt-in se limita a esta función y no al archivo entero.
     */
    @OptIn(ExperimentalReadiumApi::class)
    private fun navigatorClass(format: BookFormat): Class<out Fragment> = when (format) {
        BookFormat.EPUB -> EpubNavigatorFragment::class.java
        BookFormat.PDF -> PdfNavigatorFragment::class.java
        // No pasa por aquí (tiene su propio Fragment), pero el `when` es exhaustivo.
        BookFormat.CBZ -> ComicReaderFragment::class.java
    }

    /**
     * Navigator de Readium: lo exclusivo de Readium (toques, decoraciones,
     * filtro de tema en Pdfium, ajustes en vivo) y, después, el código común
     * a través de [ReadiumViewer].
     */
    private fun bindNavigator() {
        val navigator = supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG) as? Navigator
            ?: return
        this.navigator = navigator

        registerTapListeners(navigator)
        bindHighlights(navigator)
        bindPdfTheme(navigator)

        // Cambios de ajustes en vivo: el navigator se actualiza sin recrearse,
        // así que la posición de lectura se conserva.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings.collect { settings ->
                    if (settings != appliedSettings) {
                        navigator.submitSettings(settings)
                        appliedSettings = settings
                    }
                }
            }
        }

        bindViewer(
            ReadiumViewer(
                navigator = navigator,
                readingOrder = viewModel.readingOrder,
                density = resources.displayMetrics.density,
            ),
        )
    }

    /**
     * Código común a cualquier visor ([ReaderViewer]): avance automático,
     * guardado de posición y posición actual (barra inferior, índice,
     * marcadores).
     */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private fun bindViewer(viewer: ReaderViewer) {
        this.viewer = viewer
        bindAutoAdvance(viewer)

        // Guardado de posición. En pausa, debounce de 1 s (cuando la posición
        // deja de cambiar). Con el avance automático la posición cambia sin
        // parar y el debounce no dispararía nunca: se muestrea como mucho una
        // vez cada 15 s (y al pausar se guarda en el momento, en el ViewModel).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.autoAdvancePlaying
                    .flatMapLatest { playing ->
                        if (playing) {
                            viewer.currentLocator.sample(PositionSavePolicy.SAMPLE_WHILE_PLAYING_MS)
                        } else {
                            viewer.currentLocator.debounce(PositionSavePolicy.DEBOUNCE_MS)
                        }
                    }
                    .collect { locator -> viewModel.savePosition(locator) }
            }
        }

        // Sin debounce, aparte del guardado: el capítulo y la página de la
        // barra inferior y del índice se actualizan en cuanto cambia la página.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewer.currentLocator.collect(viewModel::onLocatorChanged)
            }
        }
    }

    /** Experimento: SDK y extensión detectados, y qué visor se usa. */
    private fun showPdfxDeviceInfo(usePdfx: Boolean) {
        val extension = PdfxCompatibility.currentExtensionS()?.toString() ?: "—"
        val viewer = getString(if (usePdfx) R.string.pdfx_viewer_androidx else R.string.pdfx_viewer_readium)
        Toast.makeText(
            this,
            getString(R.string.pdfx_device_info, Build.VERSION.SDK_INT, extension, viewer),
            Toast.LENGTH_LONG,
        ).show()
    }

    /**
     * Visor PDF de androidx.pdf (si es el que se usa): toques, selección,
     * resaltados y filtro de tema, y el código común a través de su
     * [ReaderViewer]. Solo conoce nuestras clases del paquete `pdfx`, ningún
     * tipo de androidx.pdf.
     */
    private fun bindPdfx() {
        val fragment = supportFragmentManager.findFragmentByTag(PDFX_TAG) as? PdfxReaderFragment ?: return

        // Avanzando, un toque solo pausa y muestra la barra; en pausa, muestra/oculta.
        fragment.onSingleTap = {
            if (!viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.TAP)) viewModel.toggleControls()
        }
        fragment.onHighlightTapped = { id -> viewModel.onHighlightTapped(id.toString()) }
        fragment.onHighlightRequested = viewModel::addPdfHighlight
        fragment.onSelectionStarted = { viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.SELECTION_STARTED) }

        // El visor pinta el color tal cual y el filtro de tema lo transforma
        // después: se usa la paleta clara con transparencia (como Readium en EPUB).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.pdfHighlights.collect { list ->
                    fragment.setHighlights(
                        list.map { PdfxHighlight(it.id, pdfxHighlightColor(it.color), it.areas) },
                    )
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings
                    .map { settings -> if (settings.pdfApplyTheme) settings.theme else null }
                    .distinctUntilChanged()
                    .collect { theme ->
                        val view = fragment.view ?: return@collect
                        applyPdfThemeFilter(view, theme?.let(::pdfThemeMatrix))
                    }
            }
        }

        bindViewer(fragment.viewer)
    }

    /**
     * Visor de cómics (CBZ), si es el que se usa: toques (según la dirección
     * de lectura), deslizamiento, colores del tema y el código común a través
     * de su [ReaderViewer].
     */
    private fun bindComic() {
        val fragment = supportFragmentManager.findFragmentByTag(COMIC_TAG) as? ComicReaderFragment ?: return

        // Avanzando, un toque solo pausa y muestra la barra (no pasa página).
        fragment.onTap = { action ->
            if (!viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.TAP)) {
                when (action) {
                    ComicTapAction.TOGGLE_CONTROLS -> viewModel.toggleControls()
                    ComicTapAction.NEXT -> fragment.goBy(1)
                    ComicTapAction.PREVIOUS -> fragment.goBy(-1)
                }
            }
        }
        fragment.onUserSwipe = { viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.DRAG) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings
                    .map { it.theme.palette() }
                    .distinctUntilChanged()
                    .collect { palette -> fragment.setColors(palette.background, palette.content) }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings
                    .map { it.comicReadingDirection == ComicReadingDirection.RIGHT_TO_LEFT }
                    .distinctUntilChanged()
                    .collect(fragment::setRightToLeft)
            }
        }

        bindViewer(fragment.viewer)
    }

    /** Tinte claro con la misma transparencia que Readium usa en EPUB (`HIGHLIGHT_ALPHA`). */
    private fun pdfxHighlightColor(color: HighlightColor): Int {
        val alpha = (HIGHLIGHT_ALPHA * 255).roundToInt()
        return (alpha shl 24) or (highlightTint(color, ReaderTheme.LIGHT) and 0x00FFFFFF)
    }

    /**
     * Avance automático: el controlador avanza mientras el ViewModel diga
     * "reproduciendo" (y con la velocidad guardada), y la pantalla se mantiene
     * encendida solo entonces. Al salir del lector se pausa en [onStop].
     */
    private fun bindAutoAdvance(viewer: ReaderViewer) {
        val controller = AutoAdvanceController(
            scope = lifecycleScope,
            viewer = viewer,
            onReachedEnd = { viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.REACHED_END) },
            onUserMoved = { viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.DRAG) },
        )
        autoAdvanceController = controller

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.autoAdvancePlaying, viewModel.autoAdvanceSpeed, ::Pair)
                    .distinctUntilChanged()
                    .collect { (playing, speed) ->
                        if (playing) controller.start(speed) else controller.stop()
                        setKeepScreenOn(playing)
                    }
            }
        }
    }

    private fun setKeepScreenOn(keepOn: Boolean) {
        if (keepOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /**
     * Tema en PDF: filtro de color sobre la vista del navigator, en una capa
     * hardware. Se aplica en vivo (sin recargar el documento ni perder la
     * página) y se rehace solo cuando cambia el tema o el interruptor del libro.
     *
     * Se usa la vista pública del navigator (`publicationView`) y no el modo
     * noche del visor (`PDFView.setNightMode`), que solo invierte colores y
     * está dentro del fragment interno de Readium.
     */
    @OptIn(ExperimentalReadiumApi::class)
    private fun bindPdfTheme(navigator: Navigator) {
        if (navigator !is PdfNavigatorFragment<*, *>) return

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings
                    .map { settings -> if (settings.pdfApplyTheme) settings.theme else null }
                    .distinctUntilChanged()
                    .collect { theme ->
                        // En STARTED la vista ya existe, también tras girar la pantalla.
                        val view = navigator.view ?: return@collect
                        applyPdfThemeFilter(view, theme?.let(::pdfThemeMatrix))
                    }
            }
        }
    }

    /**
     * `LAYER_TYPE_HARDWARE` con un `Paint` filtrado: la vista se dibuja en una
     * textura y se compone con la matriz en la GPU. Sin matriz (tema claro o
     * interruptor apagado) se quita la capa para no gastar memoria de más.
     */
    private fun applyPdfThemeFilter(view: View, matrix: FloatArray?) {
        if (matrix == null) {
            view.setLayerType(View.LAYER_TYPE_NONE, null)
        } else {
            val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
            view.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        }
    }

    /**
     * Resaltados (solo EPUB: el navigator PDF no es `DecorableNavigator`).
     *
     * - Se dibujan con `applyDecorations` cada vez que cambian (o el tema). Se
     *   pasa siempre la lista completa del grupo y Readium calcula qué cambió.
     *   En STARTED para que, tras girar la pantalla (navigator nuevo), se
     *   vuelvan a aplicar.
     * - Tocar uno abre su editor. Readium consulta este listener ANTES que el
     *   toque normal: al devolver `true`, ese toque no muestra los controles.
     */
    private fun bindHighlights(navigator: Navigator) {
        if (navigator !is DecorableNavigator) return

        navigator.addDecorationListener(
            HIGHLIGHT_DECORATION_GROUP,
            object : DecorableNavigator.Listener {
                override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean =
                    viewModel.onHighlightTapped(event.decoration.id)
            },
        )

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.highlightDecorations.collect { decorations ->
                    navigator.applyDecorations(decorations, HIGHLIGHT_DECORATION_GROUP)
                }
            }
        }
    }

    /**
     * Acción del menú de selección (solo EPUB). Se lee la selección actual
     * antes de cerrarla: `currentSelection()` es `suspend` y su `locator`
     * trae el texto en `text.highlight`. Pase lo que pase, al final se quita
     * la selección y se cierra el menú.
     */
    private fun onSelectionAction(action: SelectionAction, mode: ActionMode) {
        val selectable = navigator as? SelectableNavigator
        if (selectable == null) {
            mode.finish()
            return
        }
        lifecycleScope.launch {
            val selection = selectable.currentSelection()
            val text = selection?.locator?.text?.highlight?.trim().orEmpty()
            if (selection != null && text.isNotEmpty()) {
                when (action) {
                    SelectionAction.HIGHLIGHT -> viewModel.addHighlight(selection.locator)
                    SelectionAction.COPY -> copyToClipboard(text)
                    SelectionAction.SHARE -> shareText(text)
                }
            }
            selectable.clearSelection()
            mode.finish()
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.reader_selection_copy), text))
        // Desde Android 13 el sistema ya muestra su propio aviso al copiar.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, R.string.reader_selection_copied, Toast.LENGTH_SHORT).show()
        }
    }

    /** Comparte el texto entre comillas y el título del libro (si se conoce). */
    private fun shareText(text: String) {
        val title = viewModel.bookTitle.value
        val body = if (title != null) getString(R.string.reader_share_text, text, title) else text
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, body)
            .apply { if (title != null) putExtra(Intent.EXTRA_SUBJECT, title) }
        startActivity(Intent.createChooser(intent, null))
    }

    /**
     * Salto desde el índice: navega y oculta los controles para dejar ver el
     * libro. La nueva posición se guarda sola: `go()` cambia
     * `currentLocator` y el colector con debounce la escribe como cualquier
     * otro cambio de página.
     *
     * Si el enlace no apunta a nada del libro (`locator == null`) no se hace
     * nada: el panel se cierra y el usuario sigue donde estaba.
     */
    private fun goTo(locator: Locator?) {
        if (locator == null) return
        viewer?.go(locator)
        viewModel.hideControls()
    }

    /**
     * Readium pregunta a los listeners en el orden en que se añadieron y se
     * detiene en el primero que devuelve `true`. Por eso el del centro va
     * PRIMERO: en el límite exacto entre centro y borde gana el centro y no se
     * pasa página por accidente.
     */
    @OptIn(ExperimentalReadiumApi::class)
    private fun registerTapListeners(navigator: Navigator) {
        if (navigator !is VisualNavigator || navigator !is OverflowableNavigator) return

        // Solo EPUB: Pdfium declara siempre `scroll = true`, y en PDF queremos
        // mantener el toque central de siempre.
        val isEpub = navigator is EpubNavigatorFragment
        // PRIMERO de todos: mientras avanza, un toque solo pausa y muestra la
        // barra (se consume, así un toque en el borde no pasa página además), y
        // un arrastre pausa sin consumirse (el desplazamiento manual funciona).
        navigator.addInputListener(
            object : InputListener {
                override fun onTap(event: TapEvent): Boolean =
                    viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.TAP)

                override fun onDrag(event: DragEvent): Boolean {
                    if (event.type == DragEvent.Type.Start) {
                        viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.DRAG)
                    }
                    return false
                }
            },
        )
        navigator.addInputListener(
            CenterTapListener(
                navigator = navigator,
                isContinuousScroll = { isEpub && navigator.overflow.value.scroll },
                onToggle = viewModel::toggleControls,
            ),
        )
        // En PDF no pasa página con toques: Pdfium siempre se declara en modo
        // scroll y el adapter ignora los toques en ese modo. Se pasa deslizando.
        navigator.addInputListener(
            DirectionalNavigationAdapter(
                navigator = navigator,
                horizontalEdgeThresholdPercent = EDGE_THRESHOLD_PERCENT,
                minimumHorizontalEdgeSize = MINIMUM_EDGE_SIZE,
            ),
        )
    }

    override fun onStop() {
        // Sin publicación no se escribe nada: no hay posición que guardar y
        // sobrescribiría la última posición válida.
        if (closingWithoutPublication) {
            super.onStop()
            return
        }

        // Salir del lector pausa el avance (al volver no se reanuda solo). El
        // colector de STARTED ya no corre, así que se para aquí directamente.
        viewModel.onAutoAdvanceEvent(AutoAdvanceEvent.LEFT_READER)
        autoAdvanceController?.stop()
        setKeepScreenOn(false)

        // El debounce puede descartarse si el usuario sale enseguida; este
        // guardado se lanza igualmente en `applicationScope`, que no se cancela
        // con la Activity.
        viewer?.currentLocator?.value?.let(viewModel::savePosition)
        super.onStop()
    }

    companion object {
        private const val EXTRA_BOOK_ID = "com.ereaderjf.extra.BOOK_ID"
        private const val NAVIGATOR_TAG = "reader_navigator"
        private const val PDFX_TAG = "reader_pdfx"
        private const val COMIC_TAG = "reader_comic"
        private const val HIGHLIGHT_DECORATION_GROUP = "highlights"

        fun intent(context: Context, bookId: Long): Intent =
            Intent(context, ReaderActivity::class.java)
                .putExtra(EXTRA_BOOK_ID, bookId)
    }
}
