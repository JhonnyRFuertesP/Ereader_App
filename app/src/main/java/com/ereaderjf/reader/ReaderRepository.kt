package com.ereaderjf.reader

import com.ereaderjf.data.local.BookDao
import com.ereaderjf.domain.model.BookFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.Error as ReadiumError
import org.readium.r2.shared.util.getOrElse
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Publicación abierta y lista para mostrar en el lector.
 *
 * [initialLocator] se decodifica al abrir porque la Activity necesita la
 * posición inicial antes de `super.onCreate()` (ahí se fija el
 * `FragmentFactory`), y no puede consultar Room en ese momento.
 */
class OpenedBook(
    val publication: Publication,
    val format: BookFormat,
    val initialLocator: Locator?,
)

/**
 * Motivos de fallo al abrir un libro. La UI los traduce a `strings.xml`.
 */
enum class ReaderErrorReason {
    BOOK_NOT_FOUND,
    FILE_NOT_FOUND,
    OPEN_FAILED,
    UNKNOWN,
}

/**
 * `readiumError` se guarda aparte porque los errores de Readium no heredan de
 * [Throwable]; así no perdemos el detalle técnico al depurar.
 */
class ReaderException(
    val reason: ReaderErrorReason,
    message: String,
    cause: Throwable? = null,
    val readiumError: ReadiumError? = null,
) : Exception(message, cause)

/**
 * Mantiene abiertas las publicaciones que está leyendo el usuario.
 *
 * Se abre antes de lanzar `ReaderActivity` (que solo recibe el `bookId`) y se
 * cierra cuando el lector termina, para no dejar el EPUB/PDF abierto en disco.
 *
 * El mapa es un [ConcurrentHashMap] porque la Activity lo lee en el hilo
 * principal (antes de `super.onCreate()`) mientras `open()` lo escribe desde
 * IO. El [Mutex] serializa las aperturas para que dos toques seguidos en el
 * mismo libro no abran dos publicaciones.
 */
class ReaderRepository(
    private val readium: ReadiumServices,
    private val bookDao: BookDao,
) {

    private val opened = ConcurrentHashMap<Long, OpenedBook>()
    private val openMutex = Mutex()

    /**
     * Abre la publicación del libro o reutiliza la que ya estuviera abierta.
     */
    suspend fun open(bookId: Long): Result<Unit> {
        openMutex.withLock {
            if (opened.containsKey(bookId)) return Result.success(Unit)

            return withContext(Dispatchers.IO) {
                try {
                    opened[bookId] = openBook(bookId)
                    Result.success(Unit)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ReaderException) {
                    Result.failure(e)
                } catch (e: Exception) {
                    Result.failure(
                        ReaderException(
                            ReaderErrorReason.UNKNOWN,
                            "No se pudo abrir el libro.",
                            e,
                        ),
                    )
                }
            }
        }
    }

    fun get(bookId: Long): OpenedBook? = opened[bookId]

    fun close(bookId: Long) {
        opened.remove(bookId)?.publication?.close()
    }

    private suspend fun openBook(bookId: Long): OpenedBook {
        val book = bookDao.findById(bookId)
            ?: throw ReaderException(
                ReaderErrorReason.BOOK_NOT_FOUND,
                "El libro no está en la biblioteca.",
            )

        val file = File(book.filePath)
        if (!file.isFile) {
            throw ReaderException(
                ReaderErrorReason.FILE_NOT_FOUND,
                "No se encuentra el archivo del libro.",
            )
        }

        val asset = readium.assetRetriever.retrieve(file).getOrElse { error ->
            throw ReaderException(
                ReaderErrorReason.OPEN_FAILED,
                "No se pudo leer el archivo.",
                readiumError = error,
            )
        }

        val publication = try {
            readium.publicationOpener
                .open(asset, allowUserInteraction = false)
                .getOrElse { error ->
                    throw ReaderException(
                        ReaderErrorReason.OPEN_FAILED,
                        "No se pudo abrir la publicación.",
                        readiumError = error,
                    )
                }
        } catch (e: Exception) {
            // Si la publicación no llegó a abrirse, el asset sigue siendo
            // nuestro y hay que soltarlo para no filtrar el archivo.
            asset.close()
            throw e
        }

        val initialLocator = decodeOrNull(book.lastLocatorJson) { json ->
            Locator.fromJSON(JSONObject(json))
        }

        return OpenedBook(
            publication = publication,
            format = book.format,
            initialLocator = initialLocator,
        )
    }
}
