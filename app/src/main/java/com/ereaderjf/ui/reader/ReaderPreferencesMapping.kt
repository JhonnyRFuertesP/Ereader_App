package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTheme
import org.readium.adapter.pdfium.navigator.PdfiumPreferences
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Axis
import org.readium.r2.navigator.preferences.Color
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
