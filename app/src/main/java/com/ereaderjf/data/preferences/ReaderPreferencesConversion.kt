package com.ereaderjf.data.preferences

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.domain.model.ComicReadingDirection
import com.ereaderjf.domain.model.EpubReadingMode
import com.ereaderjf.domain.model.PageMargins
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTextAlign
import com.ereaderjf.domain.model.ReaderTheme

/**
 * Claves de DataStore de las preferencias de lectura.
 *
 * ⚠️ No renombrar ni borrar claves: ya hay valores guardados en los teléfonos.
 * Una clave nueva que falte en un teléfono toma su valor por defecto al leer.
 */
internal object ReaderPreferenceKeys {
    // Fase 4A
    val FONT_SIZE = doublePreferencesKey("epub_font_size")
    val THEME = stringPreferencesKey("epub_theme")
    val PDF_SCROLL_AXIS = stringPreferencesKey("pdf_scroll_axis")

    // Fase 4B
    val FONT_FAMILY = stringPreferencesKey("epub_font_family")
    /** Ausente = "Original" (interlineado del libro). */
    val LINE_HEIGHT = doublePreferencesKey("epub_line_height")
    val PAGE_MARGINS = stringPreferencesKey("epub_page_margins")
    val TEXT_ALIGN = stringPreferencesKey("epub_text_align")
    val READING_MODE = stringPreferencesKey("epub_reading_mode")

    // Fase 7
    /** Ausente = activado (el tema también se aplica a los PDF). */
    val PDF_APPLY_THEME = booleanPreferencesKey("pdf_apply_theme")

    /**
     * Velocidad del avance automático (1..10). Siempre general, nunca por
     * libro, y fuera de [ReaderSettings]: "Aplicar a todos" no la toca.
     */
    val AUTO_ADVANCE_SPEED = intPreferencesKey("auto_advance_speed")

    // Fase 6
    /** Ausente = de izquierda a derecha. */
    val COMIC_READING_DIRECTION = stringPreferencesKey("comic_reading_direction")
}

/** Velocidad guardada → nivel válido; ausente = la de por defecto. */
internal fun Preferences.toAutoAdvanceSpeed(): Int =
    AutoAdvanceSpeed.normalize(this[ReaderPreferenceKeys.AUTO_ADVANCE_SPEED] ?: AutoAdvanceSpeed.DEFAULT)

/**
 * "Aplicar a todos los libros": escribe en los generales todos los ajustes
 * menos el tema (Texto, Página, ajustes de PDF y dirección del cómic). Interlineado "Original" borra
 * su clave. Pura para poder testearla sin DataStore real.
 */
internal fun MutablePreferences.putTextAndPage(settings: ReaderSettings) {
    this[ReaderPreferenceKeys.FONT_SIZE] = ReaderSettings.normalizeFontSize(settings.fontSize)
    this[ReaderPreferenceKeys.FONT_FAMILY] = settings.fontFamily.name
    val lineHeight = ReaderSettings.normalizeLineHeight(settings.lineHeight)
    if (lineHeight == null) {
        remove(ReaderPreferenceKeys.LINE_HEIGHT)
    } else {
        this[ReaderPreferenceKeys.LINE_HEIGHT] = lineHeight
    }
    this[ReaderPreferenceKeys.PAGE_MARGINS] = settings.pageMargins.name
    this[ReaderPreferenceKeys.TEXT_ALIGN] = settings.textAlign.name
    this[ReaderPreferenceKeys.READING_MODE] = settings.readingMode.name
    this[ReaderPreferenceKeys.PDF_SCROLL_AXIS] = settings.pdfScrollAxis.name
    this[ReaderPreferenceKeys.PDF_APPLY_THEME] = settings.pdfApplyTheme
    this[ReaderPreferenceKeys.COMIC_READING_DIRECTION] = settings.comicReadingDirection.name
}

/**
 * Lo guardado → [ReaderSettings]. Cada clave ausente o con un valor que no se
 * reconoce toma su valor por defecto, y los números se normalizan.
 *
 * Es una función pura (DataStore `Preferences` es Kotlin normal), así que se
 * prueba en la JVM sin teléfono.
 */
internal fun Preferences.toReaderSettings(): ReaderSettings = ReaderSettings(
    fontSize = ReaderSettings.normalizeFontSize(
        this[ReaderPreferenceKeys.FONT_SIZE] ?: ReaderSettings.DEFAULT_FONT_SIZE,
    ),
    theme = ReaderTheme.fromName(this[ReaderPreferenceKeys.THEME]),
    pdfScrollAxis = PdfScrollAxis.fromName(this[ReaderPreferenceKeys.PDF_SCROLL_AXIS]),
    fontFamily = ReaderFontFamily.fromName(this[ReaderPreferenceKeys.FONT_FAMILY]),
    lineHeight = ReaderSettings.normalizeLineHeight(this[ReaderPreferenceKeys.LINE_HEIGHT]),
    pageMargins = PageMargins.fromName(this[ReaderPreferenceKeys.PAGE_MARGINS]),
    textAlign = ReaderTextAlign.fromName(this[ReaderPreferenceKeys.TEXT_ALIGN]),
    readingMode = EpubReadingMode.fromName(this[ReaderPreferenceKeys.READING_MODE]),
    pdfApplyTheme = this[ReaderPreferenceKeys.PDF_APPLY_THEME] ?: true,
    comicReadingDirection = ComicReadingDirection.fromName(this[ReaderPreferenceKeys.COMIC_READING_DIRECTION]),
)
