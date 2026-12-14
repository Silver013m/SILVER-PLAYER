package com.silver.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun crossfadeUsesEqualPowerGainsAtEndpointsAndMidpoint() {
        val start = calculateCrossfadeGains(0f)
        assertEquals(1f, start.outgoing, 0.0001f)
        assertEquals(0f, start.incoming, 0.0001f)

        val middle = calculateCrossfadeGains(0.5f)
        assertEquals(middle.outgoing, middle.incoming, 0.0001f)

        val end = calculateCrossfadeGains(1f)
        assertEquals(0f, end.outgoing, 0.0001f)
        assertEquals(1f, end.incoming, 0.0001f)
    }

    @Test
    fun crossfadeProgressTracksPlaybackSpeed() {
        assertEquals(1_000L, advanceCrossfadeElapsed(0L, 1_000L, 1f))
        assertEquals(2_000L, advanceCrossfadeElapsed(0L, 1_000L, 2f))
        assertEquals(500L, advanceCrossfadeElapsed(0L, 1_000L, 0.5f))
    }

    @Test
    fun crossfadeElapsedIgnoresNegativeDeltaAndHandlesInvalidSpeed() {
        assertEquals(250L, advanceCrossfadeElapsed(250L, -100L, 2f))
        assertEquals(1_250L, advanceCrossfadeElapsed(250L, 1_000L, Float.NaN))
        assertEquals(250L, advanceCrossfadeElapsed(250L, 1_000L, -1f))
    }

    @Test
    fun fftAnalyzerReturnsOneNormalizedLevelPerBar() {
        val silent = calculateFftLevels(ByteArray(1024))
        assertEquals(24, silent.size)
        assertEquals(0f, silent.maxOrNull() ?: -1f, 0.0001f)

        val signal = ByteArray(1024)
        signal[80] = 100
        signal[81] = 100
        val levels = calculateFftLevels(signal)
        assertEquals(24, levels.size)
        assertTrue(levels.any { it > 0f })
        assertTrue(levels.all { it in 0f..1f })
    }
}
