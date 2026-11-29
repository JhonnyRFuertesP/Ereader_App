package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.HighlightColor
import com.ereaderjf.domain.model.ReaderTheme

/**
 * Opacidad con la que Readium pinta los resaltados: es el `alpha` por defecto
 * de `HtmlDecorationTemplates.defaultTemplates()` en Readium 3.1.2. El color
 * que se ve es una mezcla del tinte al 30 % con el fondo de la página.
 */
const val HIGHLIGHT_ALPHA: Double = 0.3

/**
 * Tinte opaco (ARGB) de un resaltado según el tema de lectura.
 *
 * Hay una paleta por tema porque al 30 % el mismo color se ve muy distinto:
 * - Claro: tonos medios.
 * - Sepia: más saturados; el fondo `#F4E8D0` ya es amarillento y un amarillo
 *   pastel casi no se distinguiría.
 * - Oscuro: más luminosos; un pastel al 30 % sobre `#1F1F1F` apenas se ve.
 *
 * Los tests comprueban, para cada tema, que el texto se lee encima
 * (contraste ≥ 4.5:1) y que el resaltado se distingue del fondo y de los
 * otros colores.
 */
fun highlightTint(color: HighlightColor, theme: ReaderTheme): Int = when (theme) {
    ReaderTheme.LIGHT -> when (color) {
        HighlightColor.YELLOW -> 0xFFFFD54F
        HighlightColor.GREEN -> 0xFF81C784
        HighlightColor.BLUE -> 0xFF64B5F6
        HighlightColor.PINK -> 0xFFF48FB1
    }
    ReaderTheme.SEPIA -> when (color) {
        HighlightColor.YELLOW -> 0xFFFFB300
        HighlightColor.GREEN -> 0xFF66BB6A
        HighlightColor.BLUE -> 0xFF42A5F5
        HighlightColor.PINK -> 0xFFEC407A
    }
    ReaderTheme.DARK -> when (color) {
        HighlightColor.YELLOW -> 0xFFFFEB3B
        HighlightColor.GREEN -> 0xFF69F0AE
        HighlightColor.BLUE -> 0xFF40C4FF
        HighlightColor.PINK -> 0xFFFF80AB
    }
}.toInt()

/** Largo máximo del texto de un resaltado en listas y paneles. */
const val HIGHLIGHT_PREVIEW_MAX_LENGTH: Int = 120

/**
 * Texto de un resaltado para mostrarlo en una línea o dos: une los saltos de
 * línea y espacios repetidos en un solo espacio y recorta con "…" sin pasar
 * de [maxLength] caracteres (incluido el "…").
 */
fun highlightPreviewText(text: String, maxLength: Int = HIGHLIGHT_PREVIEW_MAX_LENGTH): String {
    val clean = text.replace(Regex("\\s+"), " ").trim()
    if (clean.length <= maxLength) return clean
    return clean.take(maxLength - 1).trimEnd() + "…"
}
