package com.ereaderjf.data.repository

import com.ereaderjf.data.local.BookReaderSettingsEntity
import com.ereaderjf.domain.model.ComicReadingDirection
import com.ereaderjf.domain.model.EpubReadingMode
import com.ereaderjf.domain.model.PageMargins
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTextAlign

/**
 * Fila → ajustes del libro. Las columnas `null` son "Original"; un nombre que
 * no se reconoce toma el valor por defecto; los números se normalizan.
 *
 * El tema se deja en su valor por defecto: no se guarda por libro y
 * `effectiveReaderSettings` lo sustituye siempre por el general.
 */
fun BookReaderSettingsEntity.toDomain(): ReaderSettings = ReaderSettings(
    fontSize = ReaderSettings.normalizeFontSize(fontSize),
    pdfScrollAxis = PdfScrollAxis.fromName(pdfScrollAxis),
    fontFamily = ReaderFontFamily.fromName(fontFamily),
    lineHeight = ReaderSettings.normalizeLineHeight(lineHeight),
    pageMargins = PageMargins.fromName(pageMargins),
    textAlign = ReaderTextAlign.fromName(textAlign),
    readingMode = EpubReadingMode.fromName(readingMode),
    pdfApplyTheme = pdfApplyTheme,
    comicReadingDirection = ComicReadingDirection.fromName(comicReadingDirection),
)

/** Ajustes → fila. "Original" se guarda como `null`; el tema no se guarda. */
fun ReaderSettings.toBookSettingsEntity(bookId: Long): BookReaderSettingsEntity =
    BookReaderSettingsEntity(
        bookId = bookId,
        fontSize = ReaderSettings.normalizeFontSize(fontSize),
        fontFamily = fontFamily.takeUnless { it == ReaderFontFamily.ORIGINAL }?.name,
        lineHeight = ReaderSettings.normalizeLineHeight(lineHeight),
        pageMargins = pageMargins.name,
        textAlign = textAlign.takeUnless { it == ReaderTextAlign.ORIGINAL }?.name,
        readingMode = readingMode.name,
        pdfScrollAxis = pdfScrollAxis.name,
        pdfApplyTheme = pdfApplyTheme,
        comicReadingDirection = comicReadingDirection.name,
    )
