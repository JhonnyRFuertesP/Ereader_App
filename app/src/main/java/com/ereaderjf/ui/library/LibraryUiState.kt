package com.ereaderjf.ui.library

import androidx.annotation.StringRes
import com.ereaderjf.domain.model.Book
import com.ereaderjf.domain.model.LibrarySortOrder

/**
 * Estado único de la pantalla de biblioteca.
 *
 * El mensaje se guarda como recurso de texto para que el ViewModel no dependa
 * de un `Context` ni de textos literales. Sirve para errores y para avisos
 * como "Libro eliminado".
 *
 * [bookToOpen] es un evento de un solo uso: cuando la publicación ya está
 * abierta, la Activity lanza el lector y lo consume con [LibraryViewModel.consumeBookToOpen].
 *
 * [bookPendingDeletion] es el libro del diálogo de confirmación. Vive aquí (y
 * no en el composable) para que el diálogo siga abierto al girar la pantalla.
 */
data class LibraryUiState(
    /** Ya ordenados según [sortOrder]. */
    val books: List<Book> = emptyList(),
    /** `false` hasta la primera lectura de Room: evita ver el estado vacío un instante. */
    val isLoaded: Boolean = false,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.DEFAULT,
    val isImporting: Boolean = false,
    val isOpeningBook: Boolean = false,
    val bookToOpen: Long? = null,
    val bookPendingDeletion: Book? = null,
    @param:StringRes val messageRes: Int? = null,
)
