package com.ereaderjf.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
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
    // Si el archivo no se puede leer, se usan los valores por defecto en vez
    // de dejar que la excepción tumbe la app desde applicationScope.
    private val safeData = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }

    val settings: StateFlow<ReaderSettings> = safeData
        .map { prefs -> prefs.toReaderSettings() }
        .stateIn(applicationScope, SharingStarted.Eagerly, ReaderSettings())

    /** Velocidad del avance automático (1..10), general para todos los libros. */
    val autoAdvanceSpeed: StateFlow<Int> = safeData
        .map { prefs -> prefs.toAutoAdvanceSpeed() }
        .distinctUntilChanged()
        .stateIn(applicationScope, SharingStarted.Eagerly, AutoAdvanceSpeed.DEFAULT)

    suspend fun setAutoAdvanceSpeed(level: Int) {
        dataStore.edit { it[ReaderPreferenceKeys.AUTO_ADVANCE_SPEED] = AutoAdvanceSpeed.normalize(level) }
    }

    suspend fun setTheme(theme: ReaderTheme) {
        dataStore.edit { it[ReaderPreferenceKeys.THEME] = theme.name }
    }

    /**
     * "Aplicar a todos los libros": los ajustes de un libro pasan a ser los
     * generales, en una sola edición (el navigator recibe un único cambio).
     * El tema no se toca. Es la única forma de cambiar los generales, aparte
     * del tema: cualquier otro cambio dentro de un libro es solo de ese libro.
     */
    suspend fun saveTextAndPage(settings: ReaderSettings) {
        dataStore.edit { it.putTextAndPage(settings) }
    }
}
