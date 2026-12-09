package com.silver.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartLyricsTest {

    @Test
    fun parsesSingleAndMultipleTimestamps() {
        val lyrics = parseLrc(
            "[00:02.50]Second line\n[00:01.00][00:03.25]Repeated line"
        )

        assertEquals(3, lyrics.size)
        assertEquals(LyricLine(1_000L, "Repeated line"), lyrics[0])
        assertEquals(LyricLine(2_500L, "Second line"), lyrics[1])
        assertEquals(LyricLine(3_250L, "Repeated line"), lyrics[2])
    }

    @Test
    fun normalizesShortFractionalTimestamps() {
        val lyrics = parseLrc("[00:12.5]Half second\n[00:13.05]Fifty ms")
        assertEquals(12_500L, lyrics[0].timeMs)
        assertEquals(13_050L, lyrics[1].timeMs)
    }

    @Test
    fun ignoresMalformedAndUntimedLines() {
        val lyrics = parseLrc(
            "Artist: Example\n[00:75.00]Invalid seconds\n[00:10.00]Valid"
        )
        assertEquals(1, lyrics.size)
        assertEquals("Valid", lyrics.single().text)
        assertTrue(lyrics.single().timeMs >= 0L)
    }
}
