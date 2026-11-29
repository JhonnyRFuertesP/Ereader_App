package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.EpubReadingMode
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTextAlign
import com.ereaderjf.domain.model.ReaderTheme
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Axis
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * Colores de cada tema (ARGB). Se usan tanto en el EPUB como en las muestras
 * del panel de ajustes, para que lo que se elige sea lo que se ve.
 *
 * Los `Theme` de Readium traen colores fijos (sepia casi blanco, oscuro negro
 * puro); por eso además del tema se fijan fondo y texto explícitos.
 */
data class ReaderPalette(val background: Int, val content: Int)

fun ReaderTheme.palette(): ReaderPalette = when (this) {
    ReaderTheme.LIGHT -> ReaderPalette(background = 0xFFFBF8F3.toInt(), content = 0xFF1C1B1A.toInt())
    ReaderTheme.SEPIA -> ReaderPalette(background = 0xFFF4E8D0.toInt(), content = 0xFF5B4636.toInt())
    ReaderTheme.DARK -> ReaderPalette(background = 0xFF1F1F1F.toInt(), content = 0xFFEDE7DC.toInt())
}

/**
 * Traduce nuestros ajustes a las preferencias del navigator EPUB.
 *
 * Se sigue pasando `theme` aunque fijemos los colores: Readium lo usa para
 * otras decisiones de estilo (por ejemplo, el modo noche de ReadiumCSS).
 *
 * `submitPreferences` sustituye TODAS las preferencias (no las mezcla), así
 * que un `null` aquí devuelve ese ajuste al del libro. Por eso `hyphens` va a
 * `null` al dejar de justificar. `publisherStyles` y `hyphens` salen de la
 * lógica pura de [ReaderSettings] (con tests).
 */
@OptIn(ExperimentalReadiumApi::class)
fun ReaderSettings.toEpubPreferences(): EpubPreferences {
    val palette = theme.palette()
    return EpubPreferences(
        fontSize = fontSize,
        theme = when (theme) {
            ReaderTheme.LIGHT -> Theme.LIGHT
            ReaderTheme.SEPIA -> Theme.SEPIA
            ReaderTheme.DARK -> Theme.DARK
        },
        backgroundColor = Color(palette.background),
        textColor = Color(palette.content),
        fontFamily = when (fontFamily) {
            ReaderFontFamily.ORIGINAL -> null
            ReaderFontFamily.SERIF -> FontFamily.SERIF
            ReaderFontFamily.SANS_SERIF -> FontFamily.SANS_SERIF
            ReaderFontFamily.OPEN_DYSLEXIC -> FontFamily.OPEN_DYSLEXIC
            ReaderFontFamily.ACCESSIBLE_DFA -> FontFamily.ACCESSIBLE_DFA
            ReaderFontFamily.IA_WRITER_DUOSPACE -> FontFamily.IA_WRITER_DUOSPACE
        },
        lineHeight = lineHeight,
        pageMargins = pageMargins.factor,
        textAlign = when (textAlign) {
            ReaderTextAlign.ORIGINAL -> null
            ReaderTextAlign.START -> TextAlign.START
            ReaderTextAlign.JUSTIFY -> TextAlign.JUSTIFY
        },
        hyphens = hyphens,
        scroll = readingMode == EpubReadingMode.SCROLL,
        publisherStyles = usesPublisherStyles,
    )
}

/**
 * Traduce nuestros ajustes a las preferencias del navigator PDF (Pdfium).
 *
 * `fit = null` deja que Readium elija el ajuste según el eje: ancho en
 * vertical, página entera en horizontal.
 */
fun ReaderSettings.toPdfiumPreferences(): PdfiumPreferences = PdfiumPreferences(
    fit = null,
    scrollAxis = when (pdfScrollAxis) {
        PdfScrollAxis.VERTICAL -> Axis.VERTICAL
        PdfScrollAxis.HORIZONTAL -> Axis.HORIZONTAL
    },
)
