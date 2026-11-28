package com.ereaderjf.ui.library

import androidx.annotation.StringRes
import com.ereaderjf.domain.model.Book

/**
 * Estado único de la pantalla de biblioteca.
 *
 * El error se guarda como recurso de texto para que el ViewModel no dependa de
 * un `Context` ni de textos literales.
 */
data class LibraryUiState(
    val books: List<Book> = emptyList(),
    val isImporting: Boolean = false,
    @param:StringRes val errorMessageRes: Int? = null,
)
