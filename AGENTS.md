# AGENTS.md — EreaderJF

Lector de libros electrónicos para Android (EPUB, PDF, CBZ). Proyecto personal y de aprendizaje:
el autor está aprendiendo Kotlin, Android Studio y Jetpack Compose. **Explica brevemente el "por qué"
de cada decisión no obvia** (2–3 líneas, en español) y prefiere soluciones simples y legibles sobre
soluciones ingeniosas.

## Idioma
- Conversación, comentarios de commit y documentación: **español**.
- Código (nombres de clases, funciones, variables): **inglés**.
- Textos visibles al usuario: siempre en `res/values/strings.xml`, nunca escritos directamente en el código.

## Entorno
- SO: Bazzite (Fedora Atómica, sistema inmutable). **No uses `dnf` ni `rpm-ostree`**; no instales nada a nivel de sistema sin preguntar.
- JDK: el runtime de Android Studio (`JAVA_HOME` en `~/.bashrc`). Si un comando de Gradle falla por falta de Java, ejecuta `source ~/.bashrc` antes de diagnosticar otra cosa.
- Usa siempre el wrapper: `./gradlew`, nunca un `gradle` global.

## Comandos
| Acción | Comando |
|---|---|
| Compilar debug | `./gradlew assembleDebug` |
| Tests unitarios | `./gradlew testDebugUnitTest` |
| Lint | `./gradlew lintDebug` |
| Instalar en dispositivo/emulador | `./gradlew installDebug` |

**Después de cada cambio de código, ejecuta `./gradlew assembleDebug`.** Una tarea no está terminada si no compila.
Si añadiste lógica testeable (parsers, repositorios, mappers), ejecuta también los tests.

## Stack (no cambiar sin preguntar)
- Kotlin + Jetpack Compose + Material 3. Dos Activities: `MainActivity` (biblioteca, Compose) y `ReaderActivity` (lector, `FragmentActivity` porque los navigators de Readium son Fragments).
- Navegación: Navigation Compose.
- Persistencia: Room con KSP. Preferencias de lectura: DataStore (`datastore-preferences`).
- Imágenes: Coil.
- Lectura: Readium Kotlin Toolkit 3.x (`readium-shared`, `readium-streamer`, `readium-navigator`; PDF con `readium-adapter-pdfium`).
- Asincronía: corrutinas y `Flow`. Nada de `LiveData`, RxJava ni `GlobalScope`.
- Inyección de dependencias: manual (un `AppContainer` en la clase `Application`) mientras el proyecto sea pequeño. No introducir Hilt/Koin sin preguntar.

## Dependencias y versiones
- Todas las versiones van en `gradle/libs.versions.toml`. Nunca escribas versiones directamente en `build.gradle.kts`.
- **No añadas, quites ni actualices dependencias, plugins, AGP, Kotlin o Gradle sin pedir permiso**, explicando para qué sirve la dependencia.
- Antes de usar una API de Readium, verifica que exista en la versión instalada (revisa el catálogo de versiones). Readium cambió mucho en la 3.0: **`Streamer` está obsoleto; usa `AssetRetriever` + `PublicationOpener`**.

## Workarounds conocidos
- **`android.disallowKotlinSourceSets=false`** en `gradle.properties`: AGP 9 usa Kotlin integrado y KSP 2.2.10 todavía registra sus fuentes generadas con el DSL antiguo de `kotlin.sourceSets`; sin este flag falla la configuración de `:app`. Quitarlo cuando KSP soporte el Kotlin integrado de AGP 9.
- **JitPack restringido a `com.github.marain87`** en `settings.gradle.kts`: `readium-adapter-pdfium:3.1.2` depende de `AndroidPdfViewer:3.2.8`, que solo se publica en JitPack. El filtro de contenido evita que el resto de dependencias se resuelvan desde ese repositorio.
- **`androidx.fragment` es dependencia explícita**: `readium-navigator` declara `appcompat` en scope `runtime`, así que `FragmentActivity`/`FragmentFactory` no llegan al *compile classpath*. Se añadió `fragment-ktx` con la misma versión que ya resolvía en runtime.
- **`CompositeFragmentFactory` de Readium es API interna** (`@InternalReadiumApi`): para la factory dummy del lector usamos una delegación propia de ~10 líneas en `ReaderNavigator.kt`.
- **`AndroidPdfViewer` es dependencia explícita** (`com.github.marain87:AndroidPdfViewer:3.2.8`): es el visor que usa `readium-adapter-pdfium` por dentro, pero el adaptador solo lo trae en el *runtime classpath*. Se declara (misma versión, no cambia lo que se empaqueta) para usar su API pública en el avance suave de PDF. **Al actualizar Readium**, comprobar que la versión sigue alineada con la del adaptador:
  ```
  ./gradlew :app:dependencies --configuration debugRuntimeClasspath | grep -i pdfviewer
  ```
  Debe aparecer una sola versión y sin `->` (que indicaría que Gradle la cambió). Si el adaptador pasa a otra versión, subir `androidPdfViewer` en `libs.versions.toml` a esa misma.

