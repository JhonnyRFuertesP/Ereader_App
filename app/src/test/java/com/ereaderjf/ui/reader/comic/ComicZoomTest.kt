package com.ereaderjf.ui.reader.comic

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ComicZoomTest {

    private val size = IntSize(1000, 2000)

    @Test
    fun `without zoom there is no offset`() {
        assertEquals(Offset.Zero, clampOffset(Offset(300f, -50f), 1f, size))
    }

    @Test
    fun `offset stays inside the enlarged page`() {
        // A 2× sobresale media página por cada lado: 500 en x y 1000 en y.
        assertEquals(Offset(500f, -1000f), clampOffset(Offset(900f, -5000f), 2f, size))
        assertEquals(Offset(-200f, 300f), clampOffset(Offset(-200f, 300f), 2f, size))
    }

    @Test
    fun `an invalid offset goes back to the center`() {
        assertEquals(Offset.Zero, clampOffset(Offset(Float.NaN, 10f), 2f, size))
    }
}
