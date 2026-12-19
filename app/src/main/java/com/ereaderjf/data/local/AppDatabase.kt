package com.ereaderjf.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Base de datos local.
 *
 * Historial de versiones (las migraciones están en `Migrations.kt`):
 * - 1: tabla `books` inicial.
 * - 2: columna `lastOpenedAt` para ordenar por "leídos recientemente".
 * - 3: tabla `book_reader_settings` (ajustes de lectura por libro).
 * - 4: tablas `bookmarks` y `highlights`, con índice en `bookId`.
 * - 5: columna `pdfApplyTheme` en `book_reader_settings` (tema en PDF por libro).
 * - 6: columna `comicReadingDirection` en `book_reader_settings` (dirección del cómic por libro).
 *
 * `exportSchema = true`: Room guarda el esquema de cada versión en
 * `app/schemas/` (ruta configurada en `build.gradle.kts`). Cuando cambie el
 * esquema hay que subir `version` y añadir una migración explícita: hay datos
 * reales en los dispositivos, así que nada de fallback destructivo.
 */
@Database(
    entities = [
        BookEntity::class,
        BookReaderSettingsEntity::class,
        BookmarkEntity::class,
        HighlightEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao

    abstract fun bookReaderSettingsDao(): BookReaderSettingsDao

    abstract fun bookmarkDao(): BookmarkDao

    abstract fun highlightDao(): HighlightDao

    companion object {
        private const val DATABASE_NAME = "ereader.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME,
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build().also { instance = it }
            }
    }
}
