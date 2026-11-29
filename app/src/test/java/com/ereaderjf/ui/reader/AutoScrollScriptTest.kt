package com.ereaderjf.ui.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AutoScrollScriptTest {

    /** Con el teléfono en español, "%.3f" daría "8,500" y el JS no funcionaría. */
    @Test
    fun `speed is written with a dot even in a comma locale`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-ES"))
            val script = autoScrollStartScript(8.5)
            assertTrue(script.contains("var speed = 8.500;"))
            assertFalse(script.contains("8,500"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `script uses real frame time and accumulates fractions`() {
        val script = autoScrollStartScript(8.0)
        assertTrue("usa el tiempo entre fotogramas", script.contains("var dt = Math.min(time - last, 100);"))
        assertTrue("acumula la fracción", script.contains("carry += speed * dt / 1000;"))
        assertTrue("solo desplaza píxeles enteros", script.contains("if (whole >= 1)"))
    }

    @Test
    fun `script stops a previous loop and rests so readium can report the position`() {
        val script = autoScrollStartScript(20.0)
        assertTrue(script.contains("if (previous) previous.stop();"))
        assertTrue(script.contains("restMs = $AUTO_SCROLL_REST_MS"))
        // Readium publica la posición tras 100 ms sin scroll: el descanso debe superarlo.
        assertTrue(AUTO_SCROLL_REST_MS > 100)
    }
}
