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
        // PDF siempre por páginas, aunque su visor "desplace".
        assertEquals(AutoAdvanceMode.PAGE_INTERVAL, AutoAdvanceMode.from(isPdf = true, isScrollingEpub = true))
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
}
