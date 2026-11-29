package com.ereaderjf.domain.model

/**
 * Colores de resaltado. Se guarda el nombre del enum en Room; el color real
 * que se pinta depende del tema de lectura (ver `highlightTint`).
 */
enum class HighlightColor {
    YELLOW,
    GREEN,
    BLUE,
    PINK;

    companion object {
        val DEFAULT = YELLOW

        /** Nombre guardado → color; si no se reconoce (o es null), amarillo. */
        fun fromName(name: String?): HighlightColor =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
