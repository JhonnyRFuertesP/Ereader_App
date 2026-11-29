package com.ereaderjf.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ereaderjf.R
import com.ereaderjf.data.repository.BookRepository
import com.ereaderjf.reader.ImportErrorReason
import com.ereaderjf.reader.ImportException
import com.ereaderjf.reader.ReaderErrorReason
import com.ereaderjf.reader.ReaderException
import com.ereaderjf.reader.ReaderRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repository: BookRepository,
    private val readerRepository: ReaderRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        // Room emite una lista nueva cada vez que se inserta un libro, así que
        // no hace falta recargar la biblioteca a mano tras importar.
        viewModelScope.launch {
            repository.books.collect { books ->
                _uiState.update { it.copy(books = books) }
            }
        }
    }

    fun importBook(uri: Uri) {
        if (_uiState.value.isImporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessageRes = null) }

            val result = repository.importBook(uri)

            val errorRes = result.exceptionOrNull()?.let { exception ->
                (exception as? ImportException)?.reason?.toMessageRes()
                    ?: R.string.import_error_unknown
            }

            _uiState.update {
                it.copy(isImporting = false, errorMessageRes = errorRes)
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
            _uiState.update { it.copy(isOpeningBook = true, errorMessageRes = null) }

            val result = readerRepository.open(bookId)

            val errorRes = result.exceptionOrNull()?.let { exception ->
                (exception as? ReaderException)?.reason?.toMessageRes()
                    ?: R.string.reader_error_unknown
            }

            _uiState.update {
                it.copy(
                    isOpeningBook = false,
                    bookToOpen = if (result.isSuccess) bookId else null,
                    errorMessageRes = errorRes,
                )
            }
        }
    }

    /** La Activity ya lanzó el lector; se limpia el evento para no repetirlo. */
    fun consumeBookToOpen() {
        _uiState.update { it.copy(bookToOpen = null) }
    }

    fun consumeError() {
        _uiState.update { it.copy(errorMessageRes = null) }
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
        ) = viewModelFactory {
            initializer { LibraryViewModel(repository, readerRepository) }
        }
    }
}
