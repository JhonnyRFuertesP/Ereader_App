package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.HighlightColor
import com.ereaderjf.domain.model.ReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow
import kotlin.math.sqrt

class HighlightColorsTest {

    // --- Utilidades de color (WCAG) --------------------------------------------

    private fun channels(argb: Int) = listOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)

    /** Lo que se ve: el tinte al [HIGHLIGHT_ALPHA] sobre el fondo de la página. */
    private fun composite(tint: Int, background: Int): List<Double> =
        channels(tint).zip(channels(background)) { t, b -> HIGHLIGHT_ALPHA * t + (1 - HIGHLIGHT_ALPHA) * b }

    private fun luminance(rgb: List<Double>): Double {
        fun linear(value: Double): Double {
            val c = value / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(rgb[0]) + 0.7152 * linear(rgb[1]) + 0.0722 * linear(rgb[2])
    }

    private fun contrast(a: List<Double>, b: List<Double>): Double {
        val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun distance(a: List<Double>, b: List<Double>): Double =
        sqrt(a.zip(b) { x, y -> (x - y).pow(2) }.sum())

    private fun opaque(argb: Int) = channels(argb).map { it.toDouble() }

    // --- Tests -----------------------------------------------------------------

    @Test
    fun `tints are opaque`() {
        for (theme in ReaderTheme.entries) for (color in HighlightColor.entries) {
            assertEquals("$theme $color", 0xFF, highlightTint(color, theme) ushr 24)
        }
    }

    @Test
    fun `text stays readable over every highlight`() {
        for (theme in ReaderTheme.entries) {
            val palette = theme.palette()
            for (color in HighlightColor.entries) {
                val highlighted = composite(highlightTint(color, theme), palette.background)
                val ratio = contrast(opaque(palette.content), highlighted)
                assertTrue("$theme $color contraste=$ratio", ratio >= 4.5)
            }
        }
    }

    @Test
    fun `every highlight is visible against the page`() {
        for (theme in ReaderTheme.entries) {
            val background = opaque(theme.palette().background)
            for (color in HighlightColor.entries) {
                val highlighted = composite(highlightTint(color, theme), theme.palette().background)
                val d = distance(highlighted, background)
                assertTrue("$theme $color distancia=$d", d >= 35.0)
            }
        }
    }

    @Test
    fun `highlight colors are distinguishable from each other`() {
        for (theme in ReaderTheme.entries) {
            val composites = HighlightColor.entries.map {
                it to composite(highlightTint(it, theme), theme.palette().background)
            }
            for (i in composites.indices) for (j in i + 1 until composites.size) {
                val d = distance(composites[i].second, composites[j].second)
                assertTrue("$theme ${composites[i].first}/${composites[j].first} distancia=$d", d >= 30.0)
            }
        }
    }

    @Test
    fun `unknown color names fall back to yellow`() {
        assertEquals(HighlightColor.YELLOW, HighlightColor.fromName("PURPLE"))
        assertEquals(HighlightColor.YELLOW, HighlightColor.fromName(null))
        assertEquals(HighlightColor.PINK, HighlightColor.fromName("PINK"))
    }

    // --- Texto de vista previa -------------------------------------------------

    @Test
    fun `preview collapses whitespace`() {
        assertEquals("Era una noche oscura", highlightPreviewText("  Era una\n\nnoche   oscura \t"))
    }

    @Test
    fun `short text is not cut`() {
        assertEquals("Hola", highlightPreviewText("Hola", maxLength = 4))
    }

    @Test
    fun `long text is cut with an ellipsis within the limit`() {
        val preview = highlightPreviewText("abcdefghij klmnop", maxLength = 10)
        assertEquals("abcdefghi…", preview)
        assertTrue(preview.length <= 10)
    }

    @Test
    fun `cut does not leave a space before the ellipsis`() {
        assertEquals("abcd…", highlightPreviewText("abcd efgh", maxLength = 6))
    }
}
