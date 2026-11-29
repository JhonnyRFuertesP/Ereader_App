package com.ereaderjf.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ereaderjf.domain.model.LibrarySortOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

/**
 * Archivo propio (no el de preferencias de lectura): DataStore exige una sola
 * instancia por archivo, y así cada repositorio es dueño del suyo.
 */
private val Context.libraryPreferencesStore: DataStore<Preferences> by preferencesDataStore(
    name = "library_preferences",
)

/**
 * Preferencias de la biblioteca guardadas con DataStore (por ahora, el orden).
 */
class LibraryPreferencesRepository(
    context: Context,
    applicationScope: CoroutineScope,
) {

    private val dataStore = context.applicationContext.libraryPreferencesStore

    /** `Eagerly`: al abrir la biblioteca el orden guardado suele estar ya cargado. */
    val sortOrder: StateFlow<LibrarySortOrder> = dataStore.data
        // Si el archivo no se puede leer, orden por defecto en vez de tumbar la app.
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs -> LibrarySortOrder.fromName(prefs[KEY_SORT_ORDER]) }
        .stateIn(applicationScope, SharingStarted.Eagerly, LibrarySortOrder.DEFAULT)

    suspend fun setSortOrder(order: LibrarySortOrder) {
        dataStore.edit { it[KEY_SORT_ORDER] = order.name }
    }

    private companion object {
        val KEY_SORT_ORDER = stringPreferencesKey("library_sort_order")
    }
}
