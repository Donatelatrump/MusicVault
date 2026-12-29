package com.musicvault.app.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderStreamPolicyTest {
    @Test fun cacheKeyPrefersTrackIdThenYoutubeUrlThenSearch() {
        assertEquals(
            "id:track-1",
            Providers.streamResolutionKey(" track-1 ", "https://youtu.be/abcdefghijk", "Song", "Artist")
        )
        assertEquals(
            "url:https://www.youtube.com/watch?v=abcdefghijk",
            Providers.streamResolutionKey("  ", " https://www.youtube.com/watch?v=abcdefghijk ", "Song", "Artist")
        )
        assertEquals(
            "search:song title|artist",
            Providers.streamResolutionKey(null, "https://example.com/not-youtube", "  Song Title ", " Artist ")
        )
    }

    @Test fun youtubeUrlAcceptsOnlyCanonicalYoutubeSchemesAndHosts() {
        assertEquals("https://youtu.be/abcdefghijk", Providers.youtubeUrl("  https://youtu.be/abcdefghijk "))
        assertEquals("https://youtube.com/watch?v=abcdefghijk", Providers.youtubeUrl("https://youtube.com/watch?v=abcdefghijk"))
        assertEquals("HTTPS://WWW.YOUTUBE.COM/watch?v=abcdefghijk", Providers.youtubeUrl("HTTPS://WWW.YOUTUBE.COM/watch?v=abcdefghijk"))
        assertNull(Providers.youtubeUrl("http://www.youtube.com/watch?v=abcdefghijk"))
        assertNull(Providers.youtubeUrl("https://youtube.com.evil.example/watch?v=abcdefghijk"))
        assertNull(Providers.youtubeUrl("https://evil-youtu.be/abcdefghijk"))
        assertNull(Providers.youtubeUrl(null))
    }

    @Test fun mimeMappingCoversEverySupportedExtension() {
        val expected = mapOf(
            "mp3" to "audio/mpeg",
            "m4a" to "audio/mp4",
            "aac" to "audio/aac",
            "ogg" to "audio/ogg",
            "opus" to "audio/ogg",
            "webm" to "audio/webm",
            "wav" to "audio/wav",
            "flac" to "audio/flac",
            "unknown" to "audio/mpeg"
        )
        expected.forEach { (ext, mime) -> assertEquals(mime, Providers.mimeFor(ext)) }
    }
}
