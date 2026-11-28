package com.ereaderjf

import android.content.Context
import com.ereaderjf.data.local.AppDatabase
import com.ereaderjf.data.repository.BookRepository
import com.ereaderjf.reader.BookImporter
import com.ereaderjf.reader.ReadiumServices
import java.io.File

/**
 * Inyección de dependencias manual.
 *
 * Se instancia una vez en [EreaderApplication] y se irá ampliando con los
 * repositorios y servicios que necesiten las pantallas.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val database = AppDatabase.getInstance(appContext)

    val booksDir: File = File(appContext.filesDir, "books").apply { mkdirs() }
    val coversDir: File = File(appContext.filesDir, "covers").apply { mkdirs() }

    private val readiumServices = ReadiumServices(appContext)

    val bookImporter: BookImporter = BookImporter(
        context = appContext,
        readium = readiumServices,
        bookDao = database.bookDao(),
        booksDir = booksDir,
        coversDir = coversDir,
    )

    val bookRepository: BookRepository = BookRepository(
        bookDao = database.bookDao(),
        importer = bookImporter,
    )
}
