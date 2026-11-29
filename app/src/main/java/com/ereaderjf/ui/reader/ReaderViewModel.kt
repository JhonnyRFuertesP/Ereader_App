package com.ereaderjf.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ereaderjf.data.repository.BookRepository
import com.ereaderjf.reader.ReaderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.Locator

/**
 * Estado del lector: guardar la posición y cerrar la publicación al salir.
 *
 * No expone `UiState` porque el navigator pinta el libro por su cuenta; aquí
 * solo hay lógica de ciclo de vida.
 */
class ReaderViewModel(
    private val bookId: Long,
    private val readerRepository: ReaderRepository,
    private val bookRepository: BookRepository,
    private val applicationScope: CoroutineScope,
) : ViewModel() {

    /**
     * Serializa el locator aquí (síncrono) y escribe con [applicationScope].
     *
     * El JSON se construye antes de lanzar la corrutina para que el guardado no
     * dependa de la publicación: `onCleared()` la cierra y ese cierre no puede
     * afectar a una escritura que solo necesita el texto del locator. Además,
     * `applicationScope` no se cancela al cerrar la Activity, así que el último
     * guardado no se pierde justo al salir del lector.
     */
    fun savePosition(locator: Locator) {
        val locatorJson = locator.toJSON().toString()
        val progress = (locator.locations.totalProgression ?: 0.0).toFloat()

        applicationScope.launch {
            bookRepository.saveReadingPosition(bookId, locatorJson, progress)
        }
    }

    override fun onCleared() {
        readerRepository.close(bookId)
    }

    companion object {
        fun factory(
            bookId: Long,
            readerRepository: ReaderRepository,
            bookRepository: BookRepository,
            applicationScope: CoroutineScope,
        ) = viewModelFactory {
            initializer {
                ReaderViewModel(
                    bookId = bookId,
                    readerRepository = readerRepository,
                    bookRepository = bookRepository,
                    applicationScope = applicationScope,
                )
            }
        }
    }
}
