package com.ereaderjf.data.repository

import com.ereaderjf.data.local.BookReaderSettingsEntity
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

class BookReaderSettingsMappersTest {

    private val custom = ReaderSettings(
        fontSize = 1.375,
        pdfScrollAxis = PdfScrollAxis.HORIZONTAL,
        fontFamily = ReaderFontFamily.ACCESSIBLE_DFA,
        lineHeight = 1.4,
        pageMargins = PageMargins.NARROW,
        textAlign = ReaderTextAlign.JUSTIFY,
        readingMode = EpubReadingMode.SCROLL,
    )

    @Test
    fun `round trip keeps every setting`() {
        assertEquals(custom, custom.toBookSettingsEntity(bookId = 7).toDomain())
    }

    @Test
    fun `original values are stored as null columns`() {
        val entity = ReaderSettings().toBookSettingsEntity(bookId = 3)
        assertEquals(3L, entity.bookId)
        assertNull(entity.fontFamily)
        assertNull(entity.lineHeight)
        assertNull(entity.textAlign)
        assertEquals("NORMAL", entity.pageMargins)
        assertEquals("PAGINATED", entity.readingMode)
        assertEquals("VERTICAL", entity.pdfScrollAxis)
    }

    @Test
    fun `null columns are read as original`() {
        val entity = BookReaderSettingsEntity(
            bookId = 1,
            fontSize = 1.0,
            fontFamily = null,
            lineHeight = null,
            pageMargins = "NORMAL",
            textAlign = null,
            readingMode = "PAGINATED",
            pdfScrollAxis = "VERTICAL",
        )
        val settings = entity.toDomain()
        assertEquals(ReaderFontFamily.ORIGINAL, settings.fontFamily)
        assertNull(settings.lineHeight)
        assertEquals(ReaderTextAlign.ORIGINAL, settings.textAlign)
    }

    @Test
    fun `unknown names and odd numbers fall back to safe values`() {
        val entity = BookReaderSettingsEntity(
            bookId = 1,
            fontSize = 40.0,
            fontFamily = "Comic Sans",
            lineHeight = Double.NaN,
            pageMargins = "HUGE",
            textAlign = "CENTER",
            readingMode = "?",
            pdfScrollAxis = "DIAGONAL",
        )
        assertEquals(
            ReaderSettings(fontSize = ReaderSettings.MAX_FONT_SIZE),
            entity.toDomain(),
        )
    }

    @Test
    fun `theme is not stored per book`() {
        val dark = custom.copy(theme = ReaderTheme.DARK)
        assertEquals(custom.toBookSettingsEntity(1), dark.toBookSettingsEntity(1))
        assertEquals(ReaderTheme.LIGHT, dark.toBookSettingsEntity(1).toDomain().theme)
    }

    @Test
    fun `pdf theme switch survives the round trip`() {
        val off = custom.copy(pdfApplyTheme = false)
        assertEquals(false, off.toBookSettingsEntity(1).pdfApplyTheme)
        assertEquals(off, off.toBookSettingsEntity(1).toDomain())
    }

    @Test
    fun `comic direction survives the round trip and unknown names read left to right`() {
        val manga = custom.copy(comicReadingDirection = ComicReadingDirection.RIGHT_TO_LEFT)
        assertEquals("RIGHT_TO_LEFT", manga.toBookSettingsEntity(1).comicReadingDirection)
        assertEquals(manga, manga.toBookSettingsEntity(1).toDomain())
        assertEquals(
            ComicReadingDirection.LEFT_TO_RIGHT,
            manga.toBookSettingsEntity(1).copy(comicReadingDirection = "???").toDomain().comicReadingDirection,
        )
    }
}