## Arquitectura
```
com.<paquete>/
├── data/local/        Room: entidades (*Entity), DAOs, AppDatabase
├── data/preferences/  DataStore: preferencias de lectura y de la biblioteca (orden)
├── data/repository/   Repositorios: única puerta de acceso a datos para la UI
├── domain/model/      Modelos puros de Kotlin (sin dependencias de Android)
├── reader/            Integración con Readium (abrir publicaciones, importar, Locator)
│   └── toc/           Índice: aplanado y capítulo actual (puro) + puente con Readium
├── ui/library/        Pantalla de biblioteca (Screen + ViewModel + UiState)
├── ui/reader/         Lector: ReaderActivity + ReaderViewModel + factories del navigator + controles
└── ui/theme/          Tema Material 3 (claro / sepia / oscuro)
```
Reglas:
- Flujo unidireccional: `Screen` (Compose) → eventos → `ViewModel` → `Repository` → Room/Readium. El estado sube como `StateFlow<UiState>`.
- Los composables **no** acceden a Room, Readium ni `Context` para lógica; solo muestran estado y emiten eventos.
- Las entidades de Room no salen de `data/`: el repositorio las convierte a modelos de `domain/model`.
- Cada pantalla tiene un `@Preview` con datos falsos.
- Trabajo de disco o red en `Dispatchers.IO`, nunca en el hilo principal.
- Las escrituras que deben sobrevivir al cierre de una pantalla (por ejemplo, la última posición de lectura) usan `AppContainer.applicationScope`, no `viewModelScope`.

## Base de datos y migraciones
- **Hay datos reales en los dispositivos: nunca `fallbackToDestructiveMigration`.** Cada cambio de esquema sube `version` en `AppDatabase` y añade una `Migration` explícita en `data/local/Migrations.kt` (y a `ALL_MIGRATIONS`).
- `exportSchema = true`: Room escribe `app/schemas/com.ereaderjf.data.local.AppDatabase/<versión>.json` (opción KSP `room.schemaLocation` en `app/build.gradle.kts`, sin plugin de Room). **Esos JSON se versionan en git**; no los borres ni edites a mano.
- La columna que añade una migración debe ser idéntica a la que Room generaría desde la entidad (mismo tipo, nulabilidad y `DEFAULT`): compara con el `createSql` del JSON nuevo. Si no coinciden, Room falla al abrir la base.
- Historial: v1 tabla `books`; v2 `lastOpenedAt INTEGER` (nullable), rellenada con `dateAdded` en los libros que ya tenían posición guardada. v3 tabla `book_reader_settings` (ajustes por libro; `bookId` PK + FK a `books.id` con `ON DELETE CASCADE`; sin `CREATE INDEX` porque la PK ya cubre la FK). La migración copia literalmente el `createSql` de `3.json`. v4 tablas `bookmarks` y `highlights` (FK a `books.id` con `ON DELETE CASCADE` y `@Index("bookId")`: como `bookId` no es PK, sin índice Room avisa de que cada borrado en `books` recorrería la tabla entera). `id` con `AUTOINCREMENT`, así "Deshacer" reinserta con el mismo `id` sin chocar. v5 columna `pdfApplyTheme INTEGER NOT NULL DEFAULT 1` en `book_reader_settings` (`ALTER TABLE ADD COLUMN`; el `DEFAULT` es obligatorio para un `NOT NULL` añadido y debe coincidir con `@ColumnInfo(defaultValue = "1")`).
- Claves foráneas: Room ejecuta `PRAGMA foreign_keys = ON` en `onOpen` (comprobado en `AppDatabase_Impl`). Sin él SQLite ignora `ON DELETE CASCADE`; `MigrationTest.deletingBookDeletesItsSettings` lo verifica.
- Test de migraciones: `app/src/androidTest/.../data/local/MigrationTest.kt` (`room-testing` + `MigrationTestHelper`, que lee los JSON como assets del androidTest). Casos: 1→2, 2→3, 1→3, 3→4, 1→4, 4→5, 1→5 seguido y borrado en cascada (ajustes por libro, marcadores y resaltados).
- ⚠️ **`connectedAndroidTest` solo en un emulador, nunca en el teléfono con datos reales**: al terminar desinstala la app y se pierden los libros importados, el progreso y las preferencias. Los agentes no lo ejecutan; lo lanza el autor.

