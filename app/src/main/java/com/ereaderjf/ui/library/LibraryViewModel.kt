package com.ereaderjf.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ereaderjf.R
import com.ereaderjf.data.preferences.LibraryPreferencesRepository
import com.ereaderjf.data.repository.BookRepository
import com.ereaderjf.domain.model.Book
import com.ereaderjf.domain.model.LibrarySortOrder
import com.ereaderjf.domain.model.sortedFor
import com.ereaderjf.reader.ImportErrorReason
import com.ereaderjf.reader.ImportException
import com.ereaderjf.reader.ReaderErrorReason
import com.ereaderjf.reader.ReaderException
import com.ereaderjf.reader.ReaderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repository: BookRepository,
    private val readerRepository: ReaderRepository,
    private val libraryPreferences: LibraryPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        // Room emite una lista nueva cada vez que cambia la tabla (importar,
        // borrar, abrir un libro), y DataStore cada vez que cambia el orden:
        // `combine` reordena en cualquiera de los dos casos. La ordenación va a
        // Dispatchers.Default para no hacerla en el hilo principal.
        viewModelScope.launch {
            combine(repository.books, libraryPreferences.sortOrder) { books, order ->
                books.sortedFor(order) to order
            }
                .flowOn(Dispatchers.Default)
                .collect { (books, order) ->
                    _uiState.update {
                        it.copy(books = books, sortOrder = order, isLoaded = true)
                    }
                }
        }
    }

    fun setSortOrder(order: LibrarySortOrder) {
        viewModelScope.launch { libraryPreferences.setSortOrder(order) }
    }

    fun importBook(uri: Uri) {
        if (_uiState.value.isImporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, messageRes = null) }

            val result = repository.importBook(uri)

            val errorRes = result.exceptionOrNull()?.let { exception ->
                (exception as? ImportException)?.reason?.toMessageRes()
                    ?: R.string.import_error_unknown
            }

            _uiState.update {
                it.copy(isImporting = false, messageRes = errorRes)
            }
        }
    }

    /**
     * Abre la publicación antes de lanzar el lector.
     *
     * Así el lector recibe solo el `bookId` y puede montar su navigator al
     * instante; si el libro no se puede abrir, el error se ve aquí y no se
     * llega a abrir una pantalla rota.
     */
    fun openBook(bookId: Long) {
        if (_uiState.value.isOpeningBook) return

        viewModelScope.launch {
            _uiState.update { it.copy(isOpeningBook = true, messageRes = null) }

            val result = readerRepository.open(bookId)
            if (result.isSuccess) {
                // Antes de navegar: al volver del lector el libro ya sale el
                // primero en "Leídos recientemente".
                repository.markOpened(bookId)
            }

            val errorRes = result.exceptionOrNull()?.let { exception ->
                (exception as? ReaderException)?.reason?.toMessageRes()
                    ?: R.string.reader_error_unknown
            }

            _uiState.update {
                it.copy(
                    isOpeningBook = false,
                    bookToOpen = if (result.isSuccess) bookId else null,
                    messageRes = errorRes,
                )
            }
        }
    }

    /** Pulsación larga: pide confirmación (nunca se borra directamente). */
    fun requestDelete(book: Book) {
        _uiState.update { it.copy(bookPendingDeletion = book) }
    }

    fun cancelDelete() {
        _uiState.update { it.copy(bookPendingDeletion = null) }
    }

    /**
     * Borra el libro confirmado. Si su publicación sigue abierta en
     * [ReaderRepository], se cierra antes para no borrar un archivo en uso.
     */
    fun confirmDelete() {
        val book = _uiState.value.bookPendingDeletion ?: return
        _uiState.update { it.copy(bookPendingDeletion = null) }

        viewModelScope.launch {
            readerRepository.close(book.id)

            val messageRes = try {
                repository.deleteBook(book.id)
                R.string.book_deleted
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                R.string.delete_error
            }
            _uiState.update { it.copy(messageRes = messageRes) }
        }
    }

    /** La Activity ya lanzó el lector; se limpia el evento para no repetirlo. */
    fun consumeBookToOpen() {
        _uiState.update { it.copy(bookToOpen = null) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }

    private fun ImportErrorReason.toMessageRes(): Int = when (this) {
        ImportErrorReason.DUPLICATE -> R.string.import_error_duplicate
        ImportErrorReason.UNSUPPORTED_FORMAT -> R.string.import_error_unsupported_format
        ImportErrorReason.COPY_FAILED -> R.string.import_error_copy
        ImportErrorReason.OPEN_FAILED -> R.string.import_error_open
        ImportErrorReason.COVER_FAILED -> R.string.import_error_cover
        ImportErrorReason.SAVE_FAILED -> R.string.import_error_save
        ImportErrorReason.UNKNOWN -> R.string.import_error_unknown
    }

    private fun ReaderErrorReason.toMessageRes(): Int = when (this) {
        ReaderErrorReason.BOOK_NOT_FOUND -> R.string.reader_error_book_not_found
        ReaderErrorReason.FILE_NOT_FOUND -> R.string.reader_error_file_not_found
        ReaderErrorReason.OPEN_FAILED -> R.string.reader_error_open
        ReaderErrorReason.UNKNOWN -> R.string.reader_error_unknown
    }

    companion object {
        fun factory(
            repository: BookRepository,
            readerRepository: ReaderRepository,
            libraryPreferences: LibraryPreferencesRepository,
        ) = viewModelFactory {
            initializer { LibraryViewModel(repository, readerRepository, libraryPreferences) }
        }
    }
}
