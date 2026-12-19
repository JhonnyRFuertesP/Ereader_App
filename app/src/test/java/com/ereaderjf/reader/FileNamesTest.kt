package com.ereaderjf.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class FileNamesTest {

    @Test
    fun titleFromFileName_removesLastExtension() {
        assertEquals(
            "Cien años de soledad",
            FileNames.titleFromFileName("Cien años de soledad.epub"),
        )
    }

    @Test
    fun titleFromFileName_keepsDotsInTheMiddle() {
        assertEquals(
            "novela.v01",
            FileNames.titleFromFileName("novela.v01.pdf"),
        )
    }

    @Test
    fun titleFromFileName_keepsNameWithoutExtension() {
        assertEquals(
            "libro_sin_extension",
            FileNames.titleFromFileName("libro_sin_extension"),
        )
    }

    @Test
    fun titleFromFileName_handlesTrailingDot() {
        assertEquals("libro", FileNames.titleFromFileName("libro."))
    }

    @Test
    fun titleFromFileName_returnsEmptyForNull() {
        assertEquals("", FileNames.titleFromFileName(null))
    }

    @Test
    fun titleFromFileName_returnsEmptyForBlankName() {
        assertEquals("", FileNames.titleFromFileName("   "))
    }

    @Test
    fun extensionFrom_prefersFileName() {
        assertEquals("epub", FileNames.extensionFrom("libro.EPUB", "application/pdf"))
        assertEquals("pdf", FileNames.extensionFrom("libro.pdf", "application/epub+zip"))
    }

    @Test
    fun extensionFrom_fallsBackToMimeType() {
        assertEquals("epub", FileNames.extensionFrom(null, "application/epub+zip"))
        assertEquals("pdf", FileNames.extensionFrom("sin_extension", "application/pdf"))
        assertEquals("cbz", FileNames.extensionFrom(null, "application/vnd.comicbook+zip"))
        assertEquals("cbz", FileNames.extensionFrom(null, "application/x-cbz"))
        assertEquals("txt", FileNames.extensionFrom(null, "text/plain"))
    }

    @Test
    fun extensionFrom_ignoresLongOrInvalidSuffixes() {
        assertEquals("pdf", FileNames.extensionFrom("libro.verylongextension", "application/pdf"))
        assertEquals("bin", FileNames.extensionFrom("libro.", null))
    }

    @Test
    fun extensionFrom_returnsBinWhenNothingIsKnown() {
        assertEquals("bin", FileNames.extensionFrom(null, null))
    }

    @Test
    fun isPlainText_byExtensionOrMime() {
        assertEquals(true, FileNames.isPlainText("txt", null))
        assertEquals(true, FileNames.isPlainText("bin", "text/plain; charset=utf-8"))
        assertEquals(false, FileNames.isPlainText("epub", "application/epub+zip"))
    }
}
