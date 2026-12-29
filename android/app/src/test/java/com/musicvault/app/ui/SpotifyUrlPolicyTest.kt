package com.musicvault.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyUrlPolicyTest {
    @Test
    fun allowsOnlyHttpsSpotifyHosts() {
        assertTrue(isAllowedSpotifyUrl("https://accounts.spotify.com/login"))
        assertTrue(isAllowedSpotifyUrl("https://open.spotify.com/"))
        assertTrue(isAllowedSpotifyUrl("https://spotify.com/"))
        assertTrue(isAllowedSpotifyUrl("https://OPEN.SPOTIFY.COM/track/1"))
    }

    @Test
    fun blocksOtherHostsSchemesAndLookalikes() {
        assertFalse(isAllowedSpotifyUrl(null))
        assertFalse(isAllowedSpotifyUrl(""))
        assertFalse(isAllowedSpotifyUrl("http://open.spotify.com/"))
        assertFalse(isAllowedSpotifyUrl("javascript:alert(1)"))
        assertFalse(isAllowedSpotifyUrl("https://spotify.com.evil.example/"))
        assertFalse(isAllowedSpotifyUrl("https://evil-spotify.com/"))
        assertFalse(isAllowedSpotifyUrl("https://accounts.google.com/"))
    }
}
