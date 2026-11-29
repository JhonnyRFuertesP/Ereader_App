package com.ereaderjf.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.ereaderjf.domain.model.EpubReadingMode
import com.ereaderjf.domain.model.PageMargins
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTextAlign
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
 * Se guardan solo nuestros valores (no el JSON de preferencias de Readium):
 * así el formato no depende de la versión de Readium y cualquier valor raro
 * se corrige al leerlo con la normalización de [ReaderSettings]. Las claves y
 * la conversión están en `ReaderPreferencesConversion.kt`.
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
        dataStore.edit { it[ReaderPreferenceKeys.FONT_SIZE] = ReaderSettings.normalizeFontSize(fontSize) }
    }

    suspend fun setTheme(theme: ReaderTheme) {
        dataStore.edit { it[ReaderPreferenceKeys.THEME] = theme.name }
    }

    suspend fun setPdfScrollAxis(axis: PdfScrollAxis) {
        dataStore.edit { it[ReaderPreferenceKeys.PDF_SCROLL_AXIS] = axis.name }
    }

    suspend fun setFontFamily(fontFamily: ReaderFontFamily) {
        dataStore.edit { it[ReaderPreferenceKeys.FONT_FAMILY] = fontFamily.name }
    }

    /** `null` ("Original") borra la clave en vez de guardar un valor especial. */
    suspend fun setLineHeight(lineHeight: Double?) {
        val normalized = ReaderSettings.normalizeLineHeight(lineHeight)
        dataStore.edit { prefs ->
            if (normalized == null) {
                prefs.remove(ReaderPreferenceKeys.LINE_HEIGHT)
            } else {
                prefs[ReaderPreferenceKeys.LINE_HEIGHT] = normalized
            }
        }
    }

    suspend fun setPageMargins(margins: PageMargins) {
        dataStore.edit { it[ReaderPreferenceKeys.PAGE_MARGINS] = margins.name }
    }

    suspend fun setTextAlign(textAlign: ReaderTextAlign) {
        dataStore.edit { it[ReaderPreferenceKeys.TEXT_ALIGN] = textAlign.name }
    }

    suspend fun setReadingMode(mode: EpubReadingMode) {
        dataStore.edit { it[ReaderPreferenceKeys.READING_MODE] = mode.name }
    }

    /**
     * "Restablecer": borra las claves de Texto y Página en una sola edición
     * (atómica), así el navigator recibe un único cambio y no seis seguidos.
     * Al faltar, cada una vuelve a su valor por defecto.
     */
    suspend fun resetEpubTextAndPage() {
        dataStore.edit { prefs ->
            ReaderPreferenceKeys.EPUB_TEXT_AND_PAGE.forEach { prefs.remove(it) }
        }
    }
}
