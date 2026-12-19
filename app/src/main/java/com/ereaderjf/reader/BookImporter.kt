package com.ereaderjf.reader

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.ereaderjf.R
import com.ereaderjf.data.local.BookDao
import com.ereaderjf.data.local.BookEntity
import com.ereaderjf.domain.model.Book
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.reader.txt.EpubBookInfo
import com.ereaderjf.reader.txt.buildEpubEntries
import com.ereaderjf.reader.txt.decodeText
import com.ereaderjf.reader.txt.splitTextBook
import com.ereaderjf.reader.txt.writeEpub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.util.asset.Asset
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.format.Specification
import org.readium.r2.shared.util.mediatype.MediaType
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Importa un EPUB, PDF, CBZ o TXT (convertido a EPUB) desde una [Uri] del selector del sistema.
 *
 * El archivo se copia al almacenamiento interno porque la Uri concedida por
 * `OpenDocument` puede dejar de ser accesible cuando termina el proceso.
 */
class BookImporter(
    context: Context,
    private val readium: ReadiumServices,
    private val bookDao: BookDao,
    private val booksDir: File,
    private val coversDir: File,
) {

    private val appContext = context.applicationContext

    /**
     * Devuelve el [Book] guardado o un fallo con [ImportException].
     *
     * Todo el trabajo (copia, hash, apertura, portada y Room) ocurre en
     * `Dispatchers.IO`. Si algo falla después de copiar, se borran los
     * archivos para no dejar basura.
     */
    suspend fun import(uri: Uri): Result<Book> = withContext(Dispatchers.IO) {
        var bookFile: File? = null
        var coverFile: File? = null
        var asset: Asset? = null
        var publication: Publication? = null

        try {
            val displayName = queryDisplayName(uri)
            val mimeType = appContext.contentResolver.getType(uri)
            val extension = FileNames.extensionFrom(displayName, mimeType)

            val uuid = UUID.randomUUID().toString()
            val copied = File(booksDir, "$uuid.$extension")
            bookFile = copied

            copyToFile(uri, copied)
            // Con un TXT, el hash es el del texto original: reimportar el mismo
            // TXT se detecta como duplicado aunque el EPUB generado cambie.
            val fileHash = sha256(copied)

            if (bookDao.findByHash(fileHash) != null) {
                throw ImportException(
                    ImportErrorReason.DUPLICATE,
                    "Ya existe un libro con el mismo contenido.",
                )
            }

            // TXT: se convierte a un EPUB sencillo y se sigue como cualquier EPUB.
            val file = if (FileNames.isPlainText(extension, mimeType)) {
                val epub = File(booksDir, "$uuid.epub")
                convertTextToEpub(source = copied, target = epub, displayName = displayName)
                deleteQuietly(copied)
                bookFile = epub
                epub
            } else {
                copied
            }

            val openedAsset = readium.assetRetriever.retrieve(file).getOrElse { error ->
                val reason = if (error is AssetRetriever.RetrieveError.FormatNotSupported) {
                    ImportErrorReason.UNSUPPORTED_FORMAT
                } else {
                    ImportErrorReason.OPEN_FAILED
                }
                throw ImportException(reason, "No se pudo leer el archivo.", readiumError = error)
            }
            asset = openedAsset

            val format = when {
                openedAsset.format.mediaType.matches(MediaType.EPUB) -> BookFormat.EPUB
                openedAsset.format.mediaType.matches(MediaType.PDF) -> BookFormat.PDF
                // ZIP de imágenes (aunque no se llame .cbz). Una imagen suelta
                // también la abre Readium, pero no es un libro: se rechaza.
                openedAsset.format.conformsTo(Specification.InformalComic) -> BookFormat.CBZ
                else -> throw ImportException(
                    ImportErrorReason.UNSUPPORTED_FORMAT,
                    "El archivo no es un EPUB, un PDF, un CBZ ni un TXT.",
                )
            }

            val openedPublication = readium.publicationOpener
                .open(openedAsset, allowUserInteraction = false)
                .getOrElse { error ->
                    throw ImportException(
                        ImportErrorReason.OPEN_FAILED,
                        "No se pudo abrir la publicación.",
                        readiumError = error,
                    )
                }
            publication = openedPublication

            val metadata = openedPublication.metadata
            val title = metadata.title
                ?.trim()
                .orEmpty()
                .ifEmpty { FileNames.titleFromFileName(displayName) }
                .ifEmpty { appContext.getString(R.string.untitled_book) }

            val author = metadata.authors
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(", ")

            val coverPath = openedPublication.cover()?.let { bitmap ->
                val file = File(coversDir, "$uuid.jpg")
                coverFile = file
                saveJpeg(bitmap, file)
                file.absolutePath
            }

            val entity = BookEntity(
                title = title,
                author = author,
                format = format,
                filePath = file.absolutePath,
                coverPath = coverPath,
                fileHash = fileHash,
                dateAdded = System.currentTimeMillis(),
                lastLocatorJson = null,
                progress = 0f,
            )

            val newId = try {
                bookDao.insert(entity)
            } catch (e: SQLiteConstraintException) {
                // Carrera entre dos importaciones del mismo archivo: el índice
                // único de fileHash la detecta aunque hayamos comprobado antes.
                throw ImportException(
                    ImportErrorReason.DUPLICATE,
                    "Ya existe un libro con el mismo contenido.",
                    e,
                )
            } catch (e: Exception) {
                throw ImportException(
                    ImportErrorReason.SAVE_FAILED,
                    "No se pudo guardar el libro en la biblioteca.",
                    e,
                )
            }

            Result.success(
                Book(
                    id = newId,
                    title = title,
                    author = author,
                    format = format,
                    filePath = entity.filePath,
                    coverPath = entity.coverPath,
                    fileHash = entity.fileHash,
                    dateAdded = entity.dateAdded,
                    lastLocatorJson = entity.lastLocatorJson,
                    progress = entity.progress,
                ),
            )
        } catch (e: CancellationException) {
            deleteQuietly(bookFile)
            deleteQuietly(coverFile)
            throw e
        } catch (e: ImportException) {
            deleteQuietly(bookFile)
            deleteQuietly(coverFile)
            Result.failure(e)
        } catch (e: Exception) {
            deleteQuietly(bookFile)
            deleteQuietly(coverFile)
            Result.failure(
                ImportException(
                    ImportErrorReason.UNKNOWN,
                    "No se pudo importar el libro.",
                    e,
                ),
            )
        } finally {
            runCatching {
                if (publication != null) {
                    publication.close()
                } else {
                    asset?.close()
                }
            }
        }
    }

    /**
     * TXT → EPUB: codificación (`decodeText`), capítulos
     * (`splitTextBook`) y ZIP (`writeEpub`). El título es el nombre del archivo.
     */
    private fun convertTextToEpub(source: File, target: File, displayName: String?) {
        val text = decodeText(source.readBytes())
        val chapters = splitTextBook(text)
        if (chapters.isEmpty()) {
            throw ImportException(ImportErrorReason.OPEN_FAILED, "El archivo de texto está vacío.")
        }
        val anyTitle = chapters.any { it.title != null }
        val info = EpubBookInfo(
            title = FileNames.titleFromFileName(displayName)
                .ifEmpty { appContext.getString(R.string.untitled_book) },
            language = Locale.getDefault().language.ifEmpty { "und" },
            identifier = "urn:uuid:${UUID.randomUUID()}",
            modified = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .format(Date()),
            // Con capítulos detectados, lo anterior al primero es el "Inicio";
            // sin ellos, el texto se partió en trozos: "Parte N".
            fallbackTitle = { index ->
                if (anyTitle) {
                    appContext.getString(R.string.txt_start_title)
                } else {
                    appContext.getString(R.string.txt_part_title, index + 1)
                }
            },
        )
        try {
            FileOutputStream(target).use { output -> writeEpub(buildEpubEntries(info, chapters), output) }
        } catch (e: Exception) {
            deleteQuietly(target)
            throw e
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        return appContext.contentResolver
            .query(uri, projection, null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            }
    }

    private fun copyToFile(uri: Uri, destination: File) {
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw ImportException(
                ImportErrorReason.COPY_FAILED,
                "No se pudo abrir el archivo seleccionado.",
            )

        input.use { source ->
            FileOutputStream(destination).use { target ->
                source.copyTo(target)
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun saveJpeg(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { output ->
            val saved = bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)
            if (!saved) {
                throw ImportException(
                    ImportErrorReason.COVER_FAILED,
                    "No se pudo guardar la portada.",
                )
            }
        }
    }

    private fun deleteQuietly(file: File?) {
        if (file != null) {
            runCatching { file.delete() }
        }
    }
}
