package com.example

import com.example.system.formatRemainingUntil
import com.example.ui.components.parseCompactTimeOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Local unit tests for pure time and alarm formatting logic.
 */
class ExampleUnitTest {
    @Test
    fun formatRemainingUntil_underOneMinute() {
        val now = 1_000_000L
        val res = formatRemainingUntil(now + 45_000L, now)
        assertEquals("< 1 dk", res.shortText)
        assertEquals("1 dakikadan az süre sonra çalacak", res.longText)
    }

    @Test
    fun formatRemainingUntil_roundsUpAtOrAboveSixtySeconds() {
        val now = 1_000_000L
        val res = formatRemainingUntil(now + 61_000L, now)
        assertEquals("2 dk", res.shortText)
        assertEquals("2 dakika sonra çalacak", res.longText)
    }

    @Test
    fun formatRemainingUntil_hoursAndMinutes() {
        val now = 1_000_000L
        val diff = (3L * 3600L + 5L * 60L) * 1000L
        val res = formatRemainingUntil(now + diff, now)
        assertEquals("3 sa 5 dk", res.shortText)
        assertEquals("3 saat 5 dakika sonra çalacak", res.longText)
    }

    @Test
    fun formatRemainingUntil_includesDaysWhenOver24Hours() {
        val now = 1_000_000L
        val diff = ((2L * 24L + 4L) * 3600L + 15L * 60L) * 1000L
        val res = formatRemainingUntil(now + diff, now)
        assertEquals("2 gün 4 sa 15 dk", res.shortText)
        assertEquals("2 gün 4 saat 15 dakika sonra çalacak", res.longText)
    }

    @Test
    fun parseCompactTimeOrNull_validAndInvalidCases() {
        assertEquals(7 to 30, parseCompactTimeOrNull("0730"))
        assertEquals(0 to 0, parseCompactTimeOrNull("0000"))
        assertEquals(23 to 59, parseCompactTimeOrNull("2359"))
        assertNull(parseCompactTimeOrNull("2400"))
        assertNull(parseCompactTimeOrNull("1260"))
        assertNull(parseCompactTimeOrNull(""))
    }
}
