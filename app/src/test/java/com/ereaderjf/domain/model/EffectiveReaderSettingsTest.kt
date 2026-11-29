package com.ereaderjf.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EffectiveReaderSettingsTest {

    private val general = ReaderSettings(
        fontSize = 1.25,
        theme = ReaderTheme.SEPIA,
        pdfScrollAxis = PdfScrollAxis.HORIZONTAL,
        fontFamily = ReaderFontFamily.SERIF,
        lineHeight = 1.8,
        pageMargins = PageMargins.WIDE,
        textAlign = ReaderTextAlign.JUSTIFY,
        readingMode = EpubReadingMode.SCROLL,
    )

    @Test
    fun `book without own settings uses the general ones`() {
        assertEquals(general, effectiveReaderSettings(general, book = null))
    }

    @Test
    fun `book with own settings uses its whole row`() {
        val book = ReaderSettings(
            fontSize = 0.875,
            pdfScrollAxis = PdfScrollAxis.VERTICAL,
            fontFamily = ReaderFontFamily.OPEN_DYSLEXIC,
            lineHeight = 1.2,
            pageMargins = PageMargins.NARROW,
            textAlign = ReaderTextAlign.START,
            readingMode = EpubReadingMode.PAGINATED,
        )
        assertEquals(book.copy(theme = ReaderTheme.SEPIA), effectiveReaderSettings(general, book))
    }

    /** Un "Original" del libro no hereda el valor del general. */
    @Test
    fun `original values in the book do not inherit from the general settings`() {
        val book = ReaderSettings(
            fontFamily = ReaderFontFamily.ORIGINAL,
            lineHeight = null,
            textAlign = ReaderTextAlign.ORIGINAL,
        )
        val effective = effectiveReaderSettings(general, book)
        assertEquals(ReaderFontFamily.ORIGINAL, effective.fontFamily)
        assertNull(effective.lineHeight)
        assertEquals(ReaderTextAlign.ORIGINAL, effective.textAlign)
        assertEquals(PageMargins.NORMAL, effective.pageMargins)
    }

    @Test
    fun `theme always comes from the general settings`() {
        val book = ReaderSettings(theme = ReaderTheme.DARK)
        assertEquals(ReaderTheme.SEPIA, effectiveReaderSettings(general, book).theme)
    }

    @Test
    fun `apply to all copies the book settings but keeps the general theme`() {
        val book = ReaderSettings(
            fontSize = 1.5,
            theme = ReaderTheme.DARK,
            fontFamily = ReaderFontFamily.SANS_SERIF,
            lineHeight = null,
        )
        assertEquals(book.copy(theme = ReaderTheme.SEPIA), generalAfterApplyToAll(general, book))
    }

    @Test
    fun `after apply to all the book and the general settings read the same`() {
        val book = ReaderSettings(fontSize = 1.5, pageMargins = PageMargins.EXTRA_WIDE)
        val newGeneral = generalAfterApplyToAll(general, book)
        assertEquals(
            effectiveReaderSettings(newGeneral, book),
            effectiveReaderSettings(newGeneral, book = null),
        )
    }

    @Test
    fun `book pdf theme switch wins over the general one`() {
        val book = ReaderSettings(pdfApplyTheme = false)
        assertEquals(false, effectiveReaderSettings(general.copy(pdfApplyTheme = true), book).pdfApplyTheme)
        assertEquals(true, effectiveReaderSettings(general.copy(pdfApplyTheme = true), null).pdfApplyTheme)
    }
}
