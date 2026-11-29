package com.ereaderjf.data.preferences

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import com.ereaderjf.domain.model.EpubReadingMode
import com.ereaderjf.domain.model.PageMargins
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTextAlign
import com.ereaderjf.domain.model.ReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderPreferencesConversionTest {

    @Test
    fun `empty store gives all defaults`() {
        assertEquals(ReaderSettings(), emptyPreferences().toReaderSettings())
    }

    /**
     * El caso real del teléfono: solo existen las claves de la fase 4A. Se
     * conservan y lo nuevo queda en "Original" / por defecto.
     */
    @Test
    fun `phase 4A values are kept and new keys take defaults`() {
        val stored = preferencesOf(
            ReaderPreferenceKeys.FONT_SIZE to 1.25,
            ReaderPreferenceKeys.THEME to "SEPIA",
            ReaderPreferenceKeys.PDF_SCROLL_AXIS to "HORIZONTAL",
        )
        assertEquals(
            ReaderSettings(
                fontSize = 1.25,
                theme = ReaderTheme.SEPIA,
                pdfScrollAxis = PdfScrollAxis.HORIZONTAL,
                fontFamily = ReaderFontFamily.ORIGINAL,
                lineHeight = null,
                pageMargins = PageMargins.NORMAL,
                textAlign = ReaderTextAlign.ORIGINAL,
                readingMode = EpubReadingMode.PAGINATED,
            ),
            stored.toReaderSettings(),
        )
    }

    @Test
    fun `all keys are read`() {
        val stored = preferencesOf(
            ReaderPreferenceKeys.FONT_SIZE to 0.875,
            ReaderPreferenceKeys.THEME to "DARK",
            ReaderPreferenceKeys.PDF_SCROLL_AXIS to "VERTICAL",
            ReaderPreferenceKeys.FONT_FAMILY to "OPEN_DYSLEXIC",
            ReaderPreferenceKeys.LINE_HEIGHT to 1.8,
            ReaderPreferenceKeys.PAGE_MARGINS to "WIDE",
            ReaderPreferenceKeys.TEXT_ALIGN to "JUSTIFY",
            ReaderPreferenceKeys.READING_MODE to "SCROLL",
        )
        assertEquals(
            ReaderSettings(
                fontSize = 0.875,
                theme = ReaderTheme.DARK,
                pdfScrollAxis = PdfScrollAxis.VERTICAL,
                fontFamily = ReaderFontFamily.OPEN_DYSLEXIC,
                lineHeight = 1.8,
                pageMargins = PageMargins.WIDE,
                textAlign = ReaderTextAlign.JUSTIFY,
                readingMode = EpubReadingMode.SCROLL,
            ),
            stored.toReaderSettings(),
        )
    }

    @Test
    fun `unknown names fall back to defaults`() {
        val stored = preferencesOf(
            ReaderPreferenceKeys.FONT_FAMILY to "Comic Sans",
            ReaderPreferenceKeys.PAGE_MARGINS to "HUGE",
            ReaderPreferenceKeys.TEXT_ALIGN to "CENTER",
            ReaderPreferenceKeys.READING_MODE to "",
        )
        val settings = stored.toReaderSettings()
        assertEquals(ReaderFontFamily.ORIGINAL, settings.fontFamily)
        assertEquals(PageMargins.NORMAL, settings.pageMargins)
        assertEquals(ReaderTextAlign.ORIGINAL, settings.textAlign)
        assertEquals(EpubReadingMode.PAGINATED, settings.readingMode)
    }

    @Test
    fun `stored numbers are normalized`() {
        val settings = preferencesOf(
            ReaderPreferenceKeys.FONT_SIZE to 9.0,
            ReaderPreferenceKeys.LINE_HEIGHT to 1.26,
        ).toReaderSettings()
        assertEquals(ReaderSettings.MAX_FONT_SIZE, settings.fontSize, 0.0)
        assertEquals(1.3, settings.lineHeight)
    }

    @Test
    fun `non finite line height is read as original`() {
        assertNull(preferencesOf(ReaderPreferenceKeys.LINE_HEIGHT to Double.NaN).toReaderSettings().lineHeight)
    }

    /** Misma lógica que `resetEpubTextAndPage()`, aplicada sin DataStore real. */
    @Test
    fun `removing reset keys keeps theme and pdf axis`() {
        val prefs = mutablePreferencesOf(
            ReaderPreferenceKeys.FONT_SIZE to 1.5,
            ReaderPreferenceKeys.THEME to "SEPIA",
            ReaderPreferenceKeys.PDF_SCROLL_AXIS to "HORIZONTAL",
            ReaderPreferenceKeys.FONT_FAMILY to "SERIF",
            ReaderPreferenceKeys.LINE_HEIGHT to 1.4,
            ReaderPreferenceKeys.PAGE_MARGINS to "NARROW",
            ReaderPreferenceKeys.TEXT_ALIGN to "START",
            ReaderPreferenceKeys.READING_MODE to "SCROLL",
        )
        ReaderPreferenceKeys.EPUB_TEXT_AND_PAGE.forEach { prefs.remove(it) }

        assertEquals(
            ReaderSettings(theme = ReaderTheme.SEPIA, pdfScrollAxis = PdfScrollAxis.HORIZONTAL),
            prefs.toReaderSettings(),
        )
    }

    @Test
    fun `existing key names are unchanged`() {
        // Si alguien renombra una clave, los ajustes guardados se perderían.
        assertEquals("epub_font_size", ReaderPreferenceKeys.FONT_SIZE.name)
        assertEquals("epub_theme", ReaderPreferenceKeys.THEME.name)
        assertEquals("pdf_scroll_axis", ReaderPreferenceKeys.PDF_SCROLL_AXIS.name)
    }
}
