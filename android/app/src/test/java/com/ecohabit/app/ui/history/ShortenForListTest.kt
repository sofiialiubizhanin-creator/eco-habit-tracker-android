package com.ecohabit.app.ui.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortenForListTest {

    @Test
    fun shortText_isUnchanged() {
        assertEquals("Cycled to work", shortenForList("Cycled to work"))
    }

    @Test
    fun longText_isCutWithEllipsis() {
        val long = "Took a 5-minute shower instead of a bath and also turned off the water while soaping"
        val short = shortenForList(long)
        assertEquals(LIST_TEXT_MAX_LENGTH, short.length)
        assertTrue(short.endsWith("…"))
        assertTrue(long.startsWith(short.dropLast(1)))
    }

    @Test
    fun newlinesAndSpaces_becomeOneLine() {
        assertEquals("Line one line two", shortenForList("  Line one\n\n  line   two  "))
    }

    @Test
    fun exactlyMaxLength_isUnchanged() {
        val text = "a".repeat(LIST_TEXT_MAX_LENGTH)
        assertEquals(text, shortenForList(text))
    }

    @Test
    fun distance_isShownWithoutTrailingZeros() {
        assertEquals("2", formatKm(2.0))
        assertEquals("2.5", formatKm(2.5))
        assertEquals("12.75", formatKm(12.75))
    }
}
