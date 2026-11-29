package com.ereaderjf.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Comprueba que la migración 1 → 2 conserva los libros.
 *
 * ⚠️ Ejecutar SOLO en un emulador: `connectedAndroidTest` desinstala la app al
 * terminar y se borrarían los libros de un teléfono real.
 *
 * Usa una base de datos de test propia (`migration-test.db`), no la de la app.
 * El esquema v1 sale de `app/schemas/.../1.json`.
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

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
