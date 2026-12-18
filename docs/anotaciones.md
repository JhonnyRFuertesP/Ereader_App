# Marcadores y resaltados

## Marcadores (EPUB y PDF)
- Tabla `bookmarks` (`locatorJson`, `chapterTitle` del momento, `progression` = `totalProgression`, `createdAt`).
- Botón en la barra superior (relleno si la página actual tiene marcador): pulsar borra los de la página o crea uno.
- Panel con pestañas **Índice | Marcadores | Resaltados**. Borrar deslizando o con papelera, con Snackbar "Deshacer" **dentro del panel** (el panel es su propia ventana y taparía uno del lector). Saltar usa el mismo `goTo` que el índice.
- Lógica pura en `reader/BookPosition.kt` (con tests):
  - `isSamePage`: PDF por `position` o `#page=N`; EPUB mismo archivo normalizado y `|Δprogression| ≤ 0.005` (margen `1e-9` por coma flotante); sin progresión no coincide.
  - `itemsOnPage` y `sortedByBookPosition` (archivo según `readingOrder`, luego progresión, luego página; lo ilegible al final). No se ordena solo por `totalProgression` porque Readium no siempre la da.
- El JSON se decodifica una vez por cambio en Room (`parsedBookmarks`, en `Dispatchers.Default`); un JSON dañado se lista pero no navega.
- **Limitaciones**: al cambiar tamaño de letra u otro ajuste que mueva páginas, el icono puede no verse relleno en "su" página (el salto sigue funcionando). En modo continuo solo aparece relleno muy cerca de la posición exacta (±0,5 % del capítulo).

## Resaltados (solo EPUB)
- Tabla `highlights` (`locatorJson` de la selección, texto en `text.highlight`; `color` = nombre de `HighlightColor`, desconocido → amarillo; `note` nullable, en blanco = sin nota).
- **Crear**: menú de selección propio (`SelectionActionModeCallback`) pasado en `EpubNavigatorFragment.Configuration(selectionActionModeCallback = …)` al crear la factory, antes de `super.onCreate()`. ⚠️ En Readium 3.1.2 un callback propio **sustituye** el menú del WebView: "Copiar" (`ClipboardManager`; aviso propio solo antes de Android 13) y "Compartir" (`ACTION_SEND` con «texto» y título) son nuestros. La acción lee `SelectableNavigator.currentSelection()` (suspend) y luego `clearSelection()` + `mode.finish()`.
- **Dibujar**: `DecorableNavigator.applyDecorations(lista completa, "highlights")` con `Decoration(id, locator, Decoration.Style.Highlight(tint))`, desde `repeatOnLifecycle(STARTED)` (se reaplica al girar y al cambiar tema). Readium pinta el tinte al 30 %.
- **Colores**: `highlightTint(color, theme)` (puro, con tests), paleta por tema (sepia más saturada, oscuro más luminosa). Tests: texto legible ≥ 4.5:1 sobre la mezcla, distancia RGB al fondo ≥ 35 y entre colores ≥ 30.
- **Tocar un resaltado**: `addDecorationListener("highlights")` → editor `HighlightEditorSheet` (color, nota, borrar). Readium consulta el listener antes que `onTap`; al devolver `true` el toque no muestra controles ni pasa página. Con texto seleccionado Readium no reenvía `onTap`.
- **Deshacer**: desde el editor, Snackbar en el lector (`ReaderBottomArea`); desde la pestaña, en el panel. Se reinserta con el mismo `id`.
- **Pestaña Resaltados**: texto recortado (`highlightPreviewText`, puro), color, nota y capítulo (`findCurrentTocIndex`), ordenados con `sortedByBookPosition`.
- PDF: sin pestaña, menú ni decoraciones (`PdfNavigatorFragment` no es `DecorableNavigator` ni `SelectableNavigator`).
