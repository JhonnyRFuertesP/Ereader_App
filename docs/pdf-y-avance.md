# Tema en PDF y avance automático

## Tema en PDF
- El tema global se aplica con un `ColorMatrixColorFilter` en una capa hardware (`setLayerType(LAYER_TYPE_HARDWARE, paint)`) sobre `PdfNavigatorFragment.publicationView`; tema claro o interruptor apagado → `LAYER_TYPE_NONE`. En vivo desde `repeatOnLifecycle(STARTED)`, solo cuando cambian tema o interruptor, sin recargar el documento.
- No se usa el modo noche del visor (`PDFView.setNightMode` / `Configurator.nightMode`): solo invierte, el `PDFView` es interno del fragment y el `Configurator` solo se aplica al recrear el documento.
- Matrices puras con tests en `PdfThemeFilter.kt`: **oscuro** = inversión + rotación de tono 180° (`feColorMatrix hueRotate`), rango reasignado a blanco → `#1F1F1F`, negro → `#EDE7DC`; **sepia** = reasignación lineal por canal (blanco → `#F4E8D0`, negro → `#5B4636`); **claro** = sin filtro.
- Interruptor por libro "Aplicar tema a este PDF" (`ReaderSettings.pdfApplyTheme`, por defecto activado): columna en `book_reader_settings` (v5) y clave general `pdf_apply_theme`. Sigue las reglas de ajustes por libro.
- El panel de ajustes de PDF incluye la sección **Tema** (mismo `ThemeRow` que EPUB; el tema es global) junto al interruptor. Con el interruptor apagado el selector sigue activo y una línea avisa de que el PDF no se verá afectado.

## Avance automático
- Botón ▶/⏸ y velocidad `[−] n [+]` en la barra inferior. Velocidad 1..10 como ajuste **general** (`auto_advance_speed`, fuera de `ReaderSettings`: "Aplicar a todos" no la toca). Lógica pura con tests en `domain/model/AutoAdvance.kt`.
- **Modos** (`AutoAdvanceMode.from`): EPUB con `overflow.scroll` → `SMOOTH_SCROLL`; PDF vertical con visor encontrado → `PDF_SMOOTH_SCROLL`; EPUB paginado y PDF horizontal (o sin visor) → `PAGE_INTERVAL`. Escala geométrica: 8–60 px/s (px CSS en EPUB, dp en PDF) y 60–6 s/página.

### EPUB continuo
- Bucle JS (`AutoScrollScript.kt`) inyectado con `EpubNavigatorFragment.evaluateJavascript`, con `requestAnimationFrame`, tiempo real entre fotogramas (`dt` ≤ 100 ms) y fracción de píxel acumulada.
- Avanza 1,5 s y **descansa 200 ms**: Readium solo publica `currentLocator` tras 100 ms sin scroll; sin descansos no se actualizarían barra, capítulo ni guardado.
- Fin de capítulo: espera `endOfChapterDwellMs` y `goForward()` (en continuo salta al siguiente recurso); en el último (`isLastResource`) pausa.
- La velocidad se escribe con `Locale.ROOT` (con el teléfono en español "8,5" rompería el JS). Al reiniciar no se envía el script de parada; el de arranque ya para el anterior.

### Paginado / PDF horizontal
`goForward(animated = true)` cada N s. Final: PDF devuelve `false`; EPUB devuelve siempre `true`, así que se comprueba si la posición no cambió (`isSamePage`).

### PDF vertical: desplazamiento suave (`PdfSmoothScroller`)
- Se busca el `PDFView` dentro de `publicationView` y se usa su API pública: `moveRelativeTo` en cada fotograma (`Choreographer`, `scrollStep`, dp/s × densidad) y `setPositionOffset(positionOffset, false)` cada 250 ms.
- Comprobado en el bytecode: `moveTo`/`moveRelativeTo` solo redibujan; `setPositionOffset` llama a `loadPageByOffset()` → `showPage` → `callOnPageChange` → Readium → `currentLocator`, y carga las zonas nuevas (`loadPages`). Sin micro-pausas. `stopFling()` al empezar.
- Final: el visor no se mueve al pedirlo o `positionOffset == 1` (0,999 pararía ~1 página antes en PDF largo).
- Movimiento manual: la posición real difiere de la esperada → pausa como `DRAG`; tolerancia `movedByUserTolerancePx` = 3 px + 1e-6 × posición (redondeo `Float`).
- Horizontal, visor no encontrado, documento que cabe en pantalla o excepción del visor → paso de página por tiempo (sin cerrar la app).

