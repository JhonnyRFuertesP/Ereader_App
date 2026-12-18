# AGENTS.md — EreaderJF

Lector de ebooks para Android (EPUB y PDF; CBZ pendiente). Proyecto personal. Prefiere soluciones
simples y legibles. Respuestas breves: sin explicaciones salvo que se pidan o la decisión sea arriesgada.

## Idioma
- Conversación, commits y documentación: español. Código: inglés.
- Textos visibles al usuario: siempre en `res/values/strings.xml`.

## Entorno
- Bazzite (Fedora Atómica, inmutable): no uses `dnf` ni `rpm-ostree`; no instales nada a nivel de sistema sin preguntar.
- JDK de Android Studio (`JAVA_HOME` en `~/.bashrc`). Si Gradle no encuentra Java: `source ~/.bashrc`.
- Usa siempre `./gradlew`.

## Comandos
| Acción | Comando |
|---|---|
| Compilar | `./gradlew assembleDebug -q` |
| Tests unitarios | `./gradlew testDebugUnitTest -q` |
| Lint | `./gradlew lintDebug -q` |
| Instalar | `./gradlew installDebug` |

- Compila tras cada paso. Tests y lint **solo al final** de la tarea.
- Si falla, muestra solo las líneas de error relevantes, no el log completo.

## Stack (no cambiar sin preguntar)
Kotlin, Compose + Material 3, Room (KSP), DataStore, Coil, Readium Kotlin Toolkit 3.1.2 (PDF con
`readium-adapter-pdfium`), corrutinas y `Flow` (nada de LiveData, RxJava ni `GlobalScope`).
DI manual con `AppContainer` (sin Hilt/Koin). Dos Activities: `MainActivity` (biblioteca) y
`ReaderActivity` (`FragmentActivity`, porque los navigators de Readium son Fragments).

## Dependencias
- Versiones solo en `gradle/libs.versions.toml`.
- No añadas, quites ni actualices dependencias, plugins, AGP, Kotlin o Gradle sin permiso.
- Si tocas Gradle, recuérdame sincronizar Android Studio.

## Arquitectura
```
com.ereaderjf/
├── data/local/        Room: entidades, DAOs, AppDatabase, Migrations
├── data/preferences/  DataStore (lectura y biblioteca)
├── data/repository/   Repositorios: única puerta de datos para la UI
├── domain/model/      Modelos y lógica pura (sin Android)
├── reader/            Integración con Readium (abrir, importar, posición, toc/)
├── ui/library/        Biblioteca (Screen + ViewModel + UiState)
├── ui/reader/         Lector (Activity, ViewModel, navigators, controles, paneles)
└── ui/theme/          Tema Material 3
```
- Flujo: Screen → eventos → ViewModel → Repository → Room/Readium; estado como `StateFlow<UiState>`.
- Los composables no acceden a Room, Readium ni `Context` para lógica. Cada pantalla con `@Preview`.
- Las entidades no salen de `data/`. Disco/red en `Dispatchers.IO`.
- Escrituras que deben sobrevivir al cierre de una pantalla: `AppContainer.applicationScope`.
- La lógica de decisión va en funciones puras con tests unitarios.
- Errores siempre manejados y mostrados al usuario; nunca `!!` ni `getOrThrow()` sin manejar.

## Reglas críticas (no romper nunca)
- **Migraciones**: nunca `fallbackToDestructiveMigration`; migración explícita copiando el `createSql` del JSON de esquema. Enséñame el SQL antes de aplicarlo.
- **`connectedAndroidTest`**: no lo ejecutes nunca (desinstala la app y borra datos reales). Lo lanza el autor en un emulador.
- **Claves de DataStore**: no renombrar ni borrar.
- **Readium**: `Streamer` está obsoleto (usa `AssetRetriever` + `PublicationOpener`). La `fragmentFactory` se fija antes de `super.onCreate()`. `publication.positions()` solo en PDF.
- **Camino "publicación no disponible"** en `ReaderActivity` (`super.onCreate(null)` + `finish()`): no tocar sin motivo.

## Documentación por tema (lee solo la que necesite la tarea)
| Archivo | Léelo si la tarea toca… |
|---|---|
| `docs/base-de-datos.md` | Room, migraciones, tablas, tests de migración |
| `docs/biblioteca.md` | Pantalla de biblioteca, orden, borrado, portadas |
| `docs/lector.md` | ReaderActivity, navigator, posición, preferencias, ajustes por libro, toques, controles, índice |
| `docs/anotaciones.md` | Marcadores o resaltados |
| `docs/pdf-y-avance.md` | Tema en PDF o avance automático |
| `docs/workarounds.md` | Gradle, dependencias o actualizar Readium |
| `docs/historial.md` | Qué fases están hechas |

- **Antes de inspeccionar el código o los AAR de Readium, consulta el doc del tema**: ahí están las APIs ya verificadas.
- Si descubres una API o comportamiento nuevo de Readium, anótalo en el doc correspondiente.

## Forma de trabajar
1. Plan previo **solo** para tareas arriesgadas (migraciones, dependencias, cambios grandes o de Readium). Lo demás, hazlo directamente.
2. Lee solo los archivos que la tarea necesita.
3. Cambios incrementales que compilen; no refactorices fuera de la tarea.
4. No borres archivos ni sobrescribas configuración sin decirlo.
5. Si hay varias opciones razonables, pregunta.
6. Al terminar: resumen en máximo 5 líneas + pasos de prueba. Actualiza los docs afectados y `docs/historial.md`.

## Git
- Commits `tipo: descripción` (`feat`, `fix`, `refactor`, `docs`, `build`, `test`).
- No hagas commit ni push sin que te lo pidan.
- Nunca subas `local.properties`, keystores, `.idea/` personal ni libros con derechos de autor.

## Fuera de alcance
DRM/LCP, sincronización en la nube, OPDS, audiolibros, TTS.
