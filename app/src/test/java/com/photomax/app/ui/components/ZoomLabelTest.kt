package com.photomax.app.ui.components

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomLabelTest {

    private val systemLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(systemLocale)

    @Test
    fun usesACommaInAnySystemLanguage() {
        for (language in listOf("es-ES", "es-MX", "en-US", "ar-EG", "hi-IN")) {
            Locale.setDefault(Locale.forLanguageTag(language))
            assertEquals(language, "2,4", formatZoom(2.4f))
        }
    }

    @Test
    fun roundsToOneDecimal() {
        assertEquals("1,0", formatZoom(0.96f))
        assertEquals("0,6", formatZoom(0.6f))
        assertEquals("100,0", formatZoom(100f))
    }
}
