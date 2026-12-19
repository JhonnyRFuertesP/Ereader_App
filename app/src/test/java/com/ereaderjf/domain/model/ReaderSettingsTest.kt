package com.ereaderjf.domain.model

import com.ereaderjf.domain.model.ReaderSettings.Companion.DEFAULT_FONT_SIZE
import com.ereaderjf.domain.model.ReaderSettings.Companion.MAX_FONT_SIZE
import com.ereaderjf.domain.model.ReaderSettings.Companion.MIN_FONT_SIZE
import com.ereaderjf.domain.model.ReaderSettings.Companion.normalizeFontSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSettingsTest {

    @Test
    fun `defaults are 100 percent, light theme and vertical PDF`() {
        val settings = ReaderSettings()
        assertEquals(1.0, settings.fontSize, 0.0)
        assertEquals(ReaderTheme.LIGHT, settings.theme)
        assertEquals(PdfScrollAxis.VERTICAL, settings.pdfScrollAxis)
        assertEquals(100, settings.fontSizePercent)
    }

    @Test
    fun `normalize keeps values inside the limits`() {
        assertEquals(MIN_FONT_SIZE, normalizeFontSize(0.1), 0.0)
        assertEquals(MIN_FONT_SIZE, normalizeFontSize(-5.0), 0.0)
        assertEquals(MAX_FONT_SIZE, normalizeFontSize(3.0), 0.0)
        assertEquals(MIN_FONT_SIZE, normalizeFontSize(0.75), 0.0)
        assertEquals(MAX_FONT_SIZE, normalizeFontSize(2.0), 0.0)
    }

    @Test
    fun `normalize rounds to the nearest step`() {
        assertEquals(1.0, normalizeFontSize(1.05), 0.0)
        assertEquals(1.125, normalizeFontSize(1.1), 0.0)
        assertEquals(1.25, normalizeFontSize(1.2), 0.0)
        // Exactamente a mitad de paso redondea hacia arriba.
        assertEquals(1.125, normalizeFontSize(1.0625), 0.0)
    }

    @Test
    fun `normalize maps non finite values to default`() {
        assertEquals(DEFAULT_FONT_SIZE, normalizeFontSize(Double.NaN), 0.0)
        assertEquals(DEFAULT_FONT_SIZE, normalizeFontSize(Double.POSITIVE_INFINITY), 0.0)
        assertEquals(DEFAULT_FONT_SIZE, normalizeFontSize(Double.NEGATIVE_INFINITY), 0.0)
    }

    @Test
    fun `increase and decrease move one step`() {
        val settings = ReaderSettings()
        assertEquals(1.125, settings.increaseFontSize().fontSize, 0.0)
        assertEquals(0.875, settings.decreaseFontSize().fontSize, 0.0)
    }

    @Test
    fun `increase at maximum stays at maximum`() {
        val settings = ReaderSettings(fontSize = MAX_FONT_SIZE)
        assertFalse(settings.canIncreaseFontSize)
        assertTrue(settings.canDecreaseFontSize)
        assertEquals(MAX_FONT_SIZE, settings.increaseFontSize().fontSize, 0.0)
    }

    @Test
    fun `decrease at minimum stays at minimum`() {
        val settings = ReaderSettings(fontSize = MIN_FONT_SIZE)
        assertFalse(settings.canDecreaseFontSize)
        assertTrue(settings.canIncreaseFontSize)
        assertEquals(MIN_FONT_SIZE, settings.decreaseFontSize().fontSize, 0.0)
    }

    @Test
    fun `walking up from minimum reaches maximum exactly`() {
        var settings = ReaderSettings(fontSize = MIN_FONT_SIZE)
        repeat(20) { settings = settings.increaseFontSize() }
        assertEquals(MAX_FONT_SIZE, settings.fontSize, 0.0)
    }

    @Test
    fun `font size percent is rounded`() {
        assertEquals(75, ReaderSettings(fontSize = 0.75).fontSizePercent)
        assertEquals(113, ReaderSettings(fontSize = 1.125).fontSizePercent)
        assertEquals(200, ReaderSettings(fontSize = 2.0).fontSizePercent)
    }

    @Test
    fun `unknown enum names fall back to defaults`() {
        assertEquals(ReaderTheme.SEPIA, ReaderTheme.fromName("SEPIA"))
        assertEquals(ReaderTheme.LIGHT, ReaderTheme.fromName("sepia"))
        assertEquals(ReaderTheme.LIGHT, ReaderTheme.fromName("PURPLE"))
        assertEquals(ReaderTheme.LIGHT, ReaderTheme.fromName(null))

        assertEquals(PdfScrollAxis.HORIZONTAL, PdfScrollAxis.fromName("HORIZONTAL"))
        assertEquals(PdfScrollAxis.VERTICAL, PdfScrollAxis.fromName("DIAGONAL"))
        assertEquals(PdfScrollAxis.VERTICAL, PdfScrollAxis.fromName(null))
    }

    // --- Interlineado -----------------------------------------------------

    @Test
    fun `line height starts as original`() {
        assertNull(ReaderSettings().lineHeight)
    }

    @Test
    fun `from original the first step starts at 1_6`() {
        assertEquals(1.7, ReaderSettings().increaseLineHeight().lineHeight)
        assertEquals(1.5, ReaderSettings().decreaseLineHeight().lineHeight)
    }

    @Test
    fun `line height steps are exact tenths`() {
        var settings = ReaderSettings(lineHeight = 1.0)
        repeat(6) { settings = settings.increaseLineHeight() }
        // Sin contar en décimas daría 1.6000000000000003.
        assertEquals(1.6, settings.lineHeight)
    }

    @Test
    fun `line height stays inside the limits`() {
        val atMax = ReaderSettings(lineHeight = 2.0)
        assertFalse(atMax.canIncreaseLineHeight)
        assertEquals(2.0, atMax.increaseLineHeight().lineHeight)

        val atMin = ReaderSettings(lineHeight = 1.0)
        assertFalse(atMin.canDecreaseLineHeight)
        assertEquals(1.0, atMin.decreaseLineHeight().lineHeight)

        assertTrue(ReaderSettings().canIncreaseLineHeight)
        assertTrue(ReaderSettings().canDecreaseLineHeight)
    }

    @Test
    fun `normalize line height rounds, clamps and maps non finite to original`() {
        assertEquals(1.3, ReaderSettings.normalizeLineHeight(1.26))
        assertEquals(1.0, ReaderSettings.normalizeLineHeight(0.2))
        assertEquals(2.0, ReaderSettings.normalizeLineHeight(9.0))
        assertNull(ReaderSettings.normalizeLineHeight(Double.NaN))
        assertNull(ReaderSettings.normalizeLineHeight(Double.POSITIVE_INFINITY))
        assertNull(ReaderSettings.normalizeLineHeight(null))
    }

    @Test
    fun `original line height clears the value`() {
        assertNull(ReaderSettings(lineHeight = 1.8).originalLineHeight().lineHeight)
    }

    // --- Estilos del editor ---------------------------------------------------

    @Test
    fun `defaults respect publisher styles`() {
        assertTrue(ReaderSettings().usesPublisherStyles)
    }

    @Test
    fun `settings that do not need it keep publisher styles`() {
        val settings = ReaderSettings(
            fontSize = 1.5,
            theme = ReaderTheme.DARK,
            fontFamily = ReaderFontFamily.OPEN_DYSLEXIC,
            pageMargins = PageMargins.EXTRA_WIDE,
            readingMode = EpubReadingMode.SCROLL,
        )
        assertTrue(settings.usesPublisherStyles)
    }

    @Test
    fun `line height or alignment disable publisher styles`() {
        assertFalse(ReaderSettings(lineHeight = 1.4).usesPublisherStyles)
        assertFalse(ReaderSettings(textAlign = ReaderTextAlign.START).usesPublisherStyles)
        assertFalse(ReaderSettings(textAlign = ReaderTextAlign.JUSTIFY).usesPublisherStyles)
    }

    @Test
    fun `going back to original re-enables publisher styles`() {
        val custom = ReaderSettings(lineHeight = 1.4, textAlign = ReaderTextAlign.JUSTIFY)
        val back = custom.originalLineHeight().copy(textAlign = ReaderTextAlign.ORIGINAL)
        assertTrue(back.usesPublisherStyles)
    }

    // --- División silábica ----------------------------------------------------

    @Test
    fun `justify enables hyphens`() {
        assertEquals(true, ReaderSettings(textAlign = ReaderTextAlign.JUSTIFY).hyphens)
    }

    @Test
    fun `leaving justify sends null hyphens, never false`() {
        val justified = ReaderSettings(textAlign = ReaderTextAlign.JUSTIFY)
        assertNull(justified.copy(textAlign = ReaderTextAlign.START).hyphens)
        assertNull(justified.copy(textAlign = ReaderTextAlign.ORIGINAL).hyphens)
        assertNull(ReaderSettings().hyphens)
    }

    // --- Restablecer ----------------------------------------------------------

    @Test
    fun `reset restores text and page but keeps theme and pdf axis`() {
        val custom = ReaderSettings(
            fontSize = 1.75,
            theme = ReaderTheme.SEPIA,
            pdfScrollAxis = PdfScrollAxis.HORIZONTAL,
            fontFamily = ReaderFontFamily.SERIF,
            lineHeight = 1.9,
            pageMargins = PageMargins.WIDE,
            textAlign = ReaderTextAlign.JUSTIFY,
            readingMode = EpubReadingMode.SCROLL,
        )
        assertEquals(
            ReaderSettings(theme = ReaderTheme.SEPIA, pdfScrollAxis = PdfScrollAxis.HORIZONTAL),
            custom.resetEpub(),
        )
    }

    // --- Enums nuevos ---------------------------------------------------------

    @Test
    fun `new enums fall back to defaults for unknown names`() {
        assertEquals(ReaderFontFamily.ORIGINAL, ReaderFontFamily.fromName("COMIC_SANS"))
        assertEquals(ReaderFontFamily.OPEN_DYSLEXIC, ReaderFontFamily.fromName("OPEN_DYSLEXIC"))
        assertEquals(PageMargins.NORMAL, PageMargins.fromName(null))
        assertEquals(PageMargins.WIDE, PageMargins.fromName("WIDE"))
        assertEquals(ReaderTextAlign.ORIGINAL, ReaderTextAlign.fromName("CENTER"))
        assertEquals(EpubReadingMode.PAGINATED, EpubReadingMode.fromName("scroll"))
        assertEquals(EpubReadingMode.SCROLL, EpubReadingMode.fromName("SCROLL"))
    }

    @Test
    fun `normal margins keep readium default factor`() {
        assertEquals(1.0, PageMargins.NORMAL.factor, 0.0)
    }

    @Test
    fun `pdf theme is on by default and reset keeps it`() {
        assertTrue(ReaderSettings().pdfApplyTheme)
        val off = ReaderSettings(pdfApplyTheme = false, fontSize = 1.5)
        assertFalse(off.resetEpub().pdfApplyTheme)
        assertEquals(ReaderSettings.DEFAULT_FONT_SIZE, off.resetEpub().fontSize, 0.0)
    }

    @Test
    fun `reset keeps the comic direction`() {
        val manga = ReaderSettings(comicReadingDirection = ComicReadingDirection.RIGHT_TO_LEFT, fontSize = 1.5)
        assertEquals(ComicReadingDirection.RIGHT_TO_LEFT, manga.resetEpub().comicReadingDirection)
    }
}
