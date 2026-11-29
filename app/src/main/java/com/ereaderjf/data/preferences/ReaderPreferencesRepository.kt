package com.ereaderjf.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

/**
 * El DataStore se declara a nivel de archivo con el delegado: así hay una sola
 * instancia por proceso (DataStore falla si se crean dos sobre el mismo archivo).
 */
private val Context.readerPreferencesStore: DataStore<Preferences> by preferencesDataStore(
    name = "reader_preferences",
)

/**
 * Preferencias de lectura guardadas con DataStore.
 *
 * Se guardan solo nuestros tres valores (no el JSON de preferencias de
 * Readium): así el formato no depende de la versión de Readium y cualquier
 * valor raro se corrige al leerlo con la normalización de [ReaderSettings].
 */
class ReaderPreferencesRepository(
    context: Context,
    applicationScope: CoroutineScope,
) {

    private val dataStore = context.applicationContext.readerPreferencesStore

    /**
     * `Eagerly` empieza a leer al crear el repositorio, de modo que cuando el
     * usuario abra un libro `settings.value` ya suele tener lo guardado y se
     * puede usar como preferencias iniciales del navigator.
     */
    val settings: StateFlow<ReaderSettings> = dataStore.data
        // Si el archivo no se puede leer, se usan los valores por defecto en
        // vez de dejar que la excepción tumbe la app desde applicationScope.
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs -> prefs.toReaderSettings() }
        .stateIn(applicationScope, SharingStarted.Eagerly, ReaderSettings())

    suspend fun setFontSize(fontSize: Double) {
        dataStore.edit { it[KEY_FONT_SIZE] = ReaderSettings.normalizeFontSize(fontSize) }
    }

    suspend fun setTheme(theme: ReaderTheme) {
        dataStore.edit { it[KEY_THEME] = theme.name }
    }

    suspend fun setPdfScrollAxis(axis: PdfScrollAxis) {
        dataStore.edit { it[KEY_PDF_SCROLL_AXIS] = axis.name }
    }

    private fun Preferences.toReaderSettings() = ReaderSettings(
        fontSize = ReaderSettings.normalizeFontSize(
            this[KEY_FONT_SIZE] ?: ReaderSettings.DEFAULT_FONT_SIZE,
        ),
        theme = ReaderTheme.fromName(this[KEY_THEME]),
        pdfScrollAxis = PdfScrollAxis.fromName(this[KEY_PDF_SCROLL_AXIS]),
    )

    private companion object {
        val KEY_FONT_SIZE = doublePreferencesKey("epub_font_size")
        val KEY_THEME = stringPreferencesKey("epub_theme")
        val KEY_PDF_SCROLL_AXIS = stringPreferencesKey("pdf_scroll_axis")
    }
}
