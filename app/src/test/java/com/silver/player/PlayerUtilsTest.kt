package com.silver.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerUtilsTest {

    @Test
    fun formatsShortTracksAsMinutesAndSeconds() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("01:05", formatDuration(65_000L))
        assertEquals("59:59", formatDuration(3_599_000L))
    }

    @Test
    fun formatsLongTracksWithHours() {
        assertEquals("1:00:00", formatDuration(3_600_000L))
        assertEquals("2:03:04", formatDuration(7_384_000L))
    }

    @Test
    fun formatsNegativeDurationAsZero() {
        assertEquals("00:00", formatDuration(-1L))
    }
}