### Pausas, pantalla y guardado
- Máquina de estados pura (`autoAdvanceTransition`): solo el botón reanuda. Pausan: toque (lo intercepta un `InputListener` registrado **el primero**; solo pausa y muestra la barra, se consume), arrastre (EPUB por `onDrag`; PDF vertical por desplazamiento ajeno; PDF horizontal no detectable), abrir índice/ajustes/editor, seleccionar texto (`onCreateActionMode`), salir del lector (`onStop`, también al girar) y llegar al final.
- `FLAG_KEEP_SCREEN_ON` solo mientras avanza.
- Guardado: en pausa `debounce(1 s)`; avanzando `sample(15 s)` y guardado inmediato al pausar. `savePosition` ignora una posición idéntica a la última guardada.

## Experimento androidx.pdf (rama `experimento/androidx-pdf`)
APIs verificadas en 1.0.0-beta01 (bytecode):
- Carga: `SandboxedPdfLoader(context, Dispatchers.IO).openDocument(uri, password)` → `PdfDocument` (servicio en proceso aislado); acepta `file://`. `PdfView.pdfDocument = doc`.
- Selección: `PdfView.currentSelection` (`TextSelection`: `text`, `bounds: List<PdfRect>` con `pageNum` y rectángulo en puntos PDF), `clearCurrentSelection()`, `addOnSelectionChangedListener`.
- Menú de selección: `addSelectionMenuItemPreparer { components -> components.add(SelectionMenuComponent(key, label, contentDescription, onClick)) }`; `onClick` es lambda con receptor `SelectionMenuSession` (`close()`).
- Resaltados: `PdfView.setHighlights(List<Highlight(PdfRect, color)>)`.
- Página y scroll: `firstVisiblePage`, `visiblePagesCount`, `scrollToPage`, `addOnViewportChangedListener`; es una `View` (`scrollBy`). Sin índice en `PdfDocument` (usar el de Readium).
- Sin listener de toque: el prototipo usa un `FrameLayout` que observa con `GestureDetector.onSingleTapConfirmed` en `dispatchTouchEvent` sin consumir.

### Integración (visor PDF principal si es compatible)
- `PdfxReaderFragment` (`ui/reader/pdfx/`, único sitio con tipos de androidx.pdf junto a `PdfxSmoothScroller`) expone `viewer: ReaderViewer`. La Activity lo usa si `PdfxCompatibility.isDeviceSupported()` y hay `Locator` inicial (el guardado o el del primer archivo); si no, Readium.
- Posición: `Locator` de Readium por página (`publication.positions()[página]`) + punto exacto del centro de pantalla en `otherLocations["ereaderPdfPoint"]` (`scrollToPosition` centra en vertical). Se publica al cambiar de página y como mucho cada 500 ms dentro de la misma. Tras girar la pantalla se restaura con `onSaveInstanceState`; se aplica en `OnFirstContentLoadListener`.
- Resaltados: tabla `highlights` sin migración; `Locator` de la página + texto + rectángulos en `otherLocations["ereaderPdfAreas"]` (`PdfAnchors.kt`, puro con tests). Se pintan con `setHighlights` en la paleta clara al 30 % (el filtro de tema los transforma). Toque: `viewToPdfPoint` + `highlightAt` → editor de resaltado. Pestaña "Resaltados" también en PDF con este visor.
- Avance: `PdfxSmoothScroller` (`scrollBy` por fotograma; final con `canScrollVertically(1)`; pausa por movimiento ajeno con `movedByUser` sobre `scrollY`). Sin selector de eje (solo vertical).
- Pausas: toque (observador propio), selección (`addOnSelectionChangedListener`), paneles y salir, como en Readium.

