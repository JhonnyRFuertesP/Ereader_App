package com.ereaderjf.reader.txt

import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Un archivo dentro del EPUB (ruta dentro del ZIP y contenido UTF-8). */
data class EpubEntry(val path: String, val content: String)

/**
 * Datos del libro generado.
 *
 * @param identifier identificador único (p. ej. `urn:uuid:…`).
 * @param modified fecha `dcterms:modified` (obligatoria en EPUB 3), `AAAA-MM-DDThh:mm:ssZ`.
 * @param fallbackTitle título para un capítulo sin título (índice desde 0);
 *   viene de `strings.xml`, por eso lo da el importador.
 */
data class EpubBookInfo(
    val title: String,
    val language: String,
    val identifier: String,
    val modified: String,
    val fallbackTitle: (Int) -> String,
)

/**
 * Capítulos → archivos de un EPUB 3 mínimo y válido: `mimetype`,
 * `container.xml`, `content.opf`, `nav.xhtml` (índice) y un XHTML por capítulo.
 * Sin estilos propios: el lector aplica los suyos (letra, márgenes, tema).
 */
fun buildEpubEntries(info: EpubBookInfo, chapters: List<TextChapter>): List<EpubEntry> {
    val files = chapters.indices.map { index -> "text/chapter-%04d.xhtml".format(index + 1) }
    val titles = chapters.mapIndexed { index, chapter -> chapter.title ?: info.fallbackTitle(index) }

    val chapterEntries = chapters.mapIndexed { index, chapter ->
        EpubEntry("OEBPS/${files[index]}", chapterXhtml(info.language, titles[index], chapter))
    }
    return listOf(
        EpubEntry("mimetype", "application/epub+zip"),
        EpubEntry("META-INF/container.xml", CONTAINER_XML),
        EpubEntry("OEBPS/content.opf", contentOpf(info, files)),
        EpubEntry("OEBPS/nav.xhtml", navXhtml(info, files, titles)),
    ) + chapterEntries
}

/**
 * Escribe el ZIP. `mimetype` va primero y sin comprimir (`STORED`), como
 * exige EPUB: así se reconoce el formato leyendo los primeros bytes.
 */
fun writeEpub(entries: List<EpubEntry>, output: OutputStream) {
    ZipOutputStream(output).use { zip ->
        for (entry in entries) {
            val bytes = entry.content.toByteArray(Charsets.UTF_8)
            val zipEntry = ZipEntry(entry.path)
            if (entry.path == "mimetype") {
                zipEntry.method = ZipEntry.STORED
                zipEntry.size = bytes.size.toLong()
                zipEntry.compressedSize = bytes.size.toLong()
                zipEntry.crc = CRC32().apply { update(bytes) }.value
            }
            zip.putNextEntry(zipEntry)
            zip.write(bytes)
            zip.closeEntry()
        }
    }
}

/** Escapa lo necesario para meter texto en XML (contenido y atributos). */
internal fun escapeXml(text: String): String = buildString(text.length) {
    for (char in text) {
        when (char) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            // Caracteres de control no válidos en XML 1.0 (salvo tab y saltos).
            in '\u0000'..'\u0008', '\u000B', '\u000C', in '\u000E'..'\u001F' -> Unit
            else -> append(char)
        }
    }
}

private fun chapterXhtml(language: String, title: String, chapter: TextChapter): String = buildString {
    append(XML_HEADER)
    append("<html xmlns=\"http://www.w3.org/1999/xhtml\" xml:lang=\"${escapeXml(language)}\" lang=\"${escapeXml(language)}\">\n")
    append("<head><title>${escapeXml(title)}</title></head>\n<body>\n")
    // El título detectado se muestra como encabezado; el generado ("Parte 3") no.
    if (chapter.title != null) append("<h2>${escapeXml(chapter.title)}</h2>\n")
    for (paragraph in chapter.paragraphs) append("<p>${escapeXml(paragraph)}</p>\n")
    append("</body>\n</html>\n")
}

private fun contentOpf(info: EpubBookInfo, files: List<String>): String = buildString {
    append(XML_HEADER)
    append("<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"book-id\">\n")
    append("<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n")
    append("<dc:identifier id=\"book-id\">${escapeXml(info.identifier)}</dc:identifier>\n")
    append("<dc:title>${escapeXml(info.title)}</dc:title>\n")
    append("<dc:language>${escapeXml(info.language)}</dc:language>\n")
    append("<meta property=\"dcterms:modified\">${escapeXml(info.modified)}</meta>\n")
    append("</metadata>\n<manifest>\n")
    append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>\n")
    files.forEachIndexed { index, file ->
        append("<item id=\"c${index + 1}\" href=\"$file\" media-type=\"application/xhtml+xml\"/>\n")
    }
    append("</manifest>\n<spine>\n")
    files.indices.forEach { index -> append("<itemref idref=\"c${index + 1}\"/>\n") }
    append("</spine>\n</package>\n")
}

private fun navXhtml(info: EpubBookInfo, files: List<String>, titles: List<String>): String = buildString {
    append(XML_HEADER)
    append("<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">\n")
    append("<head><title>${escapeXml(info.title)}</title></head>\n<body>\n")
    append("<nav epub:type=\"toc\" id=\"toc\">\n<ol>\n")
    files.forEachIndexed { index, file ->
        append("<li><a href=\"$file\">${escapeXml(titles[index])}</a></li>\n")
    }
    append("</ol>\n</nav>\n</body>\n</html>\n")
}

private const val XML_HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"

private const val CONTAINER_XML = XML_HEADER +
    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n" +
    "<rootfiles>\n" +
    "<rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/>\n" +
    "</rootfiles>\n" +
    "</container>\n"
