package com.ereaderjf.data.preferences

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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

    /** Lo que borra "Restablecer": Texto y Página. Tema y eje del PDF se quedan. */
    val EPUB_TEXT_AND_PAGE: List<Preferences.Key<*>> = listOf(
        FONT_SIZE,
        FONT_FAMILY,
        LINE_HEIGHT,
        PAGE_MARGINS,
        TEXT_ALIGN,
        READING_MODE,
    )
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
)