## Reglas específicas de la biblioteca
- `LibrarySortOrder` (dominio) + `List<Book>.sortedFor(order)`: lógica pura con tests. "Leídos recientemente" pone los nunca abiertos (`lastOpenedAt == null`) al final, por fecha de importación; "Título" usa `Collator` del idioma. Siempre desempata por `id`. El orden elegido se guarda en DataStore (`library_preferences`, clave `library_sort_order`); por defecto, "Leídos recientemente".
- `lastOpenedAt` se actualiza en `LibraryViewModel.openBook` cuando la publicación se abre bien, antes de lanzar el lector.
- Portada ausente o que no carga → recuadro con color derivado del título (`placeholderCoverColor`, función pura con tests: tono por `hashCode`, contraste del blanco ≥ 4.5:1).
- Borrar: pulsación larga → `AlertDialog` (el libro pendiente vive en el `UiState`) → `ReaderRepository.close()` → `BookRepository.deleteBook()`, que borra primero la fila y después el archivo y la portada (solo dentro de `filesDir/books` y `filesDir/covers`). Nunca borrar sin confirmar.

## Reglas específicas del lector
- **Importación de archivos**: usa el selector del sistema (`ActivityResultContracts.OpenDocument`). No pidas permisos de almacenamiento (`READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`).
- **Copia el archivo importado** al almacenamiento interno de la app (`filesDir/books/`) y guarda en Room esa ruta, no la `Uri` original (las `Uri` pueden dejar de ser accesibles).
- **Detección de formato**: deja que `AssetRetriever` de Readium detecte el tipo de archivo. No escribas tu propio detector de magic bytes salvo que Readium falle en un caso concreto.
- **Portadas**: extráelas una vez al importar, guárdalas como archivo en `filesDir/covers/` y carga con Coil. No guardes imágenes en Room.
- **Posición de lectura**: guarda el `Locator` serializado a JSON (`locator.toJSON().toString()`) en Room. El porcentaje de avance se deriva de `locator.locations.totalProgression`.
- **Navigator del lector**: los navigators de Readium son Fragments (`EpubNavigatorFragment`, PDF con `PdfNavigatorFragment` + `PdfiumEngineProvider`). `ReaderActivity` es una `FragmentActivity`, fija `supportFragmentManager.fragmentFactory` **antes** de `super.onCreate()` y añade el fragment por clase (su constructor es `internal`). Si el proceso murió y la publicación ya no está en memoria, se llama a `super.onCreate(null)` (sin estado de fragments que restaurar), se deja la factory dummy como respaldo y se hace `finish()`: restaurar un navigator dummy de PDF peta en su ViewModel porque `dummyPublication.readingOrder` está vacío. En ese camino no se crea el ViewModel ni se guarda posición.
- **Publicación abierta antes de navegar**: `ReaderRepository.open(bookId)` la abre desde la biblioteca y la guarda en memoria; el lector solo recibe el `bookId`. Se cierra en `ReaderViewModel.onCleared()`.
- **Guardado de posición**: se observa `navigator.currentLocator` con `repeatOnLifecycle(STARTED)` + `debounce(1000)`, y se guarda otra vez en `onStop` por si el usuario sale antes de que el debounce dispare. El JSON del `Locator` se serializa antes de lanzar la escritura, para que cerrar la `Publication` no pueda afectarla.
- Cierra la `Publication` (`publication.close()`) cuando el lector se destruya.
- **Preferencias de lectura**: `ReaderPreferencesRepository` guarda en DataStore solo nuestros valores, no el JSON de Readium. Claves (en `ReaderPreferenceKeys`, **no renombrar ni borrar**): `epub_font_size`, `epub_theme`, `pdf_scroll_axis` (4A) y `epub_font_family`, `epub_line_height`, `epub_page_margins`, `epub_text_align`, `epub_reading_mode` (4B). Al leer (`Preferences.toReaderSettings()`, pura y con tests) cada clave ausente o desconocida toma su valor por defecto y los números se normalizan. Interlineado "Original" = clave borrada. Los generales solo cambian con el tema o con "Aplicar a todos los libros" (`saveTextAndPage` → `putTextAndPage`, pura y con tests, una sola edición sin tocar el tema). `settings` es un `StateFlow` con `SharingStarted.Eagerly` en `applicationScope`. `ReaderPreferencesMapping.kt` los traduce a `EpubPreferences` (tema + `backgroundColor`/`textColor` propios, porque los colores de `Theme` de Readium son fijos) y `PdfiumPreferences` (`fit = null`). Se pasan como `initialPreferences` al crear la factory y los cambios en vivo llegan con `submitPreferences` desde `repeatOnLifecycle(STARTED)`, solo si difieren de los ya aplicados.
- **Ajustes por libro (4C)**: tabla `book_reader_settings` (columnas tipadas; enums por nombre leídos con `fromName`; `null` en `fontFamily`/`lineHeight`/`textAlign` = "Original", **no** "heredar"). Si existe la fila se usa COMPLETA; si no, los generales de DataStore. El **tema es siempre global**. Regla pura `effectiveReaderSettings(general, book)` (y `generalAfterApplyToAll`), con tests.
  - `ReaderRepository.open()` lee la fila (antes de abrir la publicación) y la deja en `OpenedBook.bookSettings`: la Activity la necesita para las preferencias iniciales antes de `super.onCreate()`. Después, `ReaderViewModel` sigue la fila con el `Flow` de Room y expone `settings` (efectivos) y `usesBookSettings`.
  - Todo cambio dentro de un libro, salvo el tema, guarda la fila completa del libro (`updateBookSettings`). Incluye el eje del PDF.
  - "Aplicar a todos los libros": copia la fila a los generales (no toca el tema, el libro conserva su fila, los demás libros con fila no cambian). "Usar ajustes generales": borra la fila. Ambos con diálogo de confirmación. "Valores originales" (antes "Restablecer"): Texto y Página por defecto **solo en este libro** (crea la fila si no existía).
  - `BookReaderSettingsRepository.save` ignora `SQLiteConstraintException` (libro recién borrado) para no tumbar la app desde `applicationScope`.
