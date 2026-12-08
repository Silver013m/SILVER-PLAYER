package com.silver.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SmartLyricsParserTest {

    @Test
    fun parsesMultipleTimestampsForOneLine() {
        assertEquals(
            listOf(
                LyricLine(12_000L, "Same words"),
                LyricLine(15_500L, "Same words")
            ),
            parseLrc("[00:12.00][00:15.50]Same words")
        )
    }

    @Test
    fun parsesFractionalSecondsAndSortsLines() {
        assertEquals(
            listOf(
                LyricLine(1_100L, "first"),
                LyricLine(2_120L, "second"),
                LyricLine(3_123L, "third")
            ),
            parseLrc("[00:03.123]third\n[00:02.12]second\n[00:01.1]first")
        )
    }

    @Test
    fun ignoresInvalidSecondsAndMetadataLines() {
        assertEquals(
            listOf(LyricLine(5_000L, "valid")),
            parseLrc("[ar:Artist]\n[offset:+500]\n[00:61.00]invalid\n[00:05]valid")
        )
    }

    @Test
    fun returnsEmptyListWhenNoTimedLyricsExist() {
        assertEquals(emptyList<LyricLine>(), parseLrc("Artist: Example\nNo timestamps here"))
    }
}
