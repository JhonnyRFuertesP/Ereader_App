package com.ereaderjf.ui.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderTapListenerTest {

    @Test
    fun `exact limits count as center`() {
        assertTrue(isCenterTap(100.0, 300.0))
        assertTrue(isCenterTap(200.0, 300.0))
    }

    @Test
    fun `middle is center`() {
        assertTrue(isCenterTap(150.0, 300.0))
    }

    @Test
    fun `just outside the limits is edge`() {
        assertFalse(isCenterTap(99.999, 300.0))
        assertFalse(isCenterTap(200.001, 300.0))
    }

    @Test
    fun `screen borders are edge`() {
        assertFalse(isCenterTap(0.0, 300.0))
        assertFalse(isCenterTap(300.0, 300.0))
    }

    /**
     * Con anchos que no son múltiplo de 3, el límite no es un número "bonito".
     * Se calcula igual que DirectionalNavigationAdapter para comprobar que en
     * ese mismo valor gana el centro.
     */
    @Test
    fun `adapter limits are center for widths not divisible by three`() {
        for (width in listOf(1000.0, 1081.0, 1439.0, 2560.0)) {
            val adapterEdge = maxOf(MINIMUM_EDGE_SIZE, EDGE_THRESHOLD_PERCENT * width)
            assertTrue("left limit, width=$width", isCenterTap(adapterEdge, width))
            assertTrue("right limit, width=$width", isCenterTap(width - adapterEdge, width))
        }
    }

    /** Ningún punto queda sin atender: o es centro o es borde para el adapter. */
    @Test
    fun `every point is either center or adapter edge`() {
        val width = 1081.0
        val edge = maxOf(MINIMUM_EDGE_SIZE, EDGE_THRESHOLD_PERCENT * width)
        var x = 0.0
        while (x <= width) {
            val adapterHandles = x in 0.0..edge || x in (width - edge)..width
            assertTrue("x=$x", isCenterTap(x, width) || adapterHandles)
            x += 0.5
        }
    }
}