- **Ajustes EPUB (4B)**: letra (Original, `FontFamily.SERIF`/`SANS_SERIF` y las tres de accesibilidad que trae Readium: `OPEN_DYSLEXIC`, `ACCESSIBLE_DFA`, `IA_WRITER_DUOSPACE`; sin archivos propios), interlineado (Original o 1.0–2.0 en décimas exactas; desde Original parte de 1.6), márgenes (`pageMargins` 0.5/1.0/1.5/2.0; 1.0 es el de Readium), alineación (Original, `START`, `JUSTIFY`) y modo (paginado o `scroll = true`). Las muestras de letra del panel se cargan desde los assets de Readium en `ReaderFonts.kt` (rutas internas: si faltan, cae a la fuente normal).
- **`publisherStyles`**: en Readium 3.1.2 solo `lineHeight`, `textAlign` y `hyphens` exigen `publisherStyles = false` (bandera `readium-advanced-on` de ReadiumCSS). Letra, tamaño, márgenes, tema y scroll funcionan con los estilos del libro. Regla pura: `ReaderSettings.usesPublisherStyles = lineHeight == null && textAlign == ORIGINAL`; no hay interruptor visible. Efecto conocido de desactivarlos: ReadiumCSS normaliza algunos tamaños (`p`, títulos). `hyphens` = `true` solo con Justificado; en cualquier otro caso `null` (nunca `false`), para que el libro recupere su comportamiento. `submitPreferences` sustituye todas las preferencias, así que un `null` devuelve el ajuste al del libro.
- **Modo continuo**: `currentLocator` sigue emitiendo al desplazarse (`onScrollChanged` → `notifyCurrentLocation`, con debounce interno de 100 ms), así que guardado, capítulo actual y barra inferior funcionan igual. En Readium Kotlin el scroll es continuo **dentro de cada archivo del libro**: al capítulo siguiente se pasa deslizando en horizontal (el panel lo indica). En continuo los bordes no pasan página (`DirectionalNavigationAdapter` ignora los toques con `overflow.scroll`) y **cualquier toque** muestra/oculta los controles (`shouldToggleControls`, solo en EPUB: Pdfium declara siempre `scroll = true` y el PDF mantiene el toque central).
- **Toques**: se registra PRIMERO `CenterTapListener` (tercio central, límites inclusivos → muestra/oculta la barra) y DESPUÉS `DirectionalNavigationAdapter` (bordes de 1/3, mínimo 0 px). Readium para en el primer listener que devuelve `true`, así que en el límite exacto gana el centro. `isCenterTap` repite las mismas expresiones que el adapter para que los `Double` de los límites coincidan. En PDF el adapter no pasa página con toques (Pdfium siempre declara `scroll = true`); se pasa deslizando.
- **Panel de ajustes**: `ReaderSettingsSheet.kt`, con los eventos agrupados en `ReaderSettingsActions`. EPUB: secciones Texto (tamaño, letra, interlineado, alineación), Página (márgenes, modo) y Tema, con `verticalScroll` y "Valores originales" al final de Página (deshabilitado si ya está todo por defecto). Arriba, en EPUB y PDF, el indicador "Ajustes generales" / "Ajustes de este libro" con sus botones. PDF: el indicador y el eje.
- **Controles**: `activity_reader.xml` (raíz `<merge>`) apila el `FragmentContainerView` y dos `ComposeView` `wrap_content` encima: `reader_controls` arriba (barra superior + paneles) y `reader_progress` con `layout_gravity="bottom"` (barra de progreso). Con los controles ocultos miden 0 y no roban toques; por eso son dos y no uno a pantalla completa. Barra superior Material 3 con fade+expand (atrás, título, Índice, Ajustes) y paneles `ModalBottomSheet`: ajustes (EPUB: letra y tema; PDF: eje de desplazamiento) e índice. Iconos como vectores propios en `res/drawable`, sin `material-icons`.
- **Tema de los controles**: `ReaderControlsTheme(readerTheme)`. Claro/oscuro usan `EreaderJFTheme`; sepia, un `lightColorScheme` cálido propio cuyo fondo y texto son los de `ReaderTheme.SEPIA.palette()` (los mismos de la página). Contraste de textos ≥ 4.5:1. La biblioteca no usa este tema.
- **Índice**: `publication.tableOfContents` se aplana con `flattenTree` (profundidad → sangría) en `ReaderToc`, que guarda en paralelo las entradas puras (`TocEntry`) y los `Link` de Readium. Se navega con `publication.locatorFromLink(link)` + `navigator.go(locator)` (si devuelve `null`, no se navega) y después se ocultan los controles. La nueva posición se guarda sola por el colector con debounce. Panel `ModalBottomSheet` al 90 % del alto, abierto ya desplazado hasta la entrada actual. Libro sin índice → "Este libro no tiene índice"; en PDF, además, lista de páginas.
- **Capítulo actual**: `findCurrentTocIndex` (puro, con tests) compara `String`, no `Url`/`Href` de Readium, que usan `android.net.Uri` y no funcionan en tests JVM. Normaliza el href (sin `#ancla` ni `?query`, decodifica `%XX`, resuelve `.`/`..`). PDF: mayor `#page=N` ≤ página actual. EPUB: mismo archivo (el fragmento si coincide, si no la primera entrada del archivo); si el archivo no está en el índice, el anterior más cercano en `readingOrder`.
- **Progreso en el lector**: la Activity reenvía `navigator.currentLocator` sin debounce a `ReaderViewModel.onLocatorChanged` (colector aparte del de guardado). La barra inferior muestra el capítulo y el porcentaje (`totalProgression`); en PDF, "Página X de Y" (`locations.position` y `positions().size`). **`publication.positions()` solo en PDF**: en EPUB recorre el libro entero y puede tardar mucho.
- **Marcadores (Fase 5, parte 1)**: tabla `bookmarks` (`locatorJson`, `chapterTitle` del momento, `progression` = `totalProgression` para el %, `createdAt`). Botón en la barra superior (relleno si la página actual tiene marcador): pulsar borra los de la página o crea uno. En el panel, pestañas **Índice | Marcadores**; borrar deslizando o con papelera, con Snackbar "Deshacer" **dentro del panel** (el panel es su propia ventana y taparía uno del lector). Saltar a un marcador usa el mismo `goTo` que el índice, así que la posición se guarda sola.
  - Lógica pura en `reader/BookPosition.kt` (con tests): `isSamePage` (PDF: misma página por `position` o `#page=N`; EPUB: mismo archivo normalizado y `|Δprogression| ≤ 0.005`, inclusivo con un margen de `1e-9` por la coma flotante; sin progresión no coincide), `itemsOnPage` y `sortedByBookPosition` (archivo según `readingOrder`, luego progresión, luego página; lo ilegible o fuera de `readingOrder` al final en su orden). No se ordena solo por `totalProgression` porque Readium no siempre la da.
  - El JSON de cada marcador se decodifica una vez por cambio en Room (`parsedBookmarks`, en `Dispatchers.Default`); un JSON dañado se lista pero no navega ni coincide con ninguna página.
  - **Limitaciones conocidas** de la tolerancia: al cambiar el tamaño de letra (u otro ajuste que mueva los saltos de página) el marcador sigue guardado y se salta bien a él, pero el icono puede dejar de verse relleno en "su" página. En **modo continuo** el icono solo aparece relleno muy cerca de la posición exacta en que se creó (±0,5 % del capítulo).
