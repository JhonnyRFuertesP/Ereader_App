# Lector

## Navigator y ciclo de vida
- Navigators de Readium = Fragments (`EpubNavigatorFragment`; PDF con `PdfNavigatorFragment` + `PdfiumEngineProvider`). `ReaderActivity` es `FragmentActivity`, fija `supportFragmentManager.fragmentFactory` **antes** de `super.onCreate()` y añade el fragment por clase (su constructor es `internal`).
- **Publicación abierta antes de navegar**: `ReaderRepository.open(bookId)` la abre desde la biblioteca y la guarda en memoria; el lector solo recibe el `bookId`. Se cierra (`publication.close()`) en `ReaderViewModel.onCleared()`.
- **Proceso muerto / publicación no disponible**: `super.onCreate(null)` (sin estado de fragments que restaurar), factory dummy como respaldo y `finish()`. Restaurar un navigator dummy de PDF peta en su ViewModel porque `dummyPublication.readingOrder` está vacío. En ese camino no se crea el ViewModel ni se guarda posición.

## Posición de lectura
- Se guarda el `Locator` como JSON (`locator.toJSON().toString()`) en Room; el porcentaje sale de `locator.locations.totalProgression`.
- Se observa `navigator.currentLocator` con `repeatOnLifecycle(STARTED)` + `debounce(1000)`, y se guarda otra vez en `onStop`. El JSON se serializa antes de lanzar la escritura (en `applicationScope`), para que cerrar la `Publication` no la afecte.
- La Activity reenvía además `currentLocator` sin debounce a `ReaderViewModel.onLocatorChanged` para la barra inferior (colector aparte del de guardado).

## Preferencias generales (DataStore)
- `ReaderPreferencesRepository` guarda solo nuestros valores, no el JSON de Readium. Claves en `ReaderPreferenceKeys` (**no renombrar ni borrar**): `epub_font_size`, `epub_theme`, `pdf_scroll_axis`, `epub_font_family`, `epub_line_height`, `epub_page_margins`, `epub_text_align`, `epub_reading_mode`, `pdf_apply_theme`, `auto_advance_speed`, `comic_reading_direction`.
- Lectura con `Preferences.toReaderSettings()` (pura, con tests): clave ausente o desconocida → valor por defecto; números normalizados. Interlineado "Original" = clave borrada.
- Los generales solo cambian con el tema o con "Aplicar a todos los libros" (`saveTextAndPage` → `putTextAndPage`, pura, una sola edición sin tocar el tema).
- `settings` es un `StateFlow` con `SharingStarted.Eagerly` en `applicationScope`.
- `ReaderPreferencesMapping.kt` traduce a `EpubPreferences` (tema + `backgroundColor`/`textColor` propios, porque los colores de `Theme` de Readium son fijos) y `PdfiumPreferences` (`fit = null`). Se pasan como `initialPreferences` al crear la factory; los cambios en vivo con `submitPreferences` desde `repeatOnLifecycle(STARTED)`, solo si difieren de los aplicados. `submitPreferences` sustituye todas las preferencias: un `null` devuelve el ajuste al del libro.

## Ajustes por libro
- Tabla `book_reader_settings` (columnas tipadas; enums por nombre leídos con `fromName`; `null` en `fontFamily`/`lineHeight`/`textAlign` = "Original", **no** "heredar"). Si existe la fila se usa COMPLETA; si no, los generales. **El tema es siempre global.** Regla pura `effectiveReaderSettings(general, book)` y `generalAfterApplyToAll`, con tests.
- `ReaderRepository.open()` lee la fila y la deja en `OpenedBook.bookSettings` (se necesita antes de `super.onCreate()`). Después `ReaderViewModel` sigue la fila con el `Flow` de Room y expone `settings` (efectivos) y `usesBookSettings`.
- Todo cambio dentro de un libro, salvo el tema, guarda la fila completa del libro (incluye eje y `pdfApplyTheme` del PDF).
- "Aplicar a todos los libros": copia la fila a los generales (no toca el tema ni las filas de otros libros). "Usar ajustes generales": borra la fila. Ambos con confirmación. "Valores originales": Texto y Página por defecto **solo en este libro** (crea la fila si no existía).
- `BookReaderSettingsRepository.save` ignora `SQLiteConstraintException` (libro recién borrado).

