package com.ereaderjf.data.preferences

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.domain.model.ComicReadingDirection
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

    /** "Aplicar a todos": lo escrito se vuelve a leer igual, y el tema no cambia. */
    @Test
    fun `put text and page round trips and keeps the stored theme`() {
        val prefs = mutablePreferencesOf(ReaderPreferenceKeys.THEME to "DARK")
        val book = ReaderSettings(
            fontSize = 1.5,
            theme = ReaderTheme.SEPIA,
            pdfScrollAxis = PdfScrollAxis.HORIZONTAL,
            fontFamily = ReaderFontFamily.SERIF,
            lineHeight = 1.4,
            pageMargins = PageMargins.NARROW,
            textAlign = ReaderTextAlign.START,
            readingMode = EpubReadingMode.SCROLL,
        )

        prefs.putTextAndPage(book)

        assertEquals(book.copy(theme = ReaderTheme.DARK), prefs.toReaderSettings())
    }

    @Test
    fun `put text and page removes line height when it is original`() {
        val prefs = mutablePreferencesOf(ReaderPreferenceKeys.LINE_HEIGHT to 1.8)
        prefs.putTextAndPage(ReaderSettings(lineHeight = null))
        assertNull(prefs[ReaderPreferenceKeys.LINE_HEIGHT])
        assertNull(prefs.toReaderSettings().lineHeight)
    }

    @Test
    fun `existing key names are unchanged`() {
        // Si alguien renombra una clave, los ajustes guardados se perderían.
        assertEquals("epub_font_size", ReaderPreferenceKeys.FONT_SIZE.name)
        assertEquals("epub_theme", ReaderPreferenceKeys.THEME.name)
        assertEquals("pdf_scroll_axis", ReaderPreferenceKeys.PDF_SCROLL_AXIS.name)
    }

    // --- Tema en PDF (fase 7) ----------------------------------------------------

    @Test
    fun `pdf theme is on when the key is missing`() {
        assertEquals(true, emptyPreferences().toReaderSettings().pdfApplyTheme)
    }

    @Test
    fun `stored pdf theme off is read`() {
        assertEquals(
            false,
            preferencesOf(ReaderPreferenceKeys.PDF_APPLY_THEME to false).toReaderSettings().pdfApplyTheme,
        )
    }

    @Test
    fun `apply to all also copies the pdf theme switch`() {
        val prefs = mutablePreferencesOf()
        prefs.putTextAndPage(ReaderSettings(pdfApplyTheme = false))
        assertEquals(false, prefs[ReaderPreferenceKeys.PDF_APPLY_THEME])
    }

    // --- Dirección del cómic (fase 6) ---------------------------------------------

    @Test
    fun `comic direction is left to right when the key is missing`() {
        assertEquals(
            ComicReadingDirection.LEFT_TO_RIGHT,
            emptyPreferences().toReaderSettings().comicReadingDirection,
        )
    }

    @Test
    fun `apply to all also copies the comic direction`() {
        val prefs = mutablePreferencesOf()
        prefs.putTextAndPage(ReaderSettings(comicReadingDirection = ComicReadingDirection.RIGHT_TO_LEFT))
        assertEquals("RIGHT_TO_LEFT", prefs[ReaderPreferenceKeys.COMIC_READING_DIRECTION])
        assertEquals(ComicReadingDirection.RIGHT_TO_LEFT, prefs.toReaderSettings().comicReadingDirection)
    }

    @Test
    fun `comic direction key name never changes`() {
        assertEquals("comic_reading_direction", ReaderPreferenceKeys.COMIC_READING_DIRECTION.name)
    }

    // --- Velocidad del avance automático -----------------------------------------

    @Test
    fun `auto advance speed defaults when missing and is clamped`() {
        assertEquals(AutoAdvanceSpeed.DEFAULT, emptyPreferences().toAutoAdvanceSpeed())
        assertEquals(7, preferencesOf(ReaderPreferenceKeys.AUTO_ADVANCE_SPEED to 7).toAutoAdvanceSpeed())
        assertEquals(10, preferencesOf(ReaderPreferenceKeys.AUTO_ADVANCE_SPEED to 50).toAutoAdvanceSpeed())
        assertEquals(1, preferencesOf(ReaderPreferenceKeys.AUTO_ADVANCE_SPEED to 0).toAutoAdvanceSpeed())
    }

    @Test
    fun `apply to all does not touch the auto advance speed`() {
        val prefs = mutablePreferencesOf(ReaderPreferenceKeys.AUTO_ADVANCE_SPEED to 9)
        prefs.putTextAndPage(ReaderSettings())
        assertEquals(9, prefs[ReaderPreferenceKeys.AUTO_ADVANCE_SPEED])
    }
}
