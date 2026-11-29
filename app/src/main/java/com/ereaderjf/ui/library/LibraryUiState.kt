package com.ereaderjf.ui.library

import androidx.annotation.StringRes
import com.ereaderjf.domain.model.Book

/**
 * Estado único de la pantalla de biblioteca.
 *
 * El error se guarda como recurso de texto para que el ViewModel no dependa de
 * un `Context` ni de textos literales.
 *
 * [bookToOpen] es un evento de un solo uso: cuando la publicación ya está
 * abierta, la Activity lanza el lector y lo consume con [LibraryViewModel.consumeBookToOpen].
 */
data class LibraryUiState(
    val books: List<Book> = emptyList(),
    val isImporting: Boolean = false,
    val isOpeningBook: Boolean = false,
    val bookToOpen: Long? = null,
    @param:StringRes val errorMessageRes: Int? = null,
)
