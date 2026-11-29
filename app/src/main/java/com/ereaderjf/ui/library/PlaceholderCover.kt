package com.ereaderjf.ui.library

import kotlin.math.abs
import kotlin.math.roundToInt

/** Saturación y luminosidad fijas: solo cambia el tono entre libros. */
private const val PLACEHOLDER_SATURATION = 0.45
private const val PLACEHOLDER_LIGHTNESS = 0.30

/**
 * Color de fondo (ARGB opaco) para un libro sin portada, generado a partir
 * del título.
 *
 * - `String.hashCode()` está definido por Java con una fórmula fija, así que
 *   el mismo título da el mismo color en cada arranque y en cada dispositivo.
 * - El tono (0–359°) sale del hash; saturación y luminosidad son fijas y
 *   oscuras para que el título en blanco se lea siempre (contraste ≥ 4.5:1).
 *
 * Es una función pura (sin Compose ni Android) para poder testearla en la JVM.
 */
fun placeholderCoverColor(title: String): Int {
    val hue = Math.floorMod(title.trim().lowercase().hashCode(), 360)
    return hslToArgb(hue.toDouble(), PLACEHOLDER_SATURATION, PLACEHOLDER_LIGHTNESS)
}

/** Texto sobre [placeholderCoverColor]: blanco. */
const val PLACEHOLDER_CONTENT_COLOR: Int = 0xFFFFFFFF.toInt()

/**
 * Conversión HSL → RGB estándar (la de CSS). `hue` en grados, el resto en 0..1.
 */
internal fun hslToArgb(hue: Double, saturation: Double, lightness: Double): Int {
    val chroma = (1 - abs(2 * lightness - 1)) * saturation
    val sector = hue / 60.0
    val x = chroma * (1 - abs(sector % 2 - 1))
    val (r, g, b) = when (sector.toInt()) {
        0 -> Triple(chroma, x, 0.0)
        1 -> Triple(x, chroma, 0.0)
        2 -> Triple(0.0, chroma, x)
        3 -> Triple(0.0, x, chroma)
        4 -> Triple(x, 0.0, chroma)
        else -> Triple(chroma, 0.0, x)
    }
    val m = lightness - chroma / 2
    fun channel(value: Double) = ((value + m) * 255).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}
