package com.ereaderjf.reader.txt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class EpubBuilderTest {

    private val info = EpubBookInfo(
        title = "Mi <novela> & cía",
        language = "es",
        identifier = "urn:uuid:test",
        modified = "2026-01-01T00:00:00Z",
        fallbackTitle = { "Parte ${it + 1}" },
    )
    private val chapters = listOf(
        TextChapter(null, listOf("Intro \"con\" comillas")),
        TextChapter("Capítulo 1", listOf("A < B & C")),
    )

    @Test
    fun `mimetype goes first and uncompressed`() {
        val zip = ByteArrayOutputStream().also { writeEpub(buildEpubEntries(info, chapters), it) }.toByteArray()
        ZipInputStream(ByteArrayInputStream(zip)).use { input ->
            val first = input.nextEntry
            assertEquals("mimetype", first.name)
            assertEquals(ZipEntry.STORED, first.method)
            assertEquals("application/epub+zip", input.readBytes().toString(Charsets.UTF_8))
        }
        // El nombre empieza en el byte 30 de la cabecera local: lo que comprueban los lectores.
        assertEquals("mimetypeapplication/epub+zip", String(zip, 30, 28, Charsets.US_ASCII))
    }

    @Test
    fun `every xml file is well formed`() {
        val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        buildEpubEntries(info, chapters)
            .filter { it.path != "mimetype" }
            .forEach { entry -> parser.parse(ByteArrayInputStream(entry.content.toByteArray())) }
    }

    @Test
    fun `untitled chapters get the fallback title in the toc`() {
        val nav = buildEpubEntries(info, chapters).single { it.path == "OEBPS/nav.xhtml" }.content
        assertTrue(nav.contains(">Parte 1</a>"))
        assertTrue(nav.contains(">Capítulo 1</a>"))
    }

    @Test
    fun `spine follows the chapter order`() {
        val opf = buildEpubEntries(info, chapters).single { it.path == "OEBPS/content.opf" }.content
        assertTrue(opf.indexOf("idref=\"c1\"") < opf.indexOf("idref=\"c2\""))
        assertTrue(opf.contains("<dc:title>Mi &lt;novela&gt; &amp; cía</dc:title>"))
    }
}
