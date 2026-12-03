package com.twilighty.lmusic.presentation.screens.search.components

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GenreNameFilterTest {
    @Test
    fun `download site tags are junk`() {
        listOf(
            "(Mp3Mad.CoM)", "(RoyalJatt.Com)", "www.sensongs.com", "::Rorda.Com::",
            "www.singamda.net", "https://example.org", "Mp3Song", "DjPunjab.In", "songs.pk", "DownloadMing.SE",
        ).forEach { assertTrue(GenreNameFilter.isJunk(it), it) }
    }

    @Test
    fun `real genres are kept`() {
        listOf(
            "Malayalam", "Regional Indian", "Pop", "Hip-Hop/Rap", "R&B", "Lo-Fi", "Drum & Bass",
            "Indie Pop", "Soundtrack", "K-Pop", "Dance/Electronic", "", "Unknown",
        ).forEach { assertFalse(GenreNameFilter.isJunk(it), it) }
    }
}
