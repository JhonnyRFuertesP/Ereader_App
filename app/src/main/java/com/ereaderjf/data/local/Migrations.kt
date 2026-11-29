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

/** Todas las migraciones, en orden. Las usan `AppDatabase` y los tests. */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)
