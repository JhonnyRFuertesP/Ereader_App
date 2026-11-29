package com.ereaderjf.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 → v2: añade `lastOpenedAt` para el orden "Leídos recientemente".
 *
 * Room ejecuta `migrate()` dentro de una transacción: si algo falla, se
 * revierte entero y la base de datos no queda a medias.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Columna nullable, sin DEFAULT ni NOT NULL: es idéntica a la que Room
        // crearía para `val lastOpenedAt: Long? = null`. Al terminar, Room
        // compara la tabla con la entidad y, si no coincide, falla al abrir.
        db.execSQL("ALTER TABLE `books` ADD COLUMN `lastOpenedAt` INTEGER")

        // Los libros con posición guardada se abrieron alguna vez, pero no
        // sabemos cuándo: la fecha de importación es la mejor aproximación y
        // evita que aparezcan como "nunca abiertos" tras actualizar.
        db.execSQL(
            "UPDATE `books` SET `lastOpenedAt` = `dateAdded` " +
                "WHERE `lastLocatorJson` IS NOT NULL",
        )
    }
}

/**
 * v2 → v3: tabla `book_reader_settings` (ajustes de lectura por libro).
 *
 * El SQL es el `createSql` que Room generó en `schemas/.../3.json`, copiado
 * literalmente (con el nombre de tabla real en vez de `${TABLE_NAME}`): así
 * coincide con lo que Room valida al abrir la base.
 *
 * No se copian datos: la tabla empieza vacía y todos los libros siguen con
 * los ajustes generales de DataStore. No hace falta `CREATE INDEX` para la
 * clave foránea porque `bookId` es la clave primaria.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `book_reader_settings` (`bookId` INTEGER NOT NULL, " +
                "`fontSize` REAL NOT NULL, `fontFamily` TEXT, `lineHeight` REAL, " +
                "`pageMargins` TEXT NOT NULL, `textAlign` TEXT, `readingMode` TEXT NOT NULL, " +
                "`pdfScrollAxis` TEXT NOT NULL, PRIMARY KEY(`bookId`), " +
                "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
    }
}

/**
 * v3 → v4: tablas `bookmarks` y `highlights`, cada una con su índice en
 * `bookId` (no es clave primaria, y sin índice el `ON DELETE CASCADE`
 * recorrería la tabla entera; Room avisa si falta).
 *
 * SQL copiado literalmente de `schemas/.../4.json`, con el nombre real de la
 * tabla en vez de `${TABLE_NAME}`; los índices se llaman como Room espera
 * (`index_<tabla>_<columna>`). No se copian datos: las tablas empiezan vacías.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`bookId` INTEGER NOT NULL, `locatorJson` TEXT NOT NULL, `chapterTitle` TEXT, " +
                "`progression` REAL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId` ON `bookmarks` (`bookId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `highlights` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`bookId` INTEGER NOT NULL, `locatorJson` TEXT NOT NULL, `color` TEXT NOT NULL, " +
                "`note` TEXT, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_highlights_bookId` ON `highlights` (`bookId`)")
    }
}

/** Todas las migraciones, en orden. Las usan `AppDatabase` y los tests. */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
