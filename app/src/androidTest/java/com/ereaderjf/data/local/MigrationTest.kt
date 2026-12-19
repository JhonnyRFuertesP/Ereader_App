package com.ereaderjf.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Comprueba que las migraciones conservan los datos (1 → 2, 2 → 3, 3 → 4,
 * 4 → 5 y las cadenas completas desde la v1) y que ajustes por libro, marcadores y
 * resaltados se borran en cascada con su libro.
 *
 * ⚠️ Ejecutar SOLO en un emulador: `connectedAndroidTest` desinstala la app al
 * terminar y se borrarían los libros de un teléfono real.
 *
 * Usa una base de datos de test propia (`migration-test.db`), no la de la app.
 * Los esquemas antiguos salen de `app/schemas/.../<versión>.json`.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migrate1To2_keepsBooksAndBackfillsLastOpenedAt() {
        // Base en versión 1 con un libro leído (con posición) y otro sin abrir.
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress) VALUES " +
                    "(1, 'Leído', 'Autora', 'EPUB', '/books/a.epub', '/covers/a.jpg', " +
                    "'hash-a', 1000, '{\"href\":\"c1\"}', 0.5)",
            )
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress) VALUES " +
                    "(2, 'Sin abrir', '', 'PDF', '/books/b.pdf', NULL, " +
                    "'hash-b', 2000, NULL, 0.0)",
            )
        }

        // Migra y valida que la tabla coincide con el esquema v2 de la entidad.
        helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2).close()

        // Abre con Room para leer a través del DAO real.
        val database = Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java,
            TEST_DB,
        )
            .addMigrations(*ALL_MIGRATIONS)
            .build()

        try {
            runBlocking {
                val read = database.bookDao().findById(1)
                val unopened = database.bookDao().findById(2)

                assertEquals("Leído", read?.title)
                assertEquals("/books/a.epub", read?.filePath)
                assertEquals("""{"href":"c1"}""", read?.lastLocatorJson)
                assertEquals(0.5f, read?.progress)
                assertEquals(1000L, read?.lastOpenedAt)

                assertEquals("Sin abrir", unopened?.title)
                assertNull(unopened?.coverPath)
                assertNull(unopened?.lastOpenedAt)
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun migrate2To3_keepsBooksAndCreatesEmptySettingsTable() {
        helper.createDatabase(TEST_DB, 2).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress, lastOpenedAt) VALUES " +
                    "(1, 'Leído', 'Autora', 'EPUB', '/books/a.epub', NULL, " +
                    "'hash-a', 1000, '{\"href\":\"c1\"}', 0.5, 5000)",
            )
        }

        // Valida que la tabla nueva coincide con 3.json (columnas, PK y FK).
        helper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3).close()

        withRoomDatabase { database ->
            val book = database.bookDao().findById(1)
            assertEquals("Leído", book?.title)
            assertEquals(5000L, book?.lastOpenedAt)
            assertEquals(0.5f, book?.progress)
            // Ningún libro tiene ajustes propios tras migrar: usan los generales.
            assertNull(database.bookReaderSettingsDao().get(1))
        }
    }

    @Test
    fun migrate1To3_runsBothMigrationsInOrder() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress) VALUES " +
                    "(1, 'Antiguo', '', 'PDF', '/books/b.pdf', NULL, " +
                    "'hash-b', 2000, '{\"href\":\"b.pdf\"}', 0.25)",
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 3, true, *ALL_MIGRATIONS).close()

        withRoomDatabase { database ->
            val book = database.bookDao().findById(1)
            assertEquals("Antiguo", book?.title)
            assertEquals(2000L, book?.lastOpenedAt)
            assertNull(database.bookReaderSettingsDao().get(1))
        }
    }

    /**
     * Prueba que `PRAGMA foreign_keys = ON` está activo: sin él, SQLite
     * ignoraría el `ON DELETE CASCADE` y los ajustes quedarían huérfanos.
     */
    @Test
    fun deletingBookDeletesItsSettings() {
        helper.createDatabase(TEST_DB, 2).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress, lastOpenedAt) VALUES " +
                    "(1, 'Con ajustes', '', 'EPUB', '/books/c.epub', NULL, " +
                    "'hash-c', 3000, NULL, 0.0, NULL), " +
                    "(2, 'Otro', '', 'EPUB', '/books/d.epub', NULL, " +
                    "'hash-d', 4000, NULL, 0.0, NULL)",
            )
        }
        helper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3).close()

        withRoomDatabase { database ->
            val settingsDao = database.bookReaderSettingsDao()
            for (bookId in listOf(1L, 2L)) {
                settingsDao.save(
                    BookReaderSettingsEntity(
                        bookId = bookId,
                        fontSize = 1.25,
                        fontFamily = "SERIF",
                        lineHeight = null,
                        pageMargins = "WIDE",
                        textAlign = null,
                        readingMode = "SCROLL",
                        pdfScrollAxis = "VERTICAL",
                    ),
                )
            }

            database.bookDao().deleteById(1)

            assertNull(settingsDao.get(1))
            // Los ajustes de los demás libros no se tocan.
            assertEquals("SERIF", settingsDao.get(2)?.fontFamily)
        }
    }

    @Test
    fun migrate3To4_keepsBooksAndBookSettingsAndCreatesEmptyTables() {
        helper.createDatabase(TEST_DB, 3).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress, lastOpenedAt) VALUES " +
                    "(1, 'Con ajustes', 'Autora', 'EPUB', '/books/a.epub', NULL, " +
                    "'hash-a', 1000, NULL, 0.4, 2000)",
            )
            db.execSQL(
                "INSERT INTO book_reader_settings (bookId, fontSize, fontFamily, lineHeight, " +
                    "pageMargins, textAlign, readingMode, pdfScrollAxis) VALUES " +
                    "(1, 1.25, 'SERIF', NULL, 'WIDE', NULL, 'PAGINATED', 'VERTICAL')",
            )
        }

        // Valida tablas, índices y claves foráneas contra 4.json.
        helper.runMigrationsAndValidate(TEST_DB, 4, true, MIGRATION_3_4).close()

        withRoomDatabase { database ->
            assertEquals("Con ajustes", database.bookDao().findById(1)?.title)
            assertEquals("SERIF", database.bookReaderSettingsDao().get(1)?.fontFamily)
            assertTrue(database.bookmarkDao().observeForBook(1).first().isEmpty())
            assertTrue(database.highlightDao().observeForBook(1).first().isEmpty())
        }
    }

    @Test
    fun migrate1To4_runsAllMigrationsInOrder() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress) VALUES " +
                    "(1, 'Muy antiguo', '', 'EPUB', '/books/v1.epub', NULL, " +
                    "'hash-v1', 500, '{\"href\":\"c1\"}', 0.75)",
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 4, true, *ALL_MIGRATIONS).close()

        withRoomDatabase { database ->
            val book = database.bookDao().findById(1)
            assertEquals("Muy antiguo", book?.title)
            assertEquals(0.75f, book?.progress)
            assertEquals(500L, book?.lastOpenedAt)
            assertNull(database.bookReaderSettingsDao().get(1))
            assertTrue(database.bookmarkDao().observeForBook(1).first().isEmpty())
        }
    }

    @Test
    fun deletingBookDeletesItsBookmarksAndHighlights() {
        helper.createDatabase(TEST_DB, 3).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress, lastOpenedAt) VALUES " +
                    "(1, 'Borrable', '', 'EPUB', '/books/e.epub', NULL, 'hash-e', 1, NULL, 0.0, NULL), " +
                    "(2, 'Se queda', '', 'EPUB', '/books/f.epub', NULL, 'hash-f', 2, NULL, 0.0, NULL)",
            )
        }
        helper.runMigrationsAndValidate(TEST_DB, 4, true, MIGRATION_3_4).close()

        withRoomDatabase { database ->
            val bookmarks = database.bookmarkDao()
            val highlights = database.highlightDao()
            for (bookId in listOf(1L, 2L)) {
                bookmarks.insert(
                    BookmarkEntity(
                        bookId = bookId,
                        locatorJson = "{}",
                        chapterTitle = "Capítulo",
                        progression = 0.5,
                        createdAt = 10,
                    ),
                )
                highlights.insert(
                    HighlightEntity(
                        bookId = bookId,
                        locatorJson = "{}",
                        color = "YELLOW",
                        note = null,
                        createdAt = 10,
                    ),
                )
            }

            database.bookDao().deleteById(1)

            assertTrue(bookmarks.observeForBook(1).first().isEmpty())
            assertTrue(highlights.observeForBook(1).first().isEmpty())
            // Lo del otro libro no se toca.
            assertEquals(1, bookmarks.observeForBook(2).first().size)
            assertEquals(1, highlights.observeForBook(2).first().size)
        }
    }

    @Test
    fun migrate4To5_keepsBookSettingsAndEnablesPdfTheme() {
        helper.createDatabase(TEST_DB, 4).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress, lastOpenedAt) VALUES " +
                    "(1, 'Manual', '', 'PDF', '/books/m.pdf', NULL, 'hash-m', 1, NULL, 0.3, 5)",
            )
            db.execSQL(
                "INSERT INTO book_reader_settings (bookId, fontSize, fontFamily, lineHeight, " +
                    "pageMargins, textAlign, readingMode, pdfScrollAxis) VALUES " +
                    "(1, 1.5, NULL, 1.4, 'NARROW', 'JUSTIFY', 'SCROLL', 'HORIZONTAL')",
            )
            db.execSQL(
                "INSERT INTO bookmarks (id, bookId, locatorJson, chapterTitle, progression, createdAt) " +
                    "VALUES (7, 1, '{}', 'Tema 2', 0.5, 10)",
            )
        }

        // Valida la columna nueva (tipo, NOT NULL y DEFAULT 1) contra 5.json.
        helper.runMigrationsAndValidate(TEST_DB, 5, true, MIGRATION_4_5).close()

        withRoomDatabase { database ->
            val settings = database.bookReaderSettingsDao().get(1)
            assertEquals(true, settings?.pdfApplyTheme)
            // El resto de valores no se toca.
            assertEquals(1.5, settings?.fontSize)
            assertEquals(1.4, settings?.lineHeight)
            assertEquals("JUSTIFY", settings?.textAlign)
            assertEquals("HORIZONTAL", settings?.pdfScrollAxis)
            assertEquals("Manual", database.bookDao().findById(1)?.title)
            assertEquals(7L, database.bookmarkDao().observeForBook(1).first().single().id)
        }
    }

    @Test
    fun migrate5To6_keepsBookSettingsAndReadsLeftToRight() {
        helper.createDatabase(TEST_DB, 5).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress, lastOpenedAt) VALUES " +
                    "(1, 'Manual', '', 'PDF', '/books/m.pdf', NULL, 'hash-m', 1, NULL, 0.3, 5)",
            )
            db.execSQL(
                "INSERT INTO book_reader_settings (bookId, fontSize, fontFamily, lineHeight, " +
                    "pageMargins, textAlign, readingMode, pdfScrollAxis, pdfApplyTheme) VALUES " +
                    "(1, 1.5, NULL, 1.4, 'NARROW', 'JUSTIFY', 'SCROLL', 'HORIZONTAL', 0)",
            )
        }

        // Valida la columna nueva (tipo, NOT NULL y DEFAULT 'LEFT_TO_RIGHT') contra 6.json.
        helper.runMigrationsAndValidate(TEST_DB, 6, true, MIGRATION_5_6).close()

        withRoomDatabase { database ->
            val settings = database.bookReaderSettingsDao().get(1)
            assertEquals("LEFT_TO_RIGHT", settings?.comicReadingDirection)
            // El resto de valores no se toca.
            assertEquals(false, settings?.pdfApplyTheme)
            assertEquals(1.5, settings?.fontSize)
            assertEquals("HORIZONTAL", settings?.pdfScrollAxis)
            assertEquals("Manual", database.bookDao().findById(1)?.title)
        }
    }

    @Test
    fun migrate1To6_runsAllMigrationsInOrder() {
        helper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO books (id, title, author, format, filePath, coverPath, " +
                    "fileHash, dateAdded, lastLocatorJson, progress) VALUES " +
                    "(1, 'Desde la v1', '', 'PDF', '/books/v1.pdf', NULL, " +
                    "'hash-v1', 500, '{\"href\":\"v1.pdf\"}', 0.1)",
            )
        }

        helper.runMigrationsAndValidate(TEST_DB, 6, true, *ALL_MIGRATIONS).close()

        withRoomDatabase { database ->
            val book = database.bookDao().findById(1)
            assertEquals("Desde la v1", book?.title)
            assertEquals(500L, book?.lastOpenedAt)
            assertNull(database.bookReaderSettingsDao().get(1))
            assertTrue(database.bookmarkDao().observeForBook(1).first().isEmpty())
            assertTrue(database.highlightDao().observeForBook(1).first().isEmpty())
        }
    }

    /** Abre la base de test con Room (que activa las claves foráneas) y la cierra. */
    private fun withRoomDatabase(block: suspend (AppDatabase) -> Unit) {
        val database = Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java,
            TEST_DB,
        )
            .addMigrations(*ALL_MIGRATIONS)
            .build()
        try {
            runBlocking { block(database) }
        } finally {
            database.close()
        }
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