- **Resaltados (Fase 5, parte 2; solo EPUB)**: tabla `highlights` (`locatorJson` de la selección, con el texto en `text.highlight`; `color` = nombre de `HighlightColor`, desconocido → amarillo; `note` nullable, en blanco = sin nota).
  - **Crear**: menú de selección propio (`SelectionActionModeCallback`) pasado en `EpubNavigatorFragment.Configuration(selectionActionModeCallback = …)` al crear la factory, antes de `super.onCreate()`. ⚠️ En Readium 3.1.2 un callback propio **sustituye** el menú del WebView (no lo amplía): por eso "Copiar" (`ClipboardManager`; aviso propio solo antes de Android 13) y "Compartir" (`ACTION_SEND` con «texto» y el título del libro) los implementamos nosotros. La acción lee `SelectableNavigator.currentSelection()` (suspend) y luego `clearSelection()` + `mode.finish()`.
  - **Dibujar**: `DecorableNavigator.applyDecorations(lista completa, "highlights")` con `Decoration(id = id del resaltado, locator, Decoration.Style.Highlight(tint))`, desde `repeatOnLifecycle(STARTED)` (se reaplica tras girar y al cambiar de tema). Readium pinta el tinte al 30 % (`HIGHLIGHT_ALPHA`, el `alpha` por defecto de sus plantillas).
  - **Colores**: `highlightTint(color, theme)` (puro, con tests) con una paleta por tema: sepia más saturada (el fondo `#F4E8D0` ya es amarillento) y oscuro más luminosa. Los tests comprueban, mezclando al 30 % sobre el fondo de cada tema, que el texto se lee (≥ 4.5:1), que el resaltado se distingue del fondo (distancia RGB ≥ 35) y de los otros colores (≥ 30).
  - **Tocar un resaltado**: `addDecorationListener("highlights")` → `onHighlightTapped` → editor (`HighlightEditorSheet`: color al momento, nota con "Guardar", borrar). Readium consulta el listener ANTES que `onTap`; al devolver `true`, ese toque no muestra los controles ni pasa página. Mientras hay texto seleccionado Readium no reenvía `onTap`, así que la selección no interfiere con el toque central.
  - **Deshacer**: al borrar desde el editor (que se cierra) el Snackbar sale en el lector (`ReaderBottomArea`, en el `ComposeView` inferior `wrap_content`); al borrar desde la pestaña, en el propio panel. Se reinserta con el mismo `id`.
  - **Pestaña "Resaltados"** del panel (solo EPUB): texto recortado (`highlightPreviewText`, puro), color, nota y capítulo (calculado con `findCurrentTocIndex` desde su locator), ordenados con `sortedByBookPosition`. PDF: sin pestaña, sin menú de selección ni decoraciones (`PdfNavigatorFragment` no es `DecorableNavigator` ni `SelectableNavigator`).