## Ajustes EPUB
- Letra: Original, `FontFamily.SERIF`/`SANS_SERIF` y las de accesibilidad incluidas en Readium (`OPEN_DYSLEXIC`, `ACCESSIBLE_DFA`, `IA_WRITER_DUOSPACE`). Muestras del panel cargadas desde los assets de Readium en `ReaderFonts.kt` (rutas internas: si faltan, fuente normal).
- Interlineado: Original o 1.0–2.0 en décimas exactas (desde Original parte de 1.6). Márgenes `pageMargins` 0.5/1.0/1.5/2.0. Alineación: Original, `START`, `JUSTIFY`. Modo: paginado o `scroll = true`.
- **`publisherStyles`**: en Readium 3.1.2 solo `lineHeight`, `textAlign` y `hyphens` exigen `publisherStyles = false` (bandera `readium-advanced-on`). Regla pura: `usesPublisherStyles = lineHeight == null && textAlign == ORIGINAL`; sin interruptor visible. Efecto conocido: ReadiumCSS normaliza algunos tamaños al desactivarlos. `hyphens` = `true` solo con Justificado; si no, `null` (nunca `false`).

## Modo continuo (EPUB)
- `currentLocator` sigue emitiendo al desplazarse (`notifyCurrentLocation` con debounce interno de 100 ms tras parar el scroll).
- El scroll es continuo **dentro de cada archivo del libro**; al capítulo siguiente se pasa deslizando en horizontal (el panel lo indica).
- Los bordes no pasan página (`DirectionalNavigationAdapter` ignora toques con `overflow.scroll`) y cualquier toque muestra/oculta los controles (`shouldToggleControls`, solo EPUB).

## Toques
- Orden de registro: listener del avance automático, luego `CenterTapListener` (tercio central, límites inclusivos), luego `DirectionalNavigationAdapter` (bordes de 1/3, mínimo 0 px). Readium para en el primer listener que devuelve `true`. `isCenterTap` repite las expresiones del adapter para que los límites coincidan.
- En PDF el adapter no pasa página con toques (Pdfium siempre declara `scroll = true`); se pasa deslizando.

## Controles e interfaz
- `activity_reader.xml` (raíz `<merge>`): `FragmentContainerView` + dos `ComposeView` `wrap_content`: `reader_controls` arriba (barra + paneles) y `reader_progress` abajo. Ocultos miden 0 y no roban toques.
- Barra superior Material 3 (atrás, título, marcador, Índice, Ajustes). Paneles `ModalBottomSheet`. Iconos como vectores propios en `res/drawable` (sin `material-icons`).
- Panel de ajustes: `ReaderSettingsSheet.kt` (eventos en `ReaderSettingsActions`); EPUB con secciones Texto, Página y Tema; arriba el indicador "Ajustes generales" / "Ajustes de este libro".
- Tema de los controles: `ReaderControlsTheme(readerTheme)`; sepia con esquema cálido propio (`ReaderTheme.SEPIA.palette()`), contraste ≥ 4.5:1. La biblioteca no usa este tema.

## Índice y progreso
- `publication.tableOfContents` se aplana con `flattenTree` en `ReaderToc` (entradas puras `TocEntry` + `Link` en paralelo). Navegación: `publication.locatorFromLink(link)` + `navigator.go(locator)`; si es `null`, no navega.
- Panel al 90 % del alto, abierto en la entrada actual. Sin índice → mensaje; en PDF, lista de páginas.
- **Capítulo actual** (`findCurrentTocIndex`, puro): compara `String`, no `Url`/`Href` (usan `android.net.Uri`, no funcionan en tests JVM). Normaliza href (sin `#ancla`/`?query`, decodifica `%XX`, resuelve `.`/`..`). PDF: mayor `#page=N` ≤ página actual. EPUB: mismo archivo (fragmento si coincide, si no la primera entrada); si el archivo no está en el índice, el anterior más cercano en `readingOrder`. Limitación: en paginado Readium casi nunca da el fragmento.
- Barra inferior: capítulo + `totalProgression`; en PDF "Página X de Y" (`locations.position` y `positions().size`). **`positions()` solo en PDF**: en EPUB recorre el libro entero.

