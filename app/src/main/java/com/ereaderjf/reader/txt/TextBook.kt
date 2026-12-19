package com.ereaderjf.reader.txt

/** Un capítulo del TXT. [title] `null` = sin título detectado (el importador pone uno). */
data class TextChapter(val title: String?, val paragraphs: List<String>)

/**
 * Texto completo → capítulos.
 *
 * - **Párrafos**: si el texto está "cortado" en líneas ([isHardWrapped]:
 *   bloques de varias líneas separados por una línea en blanco, típico de
 *   Gutenberg), cada
 *   bloque es un párrafo y sus líneas se unen con espacios. Si no (novelas web:
 *   una línea por párrafo), cada línea no vacía es un párrafo.
 * - **Capítulos**: un párrafo corto que parece un título ([isChapterHeading])
 *   abre capítulo. Lo que haya antes del primero es un capítulo sin título.
 * - Con menos de [MIN_HEADINGS] títulos no se confía en la detección: se
 *   parte en trozos de unos [CHUNK_CHARS] caracteres (un capítulo enorme hace
 *   lento el visor EPUB).
 */
fun splitTextBook(text: String): List<TextChapter> {
    val paragraphs = paragraphsOf(text)
    if (paragraphs.isEmpty()) return emptyList()

    val headings = paragraphs.count(::isChapterHeading)
    if (headings < MIN_HEADINGS) return chunk(paragraphs)

    val chapters = mutableListOf<TextChapter>()
    var title: String? = null
    var body = mutableListOf<String>()
    for (paragraph in paragraphs) {
        if (isChapterHeading(paragraph)) {
            if (title != null || body.isNotEmpty()) chapters += TextChapter(title, body)
            title = paragraph
            body = mutableListOf()
        } else {
            body += paragraph
        }
    }
    chapters += TextChapter(title, body)
    return chapters
}

internal fun paragraphsOf(text: String): List<String> {
    val blocks = text.split(BLANK_LINES)
        .map { block -> block.lines().map(String::trim).filter(String::isNotEmpty) }
        .filter { it.isNotEmpty() }
    if (blocks.isEmpty()) return emptyList()

    return if (isHardWrapped(blocks)) {
        blocks.map { it.joinToString(" ") }
    } else {
        blocks.flatten()
    }
}

/**
 * ¿Texto cortado a un ancho fijo? Hace falta: varios bloques, de media al
 * menos [HARD_WRAP_LINES_PER_BLOCK] líneas, y que casi todas las líneas
 * interiores de cada bloque (todas menos la última, que queda corta) midan lo
 * que deja un corte automático ([WRAP_WIDTH]). Una novela web sin líneas en
 * blanco es un único bloque con líneas de cualquier largo: no lo cumple.
 */
private fun isHardWrapped(blocks: List<List<String>>): Boolean {
    if (blocks.size < 2) return false
    if (blocks.sumOf { it.size }.toDouble() / blocks.size < HARD_WRAP_LINES_PER_BLOCK) return false
    val inner = blocks.flatMap { it.dropLast(1) }
    if (inner.isEmpty()) return false
    return inner.count { it.length in WRAP_WIDTH }.toDouble() / inner.size >= HARD_WRAP_RATIO
}

/**
 * ¿Parece un título de capítulo? Corto (≤ [MAX_HEADING_CHARS]) y empieza por:
 * - "Capítulo", "Chapter", "Parte", "Libro", "Volumen"… seguido de un número
 *   (cifras, romanos o en palabra: "Capítulo 3", "CHAPTER IV", "Parte uno");
 * - o "Prólogo", "Epílogo", "Interludio" (y en inglés), solos o con subtítulo.
 */
fun isChapterHeading(paragraph: String): Boolean {
    val line = paragraph.trim()
    if (line.isEmpty() || line.length > MAX_HEADING_CHARS) return false
    return NUMBERED_HEADING.containsMatchIn(line) || NAMED_HEADING.containsMatchIn(line)
}

private fun chunk(paragraphs: List<String>): List<TextChapter> {
    val chapters = mutableListOf<TextChapter>()
    var body = mutableListOf<String>()
    var size = 0
    for (paragraph in paragraphs) {
        body += paragraph
        size += paragraph.length
        if (size >= CHUNK_CHARS) {
            chapters += TextChapter(null, body)
            body = mutableListOf()
            size = 0
        }
    }
    if (body.isNotEmpty()) chapters += TextChapter(null, body)
    return chapters
}

private val BLANK_LINES = Regex("\n[ \t]*\n")

private const val NUMBER_WORDS =
    "uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|trece|catorce|quince|" +
        "primero|primera|segundo|segunda|tercero|tercera|cuarto|cuarta|quinto|quinta|" +
        "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|" +
        "first|second|third|fourth|fifth"

private val NUMBERED_HEADING = Regex(
    "^(cap[ií]tulo|cap\\.|chapter|ch\\.|parte|part|libro|book|volumen|volume|vol\\.)\\s*" +
        "(\\d+|[ivxlcdm]+\\b|($NUMBER_WORDS)\\b)",
    RegexOption.IGNORE_CASE,
)

private val NAMED_HEADING = Regex(
    "^(pr[oó]logo|prologue|ep[ií]logo|epilogue|interludio|interlude)(\\s*$|\\s*[:.\\-–—]|\\s+\\S)",
    RegexOption.IGNORE_CASE,
)

private const val MIN_HEADINGS = 2
private const val MAX_HEADING_CHARS = 80
private const val HARD_WRAP_LINES_PER_BLOCK = 1.5
private val WRAP_WIDTH = 45..90
private const val HARD_WRAP_RATIO = 0.7
internal const val CHUNK_CHARS = 40_000