- **Tema en PDF (Fase 7, parte A)**: el tema global se aplica a los PDF con un `ColorMatrixColorFilter` en una capa hardware (`setLayerType(LAYER_TYPE_HARDWARE, paint)`) sobre la vista pública del `PdfNavigatorFragment`; tema claro o interruptor apagado → `LAYER_TYPE_NONE`. Se aplica en vivo desde `repeatOnLifecycle(STARTED)` (solo cuando cambian tema o interruptor) sin recargar el documento.
  - Por qué no el modo noche del visor (`PDFView.setNightMode` / `Configurator.nightMode`, de AndroidPdfViewer): solo pone una matriz de inversión fija, el `PDFView` es interno del fragment de Readium y el `Configurator` solo se aplica al recrear el documento.
  - Matrices puras con tests en `PdfThemeFilter.kt`: **oscuro** = inversión + rotación de tono 180° (`feColorMatrix hueRotate`, conserva grises; los colores de las ilustraciones mantienen su tono) con el rango reasignado a los colores del tema (blanco → `#1F1F1F`, negro → `#EDE7DC`); **sepia** = reasignación lineal por canal (blanco → `#F4E8D0`, negro → `#5B4636`); **claro** = sin filtro.
  - Interruptor por libro "Aplicar tema a este PDF" (`ReaderSettings.pdfApplyTheme`, por defecto activado): columna en `book_reader_settings` (v5) y clave general `pdf_apply_theme` en DataStore (ausente = activado). Sigue las reglas de la 4C (cambiarlo crea la fila del libro, "Aplicar a todos" lo copia, "Valores originales" no lo toca).