## Visor abstracto (`ReaderViewer`)
- El código común (guardado de posición, barra inferior, índice, marcadores, avance automático) depende solo de `ReaderViewer` (`currentLocator`, `go(locator)`, `go(link)`, `goForward`, `isPdf`, `smoothScroller()`), en `ReaderActivity.bindViewer`.
- Implementaciones: `ReadiumViewer` (navigators de Readium; `EpubSmoothScroller` con el bucle JS y `PdfSmoothScroller` de Pdfium), `PdfxReaderFragment.viewer` (androidx.pdf, en teléfonos compatibles) y `ComicReaderFragment.viewer` (CBZ).
- `hasFixedPages` (PDF y CBZ; también `BookFormat.hasFixedPages`): posición por página, lista de páginas, "Página X de Y" y `positions()`.
- Lo exclusivo de Readium (toques con `InputListener`, decoraciones, ajustes en vivo con `submitPreferences`, menú de selección) sigue en `bindNavigator`.

## Cómics (CBZ)
- **Visor propio** (`ui/reader/comic/`): `ComicReaderFragment` con `HorizontalPager` de Compose e imágenes con Coil (bytes de `publication.get(link).read()`, decodificadas al doble del tamaño de pantalla). Readium solo abre el archivo (`ImageParser`: `readingOrder` = imágenes) y da `positions()`.
- No se usa `ImageNavigatorFragment` de Readium 3.1.2: no lee `ComicInfo.xml` y solo invierte el paso de página si **toda la app** está en un idioma de derecha a izquierda (`layoutDirectionIsRTL(activity)`), así que no sirve para manga. Su zoom es `PhotoView` (`R2CbzPageFragment`).
- Posición: `Locator` de `positions()[página]`; `comicPageIndex` (puro) busca la página por href y, si no, por `position`. Saltos con `PageRequest` (StateFlow con id) que el pager aplica; la página se publica al asentarse (`settledPage`). El bucle de saltos espera a `!isScrollInProgress` y captura la `CancellationException` de `animateScrollToPage`: el deslizamiento del usuario tiene prioridad (`MutatorMutex`) y, sin capturarla, el bucle moría y los toques dejaban de pasar página. Los toques rápidos parten de la página pedida (`targetPage`), no de la asentada.
- Toques: `comicTapAction` (puro): tercio central = controles; bordes = página siguiente/anterior según la dirección. Avanzando, un toque solo pausa. Deslizar pausa como un arrastre (`DragInteraction.Start`).
- Zoom (`ComicPage`): pellizco centrado en los dedos (1×–5×) y doble toque (2,5×); con zoom el pager no desliza; se quita al cambiar de página. `clampOffset` puro (NaN → centro).
- Toques con detector propio, no `detectTapGestures`: ese espera siempre el posible doble toque, y dos toques rápidos en un borde hacían zoom (y después el zoom se quedaba los toques). En los bordes a 1× el toque actúa al instante; el doble toque solo en el centro o con zoom.
- Al levantar el último dedo `calculateCentroid` da `Offset.Unspecified` (NaN): no se calcula zoom sin dedos pulsados (antes la imagen desaparecía y quedaba el fondo). Con zoom, un dedo solo mueve la imagen tras superar `touchSlop`.
- **Dirección de lectura** (`ComicReadingDirection`, ajuste por libro y general, como los demás): manga = `reverseLayout` del pager + bordes invertidos. Se pasa también en los argumentos del Fragment para no pintar la primera página al revés.
- Ajustes: dirección y tema (fondo detrás de las páginas = fondo del tema). Sin resaltados. Avance automático por tiempo (`smoothScroller() = null`).

## EPUB de diseño fijo (fixed layout)
- Se detecta con `publication.metadata.presentation.layout == EpubLayout.FIXED` (`presentation` es una extensión de `org.readium.r2.shared.publication.presentation`).
- Comprobado en el bytecode de Readium 3.1.2: en diseño fijo `overflow.scroll` es siempre `false` (`EpubNavigatorViewModel` solo usa `settings.scroll` con `EpubLayout.REFLOWABLE`), así que el avance automático va por páginas y los bordes pasan página sin cambios. La dirección sale de los metadatos del libro (`resolveReadingProgression`). Letra, interlineado, márgenes y alineación (ReadiumCSS) no se aplican; el tema solo da el color de fondo alrededor de las páginas.
- El panel de ajustes muestra solo una nota y el tema (`isFixedLayout`), sin "Ajustes de este libro".
- **Solo en vertical** (`SCREEN_ORIENTATION_USER_PORTRAIT`): `R2FXLPageFragment` usa `setLoadWithOverviewMode`/`setUseWideViewPort`, que ajusta la página al ancho; en horizontal una página vertical sale cortada y no se puede desplazar (comprobado en emulador). Reescalar el WebView interno sería frágil ante actualizaciones de Readium.

