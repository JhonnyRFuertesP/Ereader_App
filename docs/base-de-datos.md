# Base de datos y migraciones

- **Hay datos reales en los dispositivos: nunca `fallbackToDestructiveMigration`.** Cada cambio de esquema sube `version` en `AppDatabase` y añade una `Migration` explícita en `data/local/Migrations.kt` (y a `ALL_MIGRATIONS`).
- `exportSchema = true`: Room escribe `app/schemas/com.ereaderjf.data.local.AppDatabase/<versión>.json` (opción KSP `room.schemaLocation` en `app/build.gradle.kts`, sin plugin de Room). **Esos JSON se versionan en git**; no los borres ni edites a mano.
- La columna que añade una migración debe ser idéntica a la que Room generaría desde la entidad (mismo tipo, nulabilidad y `DEFAULT`): compara con el `createSql` del JSON nuevo. Si no coinciden, Room falla al abrir la base.
- Una FK cuya columna hija no es PK necesita `@Index` (Room avisa; sin él cada borrado en la tabla padre recorre la hija entera).

## Historial de versiones
- **v1**: tabla `books`.
- **v2**: `lastOpenedAt INTEGER` (nullable), rellenada con `dateAdded` en los libros que ya tenían posición guardada.
- **v3**: tabla `book_reader_settings` (ajustes por libro; `bookId` PK + FK a `books.id` con `ON DELETE CASCADE`; sin `CREATE INDEX` porque la PK ya cubre la FK). La migración copia literalmente el `createSql` de `3.json`.
- **v4**: tablas `bookmarks` y `highlights` (FK a `books.id` con `ON DELETE CASCADE` y `@Index("bookId")`). `id` con `AUTOINCREMENT`, así "Deshacer" reinserta con el mismo `id` sin chocar.
- **v6**: columna `comicReadingDirection TEXT NOT NULL DEFAULT 'LEFT_TO_RIGHT'` en `book_reader_settings` (dirección del cómic por libro). Para un `TEXT`, Room pone las comillas al generar el `DEFAULT` a partir de `@ColumnInfo(defaultValue = "LEFT_TO_RIGHT")`.
- **v5**: columna `pdfApplyTheme INTEGER NOT NULL DEFAULT 1` en `book_reader_settings` (`ALTER TABLE ADD COLUMN`; el `DEFAULT` es obligatorio para un `NOT NULL` añadido y debe coincidir con `@ColumnInfo(defaultValue = "1")`).

## Claves foráneas
Room ejecuta `PRAGMA foreign_keys = ON` en `onOpen` (comprobado en `AppDatabase_Impl`). Sin él SQLite ignora `ON DELETE CASCADE`; `MigrationTest.deletingBookDeletesItsSettings` lo verifica.

## Tests de migración
- `app/src/androidTest/.../data/local/MigrationTest.kt` (`room-testing` + `MigrationTestHelper`, que lee los JSON como assets del androidTest).
- Casos: 1→2, 2→3, 1→3, 3→4, 1→4, 4→5, 5→6, 1→6 seguido y borrado en cascada (ajustes por libro, marcadores y resaltados).
- ⚠️ **`connectedAndroidTest` solo en un emulador, nunca en el teléfono con datos reales**: al terminar desinstala la app y se pierden libros, progreso y preferencias. Los agentes no lo ejecutan; lo lanza el autor.

## Respaldo antes de instalar una migración (lo hace el autor)
```
adb exec-out run-as com.ereaderjf tar cf - databases files > ~/respaldos-ereader/backup-vN.tar
tar tf ~/respaldos-ereader/backup-vN.tar | head
```