- **Avance automático (Fase 7, parte B)**: botón ▶/⏸ y velocidad `[−] n [+]` en la barra inferior. Velocidad 1..10 como ajuste **general** en DataStore (`auto_advance_speed`, fuera de `ReaderSettings`: "Aplicar a todos" no la toca). Lógica pura con tests en `domain/model/AutoAdvance.kt`.
  - **Modos** (`AutoAdvanceMode.from`): EPUB con `overflow.scroll` → `SMOOTH_SCROLL` (bucle JS); PDF con eje vertical y visor encontrado → `PDF_SMOOTH_SCROLL` (ver más abajo); EPUB paginado y PDF horizontal (o sin visor utilizable) → `PAGE_INTERVAL`, una página cada N s. Velocidad geométrica: 8–60 px/s (px CSS en EPUB, dp en PDF) y 60–6 s/página.
  - **EPUB continuo**: bucle JS (`AutoScrollScript.kt`) inyectado con `EpubNavigatorFragment.evaluateJavascript`, con `requestAnimationFrame` y el tiempo **real** entre fotogramas (`dt`, limitado a 100 ms), acumulando la fracción de píxel y desplazando solo píxeles enteros (a nivel 1 el avance por fotograma es < 1 px). Avanza 1,5 s y **descansa 200 ms**: Readium solo publica `currentLocator` tras 100 ms sin scroll (`notifyCurrentLocation` cancela y reinicia un `delay(100)`); sin descansos no se actualizarían ni la barra, ni el capítulo, ni el guardado. Al final del capítulo se espera lo que se tardaría en leer la última pantalla (`endOfChapterDwellMs`) y `goForward()` salta al siguiente; en el último (`isLastResource`) se pausa. La velocidad se escribe con `Locale.ROOT` (con el teléfono en español "8,5" rompería el JS). Al reiniciar el bucle no se envía el script de parada (podría llegar después del de arranque); el de arranque ya para el anterior.
  - **Paginado / PDF horizontal**: `goForward(animated = true)` cada N s. Final: PDF devuelve `false`; EPUB devuelve siempre `true`, así que se comprueba si la posición no cambió (`isSamePage`).
  - **Pausas** (`autoAdvanceTransition`, máquina de estados pura): solo el botón reanuda. Pausan: toque (lo intercepta un `InputListener` registrado **el primero**; avanzando solo pausa y muestra la barra, se consume), arrastre (pausa sin consumir; en EPUB llega por `onDrag`, en PDF vertical se detecta porque el documento se movió sin nosotros; en PDF horizontal no se puede detectar), abrir índice/ajustes/editor de resaltado, empezar a seleccionar texto (`onCreateActionMode`), salir del lector (`onStop`, también al girar la pantalla) y llegar al final.
  - `FLAG_KEEP_SCREEN_ON` solo mientras avanza. **Guardado**: en pausa `debounce(1 s)`; avanzando `sample(15 s)` (con scroll continuo el debounce no dispararía nunca) y guardado inmediato al pausar. `savePosition` ignora una posición idéntica a la última guardada, así pausar no escribe dos veces.
  - **PDF vertical: desplazamiento suave** (`PdfSmoothScroller`). Se busca el `PDFView` dentro de `publicationView` y se usa solo su API pública: `moveRelativeTo` en cada fotograma (bucle con `Choreographer`, tiempo real entre fotogramas, fracción de píxel acumulada con `scrollStep`, velocidad en dp/s × densidad) y `setPositionOffset(positionOffset, false)` cada 250 ms. Comprobado en el bytecode: `moveTo`/`moveRelativeTo` solo redibujan; `setPositionOffset` llama a `loadPageByOffset()`, que avisa del cambio de página (`showPage` → `callOnPageChange` → Readium → `currentLocator`) y carga las zonas nuevas (`loadPages`). Sin micro-pausas: en PDF Readium recibe el cambio de página directamente. `stopFling()` al empezar.
    - Final: el visor no se mueve al pedirlo (`moveTo` se queda en el tope) o `positionOffset == 1` (umbral exacto: 0,999 pararía ~1 página antes en un PDF largo). Movimiento manual (dedo, pellizco): la posición real difiere de la que dejamos → pausa como `DRAG`; el margen (`movedByUserTolerancePx` = 3 px + 1e-6 × posición) absorbe el redondeo `Float` en documentos de millones de px. Al no haber gestos sintéticos, el listener de toques no se activa.
    - Horizontal, visor no encontrado o documento que cabe en pantalla → paso de página por tiempo. Una excepción del visor durante el avance también cae al modo por páginas (no cierra la app).
