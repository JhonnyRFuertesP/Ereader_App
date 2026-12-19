# Biblioteca

## Importación
- Selector del sistema (`ActivityResultContracts.OpenDocument`). Sin permisos de almacenamiento (`READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`).
- Se copia el archivo a `filesDir/books/` y se guarda en Room esa ruta, no la `Uri` original (las `Uri` pueden dejar de ser accesibles).
- CBZ: el selector acepta también `zip` y `octet-stream` (el MIME del CBZ varía según la app de archivos). Se reconoce con `format.conformsTo(Specification.InformalComic)` (un ZIP de imágenes aunque no se llame `.cbz`); una imagen suelta, que Readium también abre, se rechaza. Portada = primera imagen (`ImageParser`).
- Formato detectado por `AssetRetriever` de Readium; no escribir un detector propio de magic bytes salvo que Readium falle en un caso concreto.
- Duplicados detectados por SHA-256 del archivo (`fileHash`, índice único).
- Portadas: se extraen una vez al importar (`publication.cover()`), se guardan como JPEG en `filesDir/covers/` y se cargan con Coil. Nunca imágenes en Room.

## Orden
- `LibrarySortOrder` (dominio) + `List<Book>.sortedFor(order)`: lógica pura con tests.
- "Leídos recientemente" pone los nunca abiertos (`lastOpenedAt == null`) al final, por fecha de importación; "Título" usa `Collator` del idioma. Siempre desempata por `id`.
- El orden elegido se guarda en DataStore (`library_preferences`, clave `library_sort_order`); por defecto, "Leídos recientemente".
- `lastOpenedAt` se actualiza en `LibraryViewModel.openBook` cuando la publicación se abre bien, antes de lanzar el lector.

## Portada ausente
Recuadro con color derivado del título (`placeholderCoverColor`, función pura con tests: tono por `hashCode`, contraste del blanco ≥ 4.5:1).

## Borrar
Pulsación larga → `AlertDialog` (el libro pendiente vive en el `UiState`) → `ReaderRepository.close()` → `BookRepository.deleteBook()`, que borra primero la fila y después el archivo y la portada (solo dentro de `filesDir/books` y `filesDir/covers`). Nunca borrar sin confirmar.
