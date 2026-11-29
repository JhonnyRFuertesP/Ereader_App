package com.ereaderjf

import android.content.Context
import com.ereaderjf.data.local.AppDatabase
import com.ereaderjf.data.preferences.LibraryPreferencesRepository
import com.ereaderjf.data.preferences.ReaderPreferencesRepository
import com.ereaderjf.data.repository.BookReaderSettingsRepository
import com.ereaderjf.data.repository.BookRepository
import com.ereaderjf.data.repository.BookmarkRepository
import com.ereaderjf.data.repository.HighlightRepository
import com.ereaderjf.reader.BookImporter
import com.ereaderjf.reader.ReaderRepository
import com.ereaderjf.reader.ReadiumServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

    /**
     * Alcance que vive lo que vive el proceso.
     *
     * Se usa para escrituras que no deben cancelarse al cerrar una pantalla:
     * por ejemplo, guardar la última posición de lectura justo cuando el
     * usuario sale del lector y su `viewModelScope` ya se está cancelando.
     */
    val applicationScope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        booksDir = booksDir,
        coversDir = coversDir,
    )

    val bookReaderSettingsRepository: BookReaderSettingsRepository = BookReaderSettingsRepository(
        dao = database.bookReaderSettingsDao(),
    )

    val bookmarkRepository: BookmarkRepository = BookmarkRepository(
        dao = database.bookmarkDao(),
    )

    val highlightRepository: HighlightRepository = HighlightRepository(
        dao = database.highlightDao(),
    )

    val readerRepository: ReaderRepository = ReaderRepository(
        readium = readiumServices,
        bookDao = database.bookDao(),
        bookSettingsRepository = bookReaderSettingsRepository,
    )

    val libraryPreferencesRepository: LibraryPreferencesRepository = LibraryPreferencesRepository(
        context = appContext,
        applicationScope = applicationScope,
    )

    val readerPreferencesRepository: ReaderPreferencesRepository = ReaderPreferencesRepository(
        context = appContext,
        applicationScope = applicationScope,
    )
}
