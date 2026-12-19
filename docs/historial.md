# Estado y hoja de ruta

Versiones etiquetadas: `v0.1.0` (hasta Fase 5) y `v0.2.0` (Fase 7).

- [x] Fase 1 (hecha dentro de la 2A): entorno, dependencias, paquetes, `BookEntity`, `BookDao`, `AppDatabase` con Room/KSP.
- [x] Fase 2A: `BookImporter` (EPUB/PDF), `BookRepository` y biblioteca temporal.
- [x] Fase 2B: biblioteca en cuadrícula con progreso, orden guardado, borrado con confirmación; migración v1 → v2.
- [x] Fase 3A: `ReaderActivity` con EPUB y PDF, apertura desde la biblioteca, guardado del `Locator`.
- [x] Fase 3B: índice (lista de páginas en PDF sin índice), capítulo actual, barra inferior, controles en sepia cálido.
- [x] Fase 4A: controles del lector y preferencias con DataStore (tamaño de letra, tema; eje en PDF).
- [x] Fase 4B: letra, interlineado, márgenes, alineación con división silábica, modo continuo; `publisherStyles` automático.
- [x] Fase 4C: ajustes por libro (migración v2 → v3), tema global, "Aplicar a todos" / "Usar ajustes generales" / "Valores originales".
- [x] Fase 5, parte 1: marcadores y migración v3 → v4.
- [x] Fase 5, parte 2: resaltados (solo EPUB), menú de selección propio, colores por tema, notas.
- [x] Fase 6: soporte CBZ con visor propio en Compose (zoom, manga de derecha a izquierda por libro); migración v5 → v6.
- [x] Fase 7, parte A: tema en PDF con filtro de color e interruptor por libro; migración v4 → v5.
- [x] Fase 7, parte B: avance automático (suave en EPUB continuo y PDF vertical; por tiempo en paginado y PDF horizontal).
- [x] Selector de tema en el panel de ajustes de PDF.

- [x] TXT → EPUB al importar (codificación, párrafos y capítulos detectados).
- [x] EPUB de diseño fijo: panel de ajustes solo con el tema.

Pendientes sugeridos: copia de seguridad (exportar/importar), pulido (nombre, README).
- [x] Experimento androidx.pdf (rama): prototipo con `PdfView` probado.
- [x] Experimento androidx.pdf (rama): integración con `ReaderViewer` (posición, índice, marcadores, resaltados guardados, tema, avance), probada en teléfono.
- [x] androidx.pdf pasa a `main` (Readium de respaldo). La versión solo Readium queda en la rama `version-readium`.

