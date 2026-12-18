package com.ereaderjf.ui.reader.pdfx

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfxCompatibilityTest {

    @Test
    fun `needs android 12 and extension 13`() {
        assertTrue(PdfxCompatibility.isSupported(sdkInt = 31, extensionS = 13))
        assertTrue(PdfxCompatibility.isSupported(sdkInt = 35, extensionS = 18))
    }

    @Test
    fun `older android or extension falls back to readium`() {
        assertFalse(PdfxCompatibility.isSupported(sdkInt = 30, extensionS = 13))
        assertFalse(PdfxCompatibility.isSupported(sdkInt = 31, extensionS = 12))
        assertFalse(PdfxCompatibility.isSupported(sdkInt = 34, extensionS = null))
        assertFalse(PdfxCompatibility.isSupported(sdkInt = 28, extensionS = null))
    }
}
