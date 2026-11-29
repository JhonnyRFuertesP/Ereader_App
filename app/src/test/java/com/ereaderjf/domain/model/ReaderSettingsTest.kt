package com.ereaderjf.domain.model

import com.ereaderjf.domain.model.ReaderSettings.Companion.DEFAULT_FONT_SIZE
import com.ereaderjf.domain.model.ReaderSettings.Companion.MAX_FONT_SIZE
import com.ereaderjf.domain.model.ReaderSettings.Companion.MIN_FONT_SIZE
import com.ereaderjf.domain.model.ReaderSettings.Companion.normalizeFontSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
