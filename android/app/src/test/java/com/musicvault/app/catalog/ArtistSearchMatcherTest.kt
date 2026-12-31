package com.musicvault.app.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtistSearchMatcherTest {
    private fun artist(id: String, name: String) = CatalogArtist(id, name)

    @Test fun matchesNameWithoutSpacesAndCase() {
        val badBunny = artist("1", "Bad Bunny")
        assertEquals(badBunny, ArtistSearchMatcher.bestMatch("badbunny", listOf(artist("2", "Bad Gyal"), badBunny)))
        assertEquals(badBunny, ArtistSearchMatcher.bestMatch("  Bad Bunny ", listOf(badBunny)))
    }

    @Test fun matchesIgnoringAccentsAndLeadingThe() {
        val weeknd = artist("1", "The Weeknd")
        assertEquals(weeknd, ArtistSearchMatcher.bestMatch("weeknd", listOf(artist("2", "Weekend"), weeknd)))
        assertEquals(artist("3", "Rosalía"), ArtistSearchMatcher.bestMatch("rosalia", listOf(artist("3", "Rosalía"))))
    }

    @Test fun acceptsUnambiguousPrefix() {
        val coldplay = artist("1", "Coldplay")
        assertEquals(coldplay, ArtistSearchMatcher.bestMatch("coldpl", listOf(coldplay)))
    }

    @Test fun rejectsShortOrUnrelatedQueries() {
        assertNull(ArtistSearchMatcher.bestMatch("ba", listOf(artist("1", "Bad Bunny"))))
        assertNull(ArtistSearchMatcher.bestMatch("despacito", listOf(artist("1", "Bad Bunny"))))
        assertNull(ArtistSearchMatcher.bestMatch("bad bunny song", listOf(artist("1", "Bad Bunny"))))
    }
}
