package com.ereaderjf.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Base de datos local. Versión 1 porque es la primera que se crea en el
 * proyecto (la Fase 1 nunca llegó a incluir Room en el código).
 *
 * `exportSchema = false` evita tener que configurar la carpeta de esquemas
 * mientras la app no esté publicada. Cuando cambie el esquema habrá que subir
 * `version` y añadir una migración (o un fallback destructivo explícito).
 */
@Database(
    entities = [BookEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao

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
                ).build().also { instance = it }
            }
    }
}
