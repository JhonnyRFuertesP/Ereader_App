package com.ereaderjf.domain.model

import kotlin.math.roundToInt

/**
 * Preferencias de lectura elegidas por el usuario.
 *
 * Es un modelo puro (sin Readium ni Android): el lector lo traduce a las
 * preferencias de cada navigator. Las funciones devuelven copias normalizadas
 * para que la UI nunca tenga que validar valores.
 */
data class ReaderSettings(
    /** Escala de letra del EPUB: 1.0 = 100 %. */
    val fontSize: Double = DEFAULT_FONT_SIZE,
    val theme: ReaderTheme = ReaderTheme.LIGHT,
    val pdfScrollAxis: PdfScrollAxis = PdfScrollAxis.VERTICAL,
) {

    val canIncreaseFontSize: Boolean get() = fontSize < MAX_FONT_SIZE
    val canDecreaseFontSize: Boolean get() = fontSize > MIN_FONT_SIZE

    /** Tamaño de letra como porcentaje entero, para mostrarlo ("112 %"). */
    val fontSizePercent: Int get() = (fontSize * 100).roundToInt()

    fun increaseFontSize(): ReaderSettings =
        copy(fontSize = normalizeFontSize(fontSize + FONT_SIZE_STEP))

    fun decreaseFontSize(): ReaderSettings =
        copy(fontSize = normalizeFontSize(fontSize - FONT_SIZE_STEP))

    companion object {
        const val MIN_FONT_SIZE = 0.75
        const val MAX_FONT_SIZE = 2.0
        const val FONT_SIZE_STEP = 0.125
        const val DEFAULT_FONT_SIZE = 1.0

        /**
         * Ajusta un valor cualquiera al paso más cercano dentro de los límites.
         *
         * 0.125 es una fracción binaria exacta, así que `MIN + n * STEP` no
         * acumula errores de coma flotante. NaN o infinito → valor por defecto.
         */
        fun normalizeFontSize(value: Double): Double {
            if (!value.isFinite()) return DEFAULT_FONT_SIZE
            val steps = ((value - MIN_FONT_SIZE) / FONT_SIZE_STEP).roundToInt()
            return (MIN_FONT_SIZE + steps * FONT_SIZE_STEP)
                .coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
        }
    }
}

enum class ReaderTheme {
    LIGHT,
    SEPIA,
    DARK;

    companion object {
        /** Nombre guardado → tema; si no se reconoce (o es null), el claro. */
        fun fromName(name: String?): ReaderTheme =
            entries.firstOrNull { it.name == name } ?: LIGHT
    }
}

enum class PdfScrollAxis {
    VERTICAL,
    HORIZONTAL;

    companion object {
        /** Nombre guardado → eje; si no se reconoce (o es null), vertical. */
        fun fromName(name: String?): PdfScrollAxis =
            entries.firstOrNull { it.name == name } ?: VERTICAL
    }
}
