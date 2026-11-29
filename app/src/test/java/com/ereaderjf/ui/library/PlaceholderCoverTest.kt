package com.ereaderjf.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class PlaceholderCoverTest {

    @Test
    fun `same title always gives same color`() {
        assertEquals(placeholderCoverColor("Don Quijote"), placeholderCoverColor("Don Quijote"))
    }

    @Test
    fun `case and surrounding spaces do not change the color`() {
        assertEquals(placeholderCoverColor("Don Quijote"), placeholderCoverColor("  don quijote "))
    }

    @Test
    fun `different titles usually give different colors`() {
        val titles = listOf("Don Quijote", "La Regenta", "Rayuela", "Ficciones", "Pedro Páramo")
        val colors = titles.map(::placeholderCoverColor).toSet()
        assertTrue("solo ${colors.size} colores distintos", colors.size >= 4)
    }

    @Test
    fun `colors are always opaque, also for empty title`() {
        for (title in listOf("", " ", "A", "Título muy largo con acentos y ñ")) {
            assertEquals(0xFF, placeholderCoverColor(title) ushr 24)
        }
        assertNotEquals(0, placeholderCoverColor(""))
    }

    @Test
    fun `hsl conversion matches known colors`() {
        assertEquals(0xFFFF0000.toInt(), hslToArgb(0.0, 1.0, 0.5))
        assertEquals(0xFF00FF00.toInt(), hslToArgb(120.0, 1.0, 0.5))
        assertEquals(0xFF0000FF.toInt(), hslToArgb(240.0, 1.0, 0.5))
        assertEquals(0xFF808080.toInt(), hslToArgb(0.0, 0.0, 0.5))
    }

    /** Contraste WCAG del texto blanco sobre cualquier tono posible. */
    @Test
    fun `white text is readable on every possible hue`() {
        for (hue in 0 until 360) {
            val color = hslToArgb(hue.toDouble(), 0.45, 0.30)
            val contrast = 1.05 / (relativeLuminance(color) + 0.05)
            assertTrue("hue=$hue contraste=$contrast", contrast >= 4.5)
        }
    }

    private fun relativeLuminance(argb: Int): Double {
        fun linear(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = linear((argb shr 16) and 0xFF)
        val g = linear((argb shr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
