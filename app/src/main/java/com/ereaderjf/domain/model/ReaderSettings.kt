package com.ereaderjf.domain.model

import kotlin.math.roundToInt

/**
 * Preferencias de lectura elegidas por el usuario.
 *
 * Es un modelo puro (sin Readium ni Android): el lector lo traduce a las
 * preferencias de cada navigator. Las funciones devuelven copias normalizadas
 * para que la UI nunca tenga que validar valores.
 *
 * "Original" (respetar el libro) se representa con `null` o con el valor
 * `ORIGINAL` del enum correspondiente.
 */
data class ReaderSettings(
    /** Escala de letra del EPUB: 1.0 = 100 %. */
    val fontSize: Double = DEFAULT_FONT_SIZE,
    val theme: ReaderTheme = ReaderTheme.LIGHT,
    val pdfScrollAxis: PdfScrollAxis = PdfScrollAxis.VERTICAL,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.ORIGINAL,
    /** Interlineado del EPUB; `null` = el del libro. */
    val lineHeight: Double? = null,
    val pageMargins: PageMargins = PageMargins.NORMAL,
    val textAlign: ReaderTextAlign = ReaderTextAlign.ORIGINAL,
    val readingMode: EpubReadingMode = EpubReadingMode.PAGINATED,
    /**
     * Teñir el PDF con el tema de lectura (oscuro / sepia). Se puede apagar
     * por libro para PDF con muchas ilustraciones.
     */
    val pdfApplyTheme: Boolean = true,
    /** Dirección de lectura de un cómic (CBZ): manga = de derecha a izquierda. */
    val comicReadingDirection: ComicReadingDirection = ComicReadingDirection.LEFT_TO_RIGHT,
) {

    val canIncreaseFontSize: Boolean get() = fontSize < MAX_FONT_SIZE
    val canDecreaseFontSize: Boolean get() = fontSize > MIN_FONT_SIZE

    /** Tamaño de letra como porcentaje entero, para mostrarlo ("112 %"). */
    val fontSizePercent: Int get() = (fontSize * 100).roundToInt()

    fun increaseFontSize(): ReaderSettings =
        copy(fontSize = normalizeFontSize(fontSize + FONT_SIZE_STEP))

    fun decreaseFontSize(): ReaderSettings =
        copy(fontSize = normalizeFontSize(fontSize - FONT_SIZE_STEP))

    // --- Interlineado -----------------------------------------------------

    /** Desde "Original" siempre se puede empezar a ajustar. */
    val canIncreaseLineHeight: Boolean get() = (lineHeight ?: BASE_LINE_HEIGHT) < MAX_LINE_HEIGHT
    val canDecreaseLineHeight: Boolean get() = (lineHeight ?: BASE_LINE_HEIGHT) > MIN_LINE_HEIGHT

    /**
     * Desde "Original" se parte de [BASE_LINE_HEIGHT] (≈ la altura de línea
     * base de ReadiumCSS), así el primer paso es un cambio pequeño y no un
     * salto a un extremo.
     */
    fun increaseLineHeight(): ReaderSettings =
        copy(lineHeight = normalizeLineHeight((lineHeight ?: BASE_LINE_HEIGHT) + LINE_HEIGHT_STEP))

    fun decreaseLineHeight(): ReaderSettings =
        copy(lineHeight = normalizeLineHeight((lineHeight ?: BASE_LINE_HEIGHT) - LINE_HEIGHT_STEP))

    fun originalLineHeight(): ReaderSettings = copy(lineHeight = null)

    // --- Estilos del editor ---------------------------------------------------

    /**
     * ¿Se respetan los estilos del libro (`publisherStyles = true`)?
     *
     * En Readium solo el interlineado, la alineación y la división silábica
     * necesitan desactivarlos. Letra, tamaño, márgenes, tema y modo de
     * lectura funcionan con los estilos del libro activos, así que no cuentan.
     * Al volver todo a "Original" se reactivan solos.
     */
    val usesPublisherStyles: Boolean
        get() = lineHeight == null && textAlign == ReaderTextAlign.ORIGINAL

    /**
     * División silábica que se envía a Readium.
     *
     * Justificado → `true`, para evitar huecos grandes entre palabras. En
     * cualquier otro caso `null` (y no `false`): así el libro recupera su
     * propio comportamiento al dejar de justificar.
     */
    val hyphens: Boolean?
        get() = if (textAlign == ReaderTextAlign.JUSTIFY) true else null

    /**
     * Restablece Texto y Página (tamaño, letra, interlineado, alineación,
     * márgenes y modo). El tema y los ajustes de PDF y de cómic se mantienen.
     */
    fun resetEpub(): ReaderSettings =
        ReaderSettings(
            theme = theme,
            pdfScrollAxis = pdfScrollAxis,
            pdfApplyTheme = pdfApplyTheme,
            comicReadingDirection = comicReadingDirection,
        )

    companion object {
        const val MIN_FONT_SIZE = 0.75
        const val MAX_FONT_SIZE = 2.0
        const val FONT_SIZE_STEP = 0.125
        const val DEFAULT_FONT_SIZE = 1.0

        const val MIN_LINE_HEIGHT = 1.0
        const val MAX_LINE_HEIGHT = 2.0
        const val LINE_HEIGHT_STEP = 0.1
        const val BASE_LINE_HEIGHT = 1.6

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

        /**
         * Igual que [normalizeFontSize], pero en décimas. 0.1 no es exacto en
         * binario (1.0 + 6 * 0.1 = 1.6000000000000003), así que se cuenta en
         * décimas enteras y se divide al final: 16 / 10.0 es exactamente el
         * mismo `Double` que el literal 1.6. NaN o infinito → `null` (Original).
         */
        fun normalizeLineHeight(value: Double?): Double? {
            if (value == null || !value.isFinite()) return null
            val tenths = (value * 10).roundToInt()
                .coerceIn((MIN_LINE_HEIGHT * 10).roundToInt(), (MAX_LINE_HEIGHT * 10).roundToInt())
            return tenths / 10.0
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

/**
 * Tipos de letra que ofrece el lector. Las tres de accesibilidad vienen
 * incluidas en Readium (no hay que añadir archivos de fuentes).
 */
enum class ReaderFontFamily {
    ORIGINAL,
    SERIF,
    SANS_SERIF,
    OPEN_DYSLEXIC,
    ACCESSIBLE_DFA,
    IA_WRITER_DUOSPACE;

    companion object {
        fun fromName(name: String?): ReaderFontFamily =
            entries.firstOrNull { it.name == name } ?: ORIGINAL
    }
}

/**
 * Niveles de margen. [factor] multiplica el margen base de Readium (20 px en
 * un móvil); 1.0 es el valor por defecto de Readium, así que NORMAL no cambia
 * el libro.
 */
enum class PageMargins(val factor: Double) {
    NARROW(0.5),
    NORMAL(1.0),
    WIDE(1.5),
    EXTRA_WIDE(2.0);

    companion object {
        fun fromName(name: String?): PageMargins =
            entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

enum class ReaderTextAlign {
    ORIGINAL,
    /** "Izquierda": inicio de línea (a la derecha en libros de derecha a izquierda). */
    START,
    JUSTIFY;

    companion object {
        fun fromName(name: String?): ReaderTextAlign =
            entries.firstOrNull { it.name == name } ?: ORIGINAL
    }
}

enum class EpubReadingMode {
    PAGINATED,
    /** Desplazamiento vertical continuo. */
    SCROLL;

    companion object {
        fun fromName(name: String?): EpubReadingMode =
            entries.firstOrNull { it.name == name } ?: PAGINATED
    }
}

enum class ComicReadingDirection {
    /** Cómic occidental: se avanza hacia la derecha. */
    LEFT_TO_RIGHT,
    /** Manga: se avanza hacia la izquierda. */
    RIGHT_TO_LEFT;

    companion object {
        /** Nombre guardado → dirección; si no se reconoce (o es null), de izquierda a derecha. */
        fun fromName(name: String?): ComicReadingDirection =
            entries.firstOrNull { it.name == name } ?: LEFT_TO_RIGHT
    }
}
