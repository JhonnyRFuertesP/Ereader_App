package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.ReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PdfThemeFilterTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val gray = 0xFF808080.toInt()

    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    /** Igual salvo ±1 por canal (redondeo de los coeficientes en Float). */
    private fun assertColorNear(expected: Int, actual: Int) {
        val ok = abs(r(expected) - r(actual)) <= 1 &&
            abs(g(expected) - g(actual)) <= 1 &&
            abs(b(expected) - b(actual)) <= 1
        assertTrue("esperado %06X, obtenido %06X".format(expected and 0xFFFFFF, actual and 0xFFFFFF), ok)
    }

    @Test
    fun `light theme has no filter`() {
        assertNull(pdfThemeMatrix(ReaderTheme.LIGHT))
    }

    // --- Oscuro ----------------------------------------------------------------

    private val dark = ReaderTheme.DARK.palette()
    private val darkMatrix = pdfThemeMatrix(ReaderTheme.DARK)!!

    @Test
    fun `dark turns white paper into the dark theme background`() {
        assertColorNear(dark.background, applyColorMatrix(darkMatrix, white))
    }

    @Test
    fun `dark turns black text into the dark theme text color`() {
        assertColorNear(dark.content, applyColorMatrix(darkMatrix, black))
    }

    @Test
    fun `dark keeps grays gray`() {
        val out = applyColorMatrix(darkMatrix, gray)
        // Entre fondo y texto, y sin dominante de color fuerte.
        assertTrue(r(out) in 60..200)
        assertTrue(abs(r(out) - g(out)) <= 12 && abs(g(out) - b(out)) <= 12)
    }

    /** Lo que gana la rotación de tono: el rojo no se convierte en cian. */
    @Test
    fun `dark keeps red reddish thanks to the hue rotation`() {
        val out = applyColorMatrix(darkMatrix, red)
        assertTrue("rojo=%06X".format(out and 0xFFFFFF), r(out) > g(out) + 50 && r(out) > b(out) + 50)
    }

    @Test
    fun `dark keeps blue bluish`() {
        val out = applyColorMatrix(darkMatrix, blue)
        assertTrue("azul=%06X".format(out and 0xFFFFFF), b(out) > r(out) && b(out) > g(out))
    }

    @Test
    fun `dark inverts lightness`() {
        val whiteOut = applyColorMatrix(darkMatrix, white)
        val blackOut = applyColorMatrix(darkMatrix, black)
        assertTrue(r(whiteOut) + g(whiteOut) + b(whiteOut) < r(blackOut) + g(blackOut) + b(blackOut))
    }

    // --- Sepia -----------------------------------------------------------------

    private val sepia = ReaderTheme.SEPIA.palette()
    private val sepiaMatrix = pdfThemeMatrix(ReaderTheme.SEPIA)!!

    @Test
    fun `sepia turns white into the sepia page and black into the sepia text`() {
        assertColorNear(sepia.background, applyColorMatrix(sepiaMatrix, white))
        assertColorNear(sepia.content, applyColorMatrix(sepiaMatrix, black))
    }

    @Test
    fun `sepia keeps the lightness order`() {
        val whiteOut = applyColorMatrix(sepiaMatrix, white)
        val grayOut = applyColorMatrix(sepiaMatrix, gray)
        val blackOut = applyColorMatrix(sepiaMatrix, black)
        assertTrue(r(blackOut) < r(grayOut) && r(grayOut) < r(whiteOut))
    }

    @Test
    fun `sepia gives grays a warm tint`() {
        val out = applyColorMatrix(sepiaMatrix, gray)
        assertTrue(r(out) > b(out))
    }

    // --- Formato de la matriz --------------------------------------------------

    @Test
    fun `matrices keep alpha untouched`() {
        for (matrix in listOf(darkMatrix, sepiaMatrix)) {
            assertEquals(20, matrix.size)
            assertEquals(0f, matrix[15])
            assertEquals(0f, matrix[16])
            assertEquals(0f, matrix[17])
            assertEquals(1f, matrix[18])
            assertEquals(0f, matrix[19])
        }
    }

    @Test
    fun `apply clamps to the valid range`() {
        // Un rojo puro en oscuro se sale del rango antes de recortar.
        val out = applyColorMatrix(darkMatrix, red)
        for (channel in listOf(r(out), g(out), b(out))) assertTrue(channel in 0..255)
        assertEquals(0xFF, out ushr 24)
    }
}
