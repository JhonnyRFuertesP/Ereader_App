package com.ereaderjf.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ereaderjf.data.preferences.ReaderPreferencesRepository
import com.ereaderjf.data.repository.BookRepository
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTheme
import com.ereaderjf.reader.ReaderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.readium.r2.shared.publication.Locator

/**
 * Estado del lector: título, ajustes de lectura, guardar la posición y cerrar
 * la publicación al salir.
 *
 * El libro lo pinta el navigator por su cuenta; aquí solo está lo que necesitan
 * los controles superpuestos (barra superior y panel de ajustes).
 */
class ReaderViewModel(
    private val bookId: Long,
    private val readerRepository: ReaderRepository,
    private val bookRepository: BookRepository,
    private val preferencesRepository: ReaderPreferencesRepository,
    private val applicationScope: CoroutineScope,
) : ViewModel() {

    val settings: StateFlow<ReaderSettings> = preferencesRepository.settings

    private val _bookTitle = MutableStateFlow<String?>(null)

    /** `null` mientras se carga (o si el libro ya no existe). */
    val bookTitle: StateFlow<String?> = _bookTitle.asStateFlow()

    private val _controlsVisible = MutableStateFlow(false)

    /** Barra superior visible. Vive aquí para sobrevivir a una rotación. */
    val controlsVisible: StateFlow<Boolean> = _controlsVisible.asStateFlow()

    fun toggleControls() {
        _controlsVisible.value = !_controlsVisible.value
    }

    init {
        viewModelScope.launch {
            _bookTitle.value = bookRepository.findById(bookId)?.title
        }
    }

    // Los ajustes se escriben en applicationScope: si el usuario cambia el tema
    // y sale enseguida, la escritura no debe cancelarse con el ViewModel.

    fun increaseFontSize() {
        val newSize = settings.value.increaseFontSize().fontSize
        applicationScope.launch { preferencesRepository.setFontSize(newSize) }
    }

    fun decreaseFontSize() {
        val newSize = settings.value.decreaseFontSize().fontSize
        applicationScope.launch { preferencesRepository.setFontSize(newSize) }
    }

    fun setTheme(theme: ReaderTheme) {
        applicationScope.launch { preferencesRepository.setTheme(theme) }
    }

    fun setPdfScrollAxis(axis: PdfScrollAxis) {
        applicationScope.launch { preferencesRepository.setPdfScrollAxis(axis) }
    }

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
            preferencesRepository: ReaderPreferencesRepository,
            applicationScope: CoroutineScope,
        ) = viewModelFactory {
            initializer {
                ReaderViewModel(
                    bookId = bookId,
                    readerRepository = readerRepository,
                    bookRepository = bookRepository,
                    preferencesRepository = preferencesRepository,
                    applicationScope = applicationScope,
                )
            }
        }
    }
}
