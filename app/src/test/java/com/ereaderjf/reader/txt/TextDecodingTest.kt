package com.ereaderjf.reader.txt

import org.junit.Assert.assertEquals
import org.junit.Test

class TextDecodingTest {

    private val sample = "Capítulo 1\r\nÑandú, acción y pingüino."

    @Test
    fun `utf8 with and without bom`() {
        val expected = "Capítulo 1\nÑandú, acción y pingüino."
        assertEquals(expected, decodeText(sample.toByteArray(Charsets.UTF_8)))
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertEquals(expected, decodeText(bom + sample.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun `old windows text keeps its accents`() {
        assertEquals("Ñandú, acción", decodeText("Ñandú, acción".toByteArray(charset("windows-1252"))))
    }

    @Test
    fun `utf16 with bom and without bom`() {
        assertEquals("acción", decodeText("\uFEFFacción".toByteArray(Charsets.UTF_16LE)).removePrefix("\uFEFF"))
        assertEquals("acción y más", decodeText("acción y más".toByteArray(Charsets.UTF_16LE)))
        assertEquals("acción y más", decodeText("acción y más".toByteArray(Charsets.UTF_16BE)))
    }

    @Test
    fun `old mac line endings become newlines`() {
        assertEquals("a\nb", decodeText("a\rb".toByteArray()))
    }
}
