package com.musicvault.app.catalog

import java.text.Normalizer
import java.util.Locale

/**
 * Decides when a search query names an artist, so search can open the artist
 * profile inline instead of a song list. Matches ignore case, spacing,
 * punctuation, accents and a leading "The".
 */
internal object ArtistSearchMatcher {
    private val diacritics = Regex("\\p{M}+")
    private val nonAlphanumeric = Regex("[^a-z0-9]")

    private fun normalize(value: String): String {
        val folded = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(diacritics, "")
            .lowercase(Locale.ROOT)
        return folded.replace(nonAlphanumeric, "")
    }

    private fun nameKeys(name: String): List<String> {
        val full = normalize(name)
        if (full.isEmpty()) return emptyList()
        val withoutThe = full.removePrefix("the").takeIf { it.length >= 3 && it != full }
        return if (withoutThe != null) listOf(full, withoutThe) else listOf(full)
    }

    fun bestMatch(query: String, candidates: List<CatalogArtist>): CatalogArtist? {
        val q = normalize(query)
        if (q.length < 3) return null
        candidates.firstOrNull { artist -> nameKeys(artist.name).any { it == q } }?.let { return it }
        if (q.length < 4) return null
        return candidates.firstOrNull { artist -> nameKeys(artist.name).any { it.startsWith(q) } }
    }
}
