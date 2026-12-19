package com.ereaderjf.reader

/**
 * Utilidades puras (sin Android) para deducir título y extensión del nombre
 * del archivo. Están separadas para poder testearlas con JUnit.
 */
object FileNames {

    /**
     * Título de respaldo cuando la publicación no trae metadatos.
     *
     * Solo quita la última extensión: "novela.v01.pdf" -> "novela.v01". No
     * cambia guiones ni guiones bajos para no alterar nombres legítimos.
     */
    fun titleFromFileName(displayName: String?): String {
        val name = displayName?.trim().orEmpty()
        if (name.isEmpty()) return ""

        return name
            .substringBeforeLast('.', missingDelimiterValue = name)
            .trim()
            .ifEmpty { name }
    }

    /**
     * Extensión para la copia interna. Se prefiere la del nombre original y,
     * si no tiene, se deduce del MIME. Siempre devuelve algo para que el
     * archivo guardado tenga una extensión.
     */
    fun extensionFrom(displayName: String?, mimeType: String?): String {
        val fromName = displayName
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() && it.length <= 10 && it.all(Char::isLetterOrDigit) }

        if (fromName != null) return fromName

        return when (mimeType?.lowercase()) {
            "application/epub+zip" -> "epub"
            "application/pdf" -> "pdf"
            "application/vnd.comicbook+zip", "application/x-cbz" -> "cbz"
            "text/plain" -> "txt"
            else -> "bin"
        }
    }

    /** ¿Es un TXT? Por extensión o, si no la tiene, por MIME. */
    fun isPlainText(extension: String, mimeType: String?): Boolean =
        extension == "txt" || mimeType?.lowercase()?.startsWith("text/plain") == true
}
