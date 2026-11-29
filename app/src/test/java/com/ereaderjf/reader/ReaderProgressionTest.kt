package com.ereaderjf.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderProgressionTest {

    @Test
    fun progressToPercent_roundsToNearestInteger() {
        assertEquals(0, progressToPercent(0f))
        assertEquals(37, progressToPercent(0.37f))
        assertEquals(38, progressToPercent(0.375f))
        assertEquals(100, progressToPercent(1f))
    }

    @Test
    fun progressToPercent_clampsOutOfRangeValues() {
        assertEquals(0, progressToPercent(-0.5f))
        assertEquals(100, progressToPercent(1.5f))
    }

    @Test
    fun progressToPercent_returnsZeroForInvalidFloat() {
        assertEquals(0, progressToPercent(Float.NaN))
        assertEquals(0, progressToPercent(Float.POSITIVE_INFINITY))
    }

    @Test
    fun totalProgressionToPercent_handlesNullAndInvalidValues() {
        assertEquals(0, totalProgressionToPercent(null))
        assertEquals(0, totalProgressionToPercent(Double.NaN))
        assertEquals(37, totalProgressionToPercent(0.37))
        assertEquals(100, totalProgressionToPercent(1.0))
    }

    @Test
    fun decodeOrNull_returnsNullForNullOrBlankJson() {
        assertNull(decodeOrNull(null) { "decoded" })
        assertNull(decodeOrNull("") { "decoded" })
        assertNull(decodeOrNull("   ") { "decoded" })
    }

    @Test
    fun decodeOrNull_returnsNullWhenDecoderThrows() {
        assertNull(
            decodeOrNull("not json") { throw IllegalArgumentException("JSON inválido") },
        )
    }

    @Test
    fun decodeOrNull_returnsNullWhenDecoderReturnsNull() {
        assertNull(decodeOrNull("{}") { null })
    }

    @Test
    fun decodeOrNull_returnsDecodedValue() {
        assertEquals("locator", decodeOrNull("""{"href":"chapter1"}""") { "locator" })
    }
}
