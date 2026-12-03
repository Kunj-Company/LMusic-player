package com.twilighty.lmusic.data.lyrics

import com.twilighty.lmusic.data.ytmusic.YouTubeMusicTimedLyricsParser

/**
 * YouTube Music's own lyrics for a YouTube song. They belong to the exact video being played, so
 * no title matching is involved; about half of the catalogue songs with lyrics have line times,
 * the rest only text.
 *
 * @param lyricsBrowseId the song's lyrics page id (MPLY…) from the `next` response, or null.
 * @param lyricsPage the raw lyrics page fetched as the mobile client.
 */
class YouTubeMusicLyricsSource(
    private val lyricsBrowseId: suspend (videoId: String) -> String?,
    private val lyricsPage: suspend (browseId: String) -> String,
) : SyncedLyricsSource {

    override val name: String = NAME

    override fun handles(query: LyricsQuery): Boolean = query.youTubeVideoId != null

    override suspend fun find(query: LyricsQuery): LyricsSourceResult? {
        val videoId = query.youTubeVideoId ?: return null
        val browseId = lyricsBrowseId(videoId) ?: return null
        val lyrics = YouTubeMusicTimedLyricsParser.parse(lyricsPage(browseId)) ?: return null
        return LyricsSourceResult(
            syncedLrc = lyrics.toLrc(),
            plain = lyrics.plainLines.joinToString("\n").takeIf { it.isNotBlank() },
            source = NAME,
        )
    }

    companion object {
        const val NAME = "ytmusic"
    }
}
