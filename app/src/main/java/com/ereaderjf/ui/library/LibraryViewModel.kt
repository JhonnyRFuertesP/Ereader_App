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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repository: BookRepository,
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

    companion object {
        fun factory(repository: BookRepository) = viewModelFactory {
            initializer { LibraryViewModel(repository) }
        }
    }
}
