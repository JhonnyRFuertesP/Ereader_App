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
- Kotlin + Jetpack Compose + Material 3. Una sola Activity (`MainActivity`).
- Navegación: Navigation Compose.
- Persistencia: Room con KSP. Preferencias de lectura: DataStore.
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

## Arquitectura
```
com.<paquete>/
├── data/local/        Room: entidades (*Entity), DAOs, AppDatabase
├── data/repository/   Repositorios: única puerta de acceso a datos para la UI
├── domain/model/      Modelos puros de Kotlin (sin dependencias de Android)
├── reader/            Integración con Readium (abrir publicaciones, importar, Locator)
├── ui/library/        Pantalla de biblioteca (Screen + ViewModel + UiState)
├── ui/reader/         Pantalla de lectura (Screen + ViewModel + UiState)
└── ui/theme/          Tema Material 3 (claro / sepia / oscuro)
```
Reglas:
- Flujo unidireccional: `Screen` (Compose) → eventos → `ViewModel` → `Repository` → Room/Readium. El estado sube como `StateFlow<UiState>`.
- Los composables **no** acceden a Room, Readium ni `Context` para lógica; solo muestran estado y emiten eventos.
- Las entidades de Room no salen de `data/`: el repositorio las convierte a modelos de `domain/model`.
- Cada pantalla tiene un `@Preview` con datos falsos.
- Trabajo de disco o red en `Dispatchers.IO`, nunca en el hilo principal.

## Reglas específicas del lector
- **Importación de archivos**: usa el selector del sistema (`ActivityResultContracts.OpenDocument`). No pidas permisos de almacenamiento (`READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`).
- **Copia el archivo importado** al almacenamiento interno de la app (`filesDir/books/`) y guarda en Room esa ruta, no la `Uri` original (las `Uri` pueden dejar de ser accesibles).
- **Detección de formato**: deja que `AssetRetriever` de Readium detecte el tipo de archivo. No escribas tu propio detector de magic bytes salvo que Readium falle en un caso concreto.
- **Portadas**: extráelas una vez al importar, guárdalas como archivo en `filesDir/covers/` y carga con Coil. No guardes imágenes en Room.
- **Posición de lectura**: guarda el `Locator` serializado a JSON (`locator.toJSON().toString()`) en Room. El porcentaje de avance se deriva de `locator.locations.totalProgression`.
- **Navigator en Compose**: los navigators de Readium son Fragments (`EpubNavigatorFragment`, PDF, imágenes). Intégralos con las APIs de interoperabilidad de Fragments en Compose y contempla la recreación de la Activity (rotación, muerte del proceso).
- Cierra la `Publication` (`publication.close()`) cuando el lector se destruya.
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
- [ ] Fase 2B: biblioteca definitiva en cuadrícula de portadas con progreso y botón añadir.
- [ ] Fase 3: `ReaderScreen` con EPUB + guardado de `Locator`.
- [ ] Fase 4: preferencias de lectura (tamaño de letra, tema claro/sepia/oscuro).
- [ ] Fase 5: soporte PDF y CBZ.

Actualiza esta lista cuando termines una fase.
