package com.twilighty.lmusic.presentation.screens.search.components

/**
 * Some downloaded files carry the download site in the genre tag ("(Mp3Mad.CoM)",
 * "www.sensongs.com", "::Rorda.Com::"). Those are not genres, so the Search browse page hides
 * them. The songs themselves are untouched and still appear everywhere else.
 */
object GenreNameFilter {
    private val siteLike = Regex(
        """(?i)(https?://|www\.|\bmp3\b|mp3[a-z]|\b[a-z][\w-]{2,}\.[a-z]{2,6}\b)"""
    )

    fun isJunk(name: String?): Boolean {
        val n = name?.trim().orEmpty()
        if (n.isEmpty()) return false
        return siteLike.containsMatchIn(n)
    }
}
