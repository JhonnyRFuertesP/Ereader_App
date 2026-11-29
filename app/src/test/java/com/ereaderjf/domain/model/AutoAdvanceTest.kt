package com.ereaderjf.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoAdvanceTest {

    // --- Velocidad -------------------------------------------------------------

    @Test
    fun `speed levels are clamped to 1 to 10`() {
        assertEquals(1, AutoAdvanceSpeed.normalize(-3))
        assertEquals(1, AutoAdvanceSpeed.normalize(0))
        assertEquals(7, AutoAdvanceSpeed.normalize(7))
        assertEquals(10, AutoAdvanceSpeed.normalize(42))
    }

    @Test
    fun `scroll speed goes from 8 to 60 pixels per second`() {
        assertEquals(8.0, AutoAdvanceSpeed.scrollPixelsPerSecond(1), 1e-9)
        assertEquals(60.0, AutoAdvanceSpeed.scrollPixelsPerSecond(10), 1e-9)
    }

    @Test
    fun `page interval goes from 60 to 6 seconds`() {
        assertEquals(60.0, AutoAdvanceSpeed.secondsPerPage(1), 1e-9)
        assertEquals(6.0, AutoAdvanceSpeed.secondsPerPage(10), 1e-9)
    }

    @Test
    fun `higher level is always faster`() {
        for (level in 1 until 10) {
            assertTrue(AutoAdvanceSpeed.scrollPixelsPerSecond(level + 1) > AutoAdvanceSpeed.scrollPixelsPerSecond(level))
            assertTrue(AutoAdvanceSpeed.secondsPerPage(level + 1) < AutoAdvanceSpeed.secondsPerPage(level))
        }
    }

    @Test
    fun `out of range levels use the limits`() {
        assertEquals(AutoAdvanceSpeed.scrollPixelsPerSecond(1), AutoAdvanceSpeed.scrollPixelsPerSecond(-5), 1e-9)
        assertEquals(AutoAdvanceSpeed.secondsPerPage(10), AutoAdvanceSpeed.secondsPerPage(99), 1e-9)
    }

    /** El nivel 1 avanza menos de 1 px por fotograma a 60 fps: por eso el JS acumula. */
    @Test
    fun `slowest level moves less than one pixel per frame at 60 fps`() {
        assertTrue(AutoAdvanceSpeed.scrollPixelsPerSecond(1) / 60 < 1.0)
    }

    // --- Modo ------------------------------------------------------------------

    @Test
    fun `mode depends on format and scroll`() {
        assertEquals(AutoAdvanceMode.SMOOTH_SCROLL, AutoAdvanceMode.from(isPdf = false, isScrollingEpub = true))
        assertEquals(AutoAdvanceMode.PAGE_INTERVAL, AutoAdvanceMode.from(isPdf = false, isScrollingEpub = false))
        // PDF sin visor vertical utilizable: por páginas, aunque "desplace".
        assertEquals(AutoAdvanceMode.PAGE_INTERVAL, AutoAdvanceMode.from(isPdf = true, isScrollingEpub = true))
    }

    @Test
    fun `vertical pdf scrolls smoothly and horizontal pdf goes by pages`() {
        assertEquals(
            AutoAdvanceMode.PDF_SMOOTH_SCROLL,
            AutoAdvanceMode.from(isPdf = true, isScrollingEpub = false, isVerticalPdf = true),
        )
        assertEquals(
            AutoAdvanceMode.PAGE_INTERVAL,
            AutoAdvanceMode.from(isPdf = true, isScrollingEpub = false, isVerticalPdf = false),
        )
        // "Vertical" solo cuenta en PDF.
        assertEquals(
            AutoAdvanceMode.PAGE_INTERVAL,
            AutoAdvanceMode.from(isPdf = false, isScrollingEpub = false, isVerticalPdf = true),
        )
    }

    // --- Máquina de estados ----------------------------------------------------

    private val pauseEvents = AutoAdvanceEvent.entries - AutoAdvanceEvent.PLAY_PRESSED

    @Test
    fun `play starts and hides the controls`() {
        val t = autoAdvanceTransition(isPlaying = false, AutoAdvanceEvent.PLAY_PRESSED)
        assertTrue(t.isPlaying)
        assertTrue(t.hideControls)
        assertFalse(t.saveNow)
    }

    @Test
    fun `only play resumes`() {
        for (event in pauseEvents) {
            assertFalse("$event", autoAdvanceTransition(isPlaying = false, event).isPlaying)
        }
    }

    @Test
    fun `every other event pauses and saves the position`() {
        for (event in pauseEvents) {
            val t = autoAdvanceTransition(isPlaying = true, event)
            assertFalse("$event", t.isPlaying)
            assertTrue("$event", t.saveNow)
        }
    }

    @Test
    fun `tap while playing only pauses and shows the controls`() {
        val t = autoAdvanceTransition(isPlaying = true, AutoAdvanceEvent.TAP)
        assertFalse(t.isPlaying)
        assertTrue(t.consumeTap)
        assertTrue(t.showControls)
    }

    @Test
    fun `tap while paused is a normal tap`() {
        val t = autoAdvanceTransition(isPlaying = false, AutoAdvanceEvent.TAP)
        assertEquals(AutoAdvanceTransition(isPlaying = false), t)
        assertFalse(t.consumeTap)
    }

    @Test
    fun `drag pauses without consuming so manual scrolling works`() {
        val t = autoAdvanceTransition(isPlaying = true, AutoAdvanceEvent.DRAG)
        assertFalse(t.isPlaying)
        assertFalse(t.consumeTap)
        assertFalse(t.showControls)
    }

    @Test
    fun `events while paused have no side effects`() {
        for (event in pauseEvents) {
            assertEquals("$event", AutoAdvanceTransition(isPlaying = false), autoAdvanceTransition(false, event))
        }
    }

    @Test
    fun `save policy samples less often than it debounces`() {
        assertTrue(PositionSavePolicy.SAMPLE_WHILE_PLAYING_MS > PositionSavePolicy.DEBOUNCE_MS)
    }

    // --- Espera al final del capítulo ------------------------------------------

    @Test
    fun `end of chapter dwell is the time to read one screen`() {
        // 800 px visibles a 20 px/s = 40 s.
        assertEquals(40_000L, AutoAdvanceSpeed.endOfChapterDwellMs(800.0, 20.0))
    }

    @Test
    fun `end of chapter dwell is kept between 1 and 60 seconds`() {
        assertEquals(60_000L, AutoAdvanceSpeed.endOfChapterDwellMs(800.0, 8.0))
        assertEquals(1_000L, AutoAdvanceSpeed.endOfChapterDwellMs(10.0, 60.0))
        assertEquals(1_000L, AutoAdvanceSpeed.endOfChapterDwellMs(Double.NaN, 20.0))
        assertEquals(1_000L, AutoAdvanceSpeed.endOfChapterDwellMs(800.0, 0.0))
    }

    // --- PDF vertical: paso por fotograma --------------------------------------

    @Test
    fun `slowest speed at 60 fps accumulates until a whole pixel`() {
        val speed = AutoAdvanceSpeed.scrollPixelsPerSecond(1) // 8 px/s
        var carry = 0.0
        val moves = mutableListOf<Int>()
        repeat(60) {
            val step = scrollStep(carry, speed, dtMs = 1000.0 / 60)
            moves += step.pixels
            carry = step.carry
        }
        // Nunca más de 1 px por fotograma, y ninguno se pierde: lo movido más
        // la fracción pendiente es 8 px en 1 s. (60 × 1000/60 ms da 7,999… en
        // coma flotante: el octavo píxel sale en el fotograma siguiente.)
        assertTrue(moves.all { it in 0..1 })
        assertEquals(8.0, moves.sum() + carry, 1e-9)
        assertTrue(moves.sum() >= 7)
    }

    @Test
    fun `total distance matches speed times real elapsed time`() {
        // Fotogramas irregulares (16, 33, 8 ms…), como en un teléfono real.
        val frames = listOf(16.0, 33.0, 8.0, 16.0, 50.0, 16.0, 16.0, 45.0)
        var carry = 0.0
        var moved = 0
        for (dt in frames) {
            val step = scrollStep(carry, 30.0, dt)
            moved += step.pixels
            carry = step.carry
        }
        assertEquals(30.0 * frames.sum() / 1000, moved + carry, 1e-9)
    }

    @Test
    fun `long frames are capped to avoid a jump`() {
        // 2 s parado (p. ej. el sistema congeló la app) cuenta como 100 ms.
        assertEquals(6, scrollStep(0.0, 60.0, dtMs = 2000.0).pixels)
        assertEquals(0, scrollStep(0.0, 60.0, dtMs = Double.NaN).pixels)
        assertEquals(0, scrollStep(0.0, 60.0, dtMs = -5.0).pixels)
    }

    // --- PDF vertical: final del documento -------------------------------------

    @Test
    fun `pdf end is detected when it cannot move or is at the bottom`() {
        assertTrue(pdfScrollEnded(-5000.0, -5000.0, requestedPx = 1, positionOffset = 0.98f))
        assertTrue(pdfScrollEnded(-5000.0, -5001.0, requestedPx = 1, positionOffset = 1f))
        assertFalse(pdfScrollEnded(-5000.0, -5001.0, requestedPx = 1, positionOffset = 0.5f))
        // En un documento de 2,5 M px, 0,9995 aún son ~1250 px: no es el final.
        assertFalse(pdfScrollEnded(-2_498_000.0, -2_498_001.0, requestedPx = 1, positionOffset = 0.9995f))
        // Sin pedir movimiento (fracción aún < 1 px) no es el final.
        assertFalse(pdfScrollEnded(-5000.0, -5000.0, requestedPx = 0, positionOffset = 0.5f))
    }

    // --- PDF vertical: movimiento del usuario ----------------------------------

    @Test
    fun `small rounding differences are not user movement`() {
        assertFalse(movedByUser(expectedOffsetPx = -1200.0, actualOffsetPx = -1201.5))
    }

    @Test
    fun `a real drag is detected`() {
        assertTrue(movedByUser(expectedOffsetPx = -1200.0, actualOffsetPx = -1260.0))
        assertTrue(movedByUser(expectedOffsetPx = -1200.0, actualOffsetPx = -1150.0))
    }

    /**
     * Documento muy largo (≈ 5000 páginas, 12 millones de px): a esa
     * magnitud un `Float` solo distingue de 1 en 1 px y el paso por
     * `setPositionOffset` añade unos píxeles más. Eso no debe pausar; un
     * arrastre de verdad sí.
     */
    @Test
    fun `very long documents tolerate float rounding but still detect drags`() {
        val expected = -12_000_000.0
        val roundedByFloat = expected.toFloat().toDouble() // como lo guarda el visor
        assertFalse(movedByUser(expected, roundedByFloat))
        assertFalse(movedByUser(expected, expected - 8.0))
        assertTrue(movedByUser(expected, expected - 80.0))
    }
}
