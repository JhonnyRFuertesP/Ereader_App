package com.ereaderjf.reader.txt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextBookTest {

    @Test
    fun `chapter headings are detected`() {
        listOf(
            "Capítulo 1", "CAPITULO IV: El regreso", "Chapter 12 - The End", "Capítulo uno",
            "Parte 2", "Prólogo", "Epílogo: años después", "Prologue", "Cap. 7",
        ).forEach { assertTrue(it, isChapterHeading(it)) }
    }

    @Test
    fun `ordinary sentences are not headings`() {
        listOf(
            "Parte de mí quería irse.", "Capítulos enteros se perdieron.", "El capítulo 3 empieza aquí",
            "Capítulo 1 " + "muy largo ".repeat(10), "",
        ).forEach { assertFalse(it, isChapterHeading(it)) }
    }

    @Test
    fun `one paragraph per line in web novels`() {
        val text = "Primera línea.\nSegunda línea.\n\nTercera línea."
        assertEquals(listOf("Primera línea.", "Segunda línea.", "Tercera línea."), paragraphsOf(text))
    }

    @Test
    fun `hard wrapped blocks are joined into paragraphs`() {
        val line1 = "Era una noche oscura y fría, y el viento soplaba sin parar"
        val line2 = "Nadie en el pueblo sabía nada de él desde hacía muchos años"
        val text = "$line1\nsobre el valle.\n\n$line2\ny nadie preguntaba.\n"
        assertEquals(
            listOf("$line1 sobre el valle.", "$line2 y nadie preguntaba."),
            paragraphsOf(text),
        )
    }

    @Test
    fun `text is split at headings and the intro keeps no title`() {
        val text = "Dedicatoria.\nCapítulo 1\nUno.\nCapítulo 2\nDos.\nMás dos."
        val chapters = splitTextBook(text)
        assertEquals(3, chapters.size)
        assertNull(chapters[0].title)
        assertEquals(listOf("Dedicatoria."), chapters[0].paragraphs)
        assertEquals("Capítulo 1", chapters[1].title)
        assertEquals(listOf("Dos.", "Más dos."), chapters[2].paragraphs)
    }

    @Test
    fun `without enough headings the text is chunked`() {
        val paragraph = "x".repeat(1000)
        val text = (1..100).joinToString("\n") { paragraph }
        val chapters = splitTextBook(text)
        assertTrue(chapters.size > 1)
        assertTrue(chapters.all { it.title == null })
        assertEquals(100, chapters.sumOf { it.paragraphs.size })
    }

    @Test
    fun `empty text has no chapters`() {
        assertTrue(splitTextBook(" \n\n ").isEmpty())
    }
}