- Los errores de apertura/importación se muestran al usuario con un mensaje claro; nunca uses `!!` ni `getOrThrow()` sin manejar el fallo.

## Forma de trabajar
1. **Antes de escribir código en una tarea no trivial, presenta un plan corto** (archivos a crear/modificar) y espera confirmación.
2. Cambios pequeños e incrementales: una funcionalidad por vez, que compile al terminar.
3. No refactorices ni renombres código que no forma parte de la tarea.
4. No borres archivos ni sobrescribas configuración (`build.gradle.kts`, `AndroidManifest.xml`, `libs.versions.toml`) sin decirlo explícitamente.
5. Si algo no está claro o hay varias opciones razonables, pregunta en vez de suponer.
6. Al terminar, resume: qué cambió, cómo probarlo en el dispositivo y qué queda pendiente.

## Git
- Commits pequeños, uno por paso que compile. Formato: `tipo: descripción` (`feat`, `fix`, `refactor`, `docs`, `build`, `test`).
- **No hagas commit ni push sin que te lo pidan.**
- Nunca subas `local.properties`, keystores, `.idea/` personal ni archivos de libros de prueba con derechos de autor.

## Fuera de alcance por ahora
DRM/LCP, sincronización en la nube, OPDS, audiolibros, TTS. No los implementes sin que se pidan.

## Estado y hoja de ruta
- [x] Fase 1 (realizada realmente dentro de la Fase 2A, no antes): entorno, dependencias, paquetes, `BookEntity`, `BookDao` y `AppDatabase` con Room/KSP.
- [x] Fase 2A: `BookImporter` (EPUB/PDF), `BookRepository` y pantalla temporal de biblioteca (lista con portada, título, autor y formato).
- [x] Fase 2B: biblioteca definitiva en cuadrícula de portadas con progreso, orden guardado, borrado con confirmación y migración de Room v1 → v2.
- [x] Fase 3: `ReaderActivity` con EPUB y PDF (navigators de Readium), apertura desde la biblioteca y guardado del `Locator` con porcentaje en la lista.
- [x] Fase 3B: índice de capítulos (con lista de páginas en PDF sin índice), capítulo actual, barra inferior de progreso y controles en sepia cálido.
- [x] Fase 4A: controles del lector (toque central, barra superior, panel de ajustes) y preferencias de lectura con DataStore (tamaño de letra y tema claro/sepia/oscuro en EPUB; eje vertical/horizontal en PDF).
- [x] Fase 4B: más ajustes EPUB (tipo de letra, interlineado, márgenes, alineación con división silábica, modo continuo y Restablecer), con `publisherStyles` automático.
- [x] Fase 4C: ajustes de lectura por libro (tabla `book_reader_settings`, migración v2 → v3), tema siempre global, "Aplicar a todos" / "Usar ajustes generales" con confirmación y "Valores originales".
- [x] Fase 5, parte 1: marcadores (EPUB y PDF), pestañas en el panel y migración v3 → v4 (tablas `bookmarks` y `highlights`).
- [x] Fase 5, parte 2: resaltados (solo EPUB) con decoraciones de Readium, menú de selección propio (Resaltar, Copiar, Compartir), colores por tema, notas y pestaña Resaltados.
- [ ] Fase 6: soporte CBZ.
- [x] Fase 7, parte A: tema (oscuro/sepia) en PDF con filtro de color e interruptor por libro, migración v4 → v5.
- [x] Fase 7, parte B: avance automático (scroll suave en EPUB continuo y en PDF vertical; pasar página cada N s en EPUB paginado y PDF horizontal), pausas automáticas y pantalla encendida. Incluye `AndroidPdfViewer` como dependencia explícita (ver "Workarounds conocidos").

Actualiza esta lista cuando termines una fase.
