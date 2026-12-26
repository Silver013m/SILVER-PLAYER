package com.silver.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineCatalogTest {

    @Test
    fun acceptsValidHttpsRadioStreams() {
        assertTrue(isSecureStreamUrl("https://radio.example.com/live.mp3"))
        assertTrue(isSecureStreamUrl("HTTPS://radio.example.com/stream"))
    }

    @Test
    fun rejectsCleartextAndNonHttpSchemes() {
        assertFalse(isSecureStreamUrl("http://radio.example.com/live.mp3"))
        assertFalse(isSecureStreamUrl("ftp://radio.example.com/live.mp3"))
    }

    @Test
    fun rejectsMalformedOrHostlessUrls() {
        assertFalse(isSecureStreamUrl(""))
        assertFalse(isSecureStreamUrl("https:///live.mp3"))
        assertFalse(isSecureStreamUrl("not a URL"))
        assertFalse(isSecureStreamUrl("/relative/stream"))
    }
}
