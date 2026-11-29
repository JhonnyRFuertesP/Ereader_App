package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.ReaderTheme
import kotlin.math.roundToInt

/**
 * Matrices de color para teñir los PDF con el tema de lectura.
 *
 * Formato de `android.graphics.ColorMatrix`: 4 filas × 5 columnas, en orden
 * de filas. Para cada canal de salida:
 *
 *     R' = m[0]·R + m[1]·G + m[2]·B + m[3]·A + m[4]   (canales en 0..255)
 *
 * La última columna es un desplazamiento en las mismas unidades (0..255).
 * Android recorta el resultado a 0..255.
 *
 * Es Kotlin puro (un `FloatArray`) para poder testearlo en la JVM; la
 * Activity lo envuelve en un `ColorMatrixColorFilter`.
 */

/** `null` = sin filtro (tema claro). */
fun pdfThemeMatrix(theme: ReaderTheme): FloatArray? {
    val palette = theme.palette()
    return when (theme) {
        ReaderTheme.LIGHT -> null
        ReaderTheme.SEPIA -> sepiaPdfMatrix(paper = palette.background, ink = palette.content)
        ReaderTheme.DARK -> darkPdfMatrix(paper = palette.background, ink = palette.content)
    }
}

/**
 * Oscuro: inversión + rotación de tono de 180°, con el rango reasignado a los
 * colores del tema (blanco → [paper] oscuro, negro → [ink] claro).
 *
 * Solo invertir convierte el rojo en cian y el azul en amarillo. Rotar el
 * tono 180° después devuelve cada color a su tono y deja invertida solo la
 * luminosidad: las ilustraciones se reconocen.
 *
 * Por canal c: `salida = paper + (ink − paper) · H·(255 − entrada) / 255`.
 * Como cada fila de H suma 1, queda coeficiente `−k·H[c][j]` con
 * `k = (ink − paper) / 255` y desplazamiento `ink`.
 */
fun darkPdfMatrix(paper: Int, ink: Int): FloatArray {
    val paperRgb = rgb(paper)
    val inkRgb = rgb(ink)
    val matrix = FloatArray(20)
    for (c in 0..2) {
        val k = (inkRgb[c] - paperRgb[c]) / 255f
        for (j in 0..2) {
            matrix[c * 5 + j] = -k * HUE_ROTATE_180[c * 3 + j]
        }
        matrix[c * 5 + 4] = inkRgb[c].toFloat()
    }
    matrix[18] = 1f // el alfa no cambia
    return matrix
}

/**
 * Sepia: cada canal se reasigna de forma lineal, blanco → [paper] y negro →
 * [ink]. Las ilustraciones conservan sus colores con un tinte cálido.
 *
 * Por canal c: `salida = ink + (paper − ink) · entrada / 255`.
 */
fun sepiaPdfMatrix(paper: Int, ink: Int): FloatArray {
    val paperRgb = rgb(paper)
    val inkRgb = rgb(ink)
    val matrix = FloatArray(20)
    for (c in 0..2) {
        matrix[c * 5 + c] = (paperRgb[c] - inkRgb[c]) / 255f
        matrix[c * 5 + 4] = inkRgb[c].toFloat()
    }
    matrix[18] = 1f
    return matrix
}

/**
 * Aplica [matrix] a un color opaco como lo hace Android (resultado recortado
 * a 0..255 y redondeado). Lo usan los tests; también sirve para depurar.
 */
fun applyColorMatrix(matrix: FloatArray, argb: Int): Int {
    val input = rgb(argb)
    val out = IntArray(3) { c ->
        val value = matrix[c * 5] * input[0] +
            matrix[c * 5 + 1] * input[1] +
            matrix[c * 5 + 2] * input[2] +
            matrix[c * 5 + 4]
        value.roundToInt().coerceIn(0, 255)
    }
    return (0xFF shl 24) or (out[0] shl 16) or (out[1] shl 8) or out[2]
}

/**
 * Rotación de tono de 180° (la de `feColorMatrix type="hueRotate"` de SVG
 * con cos = −1, sen = 0). Conserva los grises: cada fila suma 1.
 */
private val HUE_ROTATE_180 = floatArrayOf(
    -0.574f, 1.430f, 0.144f,
    0.426f, 0.430f, 0.144f,
    0.426f, 1.430f, -0.856f,
)

private fun rgb(argb: Int) = intArrayOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
