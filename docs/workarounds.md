# Workarounds conocidos

- **`android.disallowKotlinSourceSets=false`** en `gradle.properties`: AGP 9 usa Kotlin integrado y KSP 2.2.10 todavía registra sus fuentes generadas con el DSL antiguo de `kotlin.sourceSets`; sin este flag falla la configuración de `:app`. Quitarlo cuando KSP soporte el Kotlin integrado de AGP 9.
- **JitPack restringido a `com.github.marain87`** en `settings.gradle.kts`: `readium-adapter-pdfium:3.1.2` depende de `AndroidPdfViewer:3.2.8`, que solo se publica en JitPack. El filtro de contenido evita que el resto de dependencias se resuelvan desde ese repositorio.
- **`androidx.fragment` es dependencia explícita**: `readium-navigator` declara `appcompat` en scope `runtime`, así que `FragmentActivity`/`FragmentFactory` no llegan al *compile classpath*. Se añadió `fragment-ktx` con la misma versión que ya resolvía en runtime.
- **`CompositeFragmentFactory` de Readium es API interna** (`@InternalReadiumApi`): para la factory dummy del lector usamos una delegación propia de ~10 líneas en `ReaderNavigator.kt`.
- **`AndroidPdfViewer` es dependencia explícita** (`com.github.marain87:AndroidPdfViewer:3.2.8`): es el visor que usa `readium-adapter-pdfium` por dentro, pero el adaptador solo lo trae en el *runtime classpath*. Se declara (misma versión, no cambia lo que se empaqueta) para usar su API pública en el avance suave de PDF. **Al actualizar Readium**, comprobar que la versión sigue alineada con la del adaptador:
  ```
  ./gradlew :app:dependencies --configuration debugRuntimeClasspath | grep -i pdfviewer
  ```
  Debe aparecer una sola versión y sin `->` (que indicaría que Gradle la cambió). Si el adaptador pasa a otra versión, subir `androidPdfViewer` en `libs.versions.toml` a esa misma.

## androidx.pdf (visor PDF en teléfonos compatibles)
- `androidx.pdf:pdf-viewer` y `pdf-document-service` **1.0.0-beta01** (ambos `minSdk` 28). `tools:overrideLibrary="androidx.pdf,androidx.pdf.core,androidx.pdf.document.service"` en el manifiesto; su código solo se usa tras `PdfxCompatibility.isDeviceSupported()` (API ≥ 31 y extensión S ≥ 13) y vive solo en `ui/reader/pdfx/`.
- Efecto en `debugRuntimeClasspath`: `material` 1.10.4 → 1.13.0 (la usa Readium), `customview` 1.0 → 1.2, `autofill` 1.0 → 1.3, `coordinatorlayout` 1.0 → 1.1, `drawerlayout` 1.0 → 1.1.1, `dynamicanimation` 1.0 → 1.1, `kotlin-bom` 1.8.0 → 1.8.22. Nuevas: `viewpager2` 1.1.0-beta02, `cardview`, `graphics-shapes`.
- Ramas: `main` tiene androidx.pdf + Readium de respaldo y se instala como la app normal. `version-readium` conserva la versión solo con Readium y su debug se instala aparte (`com.ereaderjf.readium`, datos propios).

