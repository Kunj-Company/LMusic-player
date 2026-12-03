package com.twilighty.lmusic.data.model

import com.twilighty.lmusic.data.service.player.REMOTE_MEDIA_SCHEMES

/**
 * True when the song is a file on this phone (added music or a YouTube Music / JioSaavn
 * download), so it plays with no network. Home's "Your mix" and Daily mix only use these.
 */
val Song.isPlayableOffline: Boolean
    get() = OfflineSongFilter.isPlayableOffline(this)

/**
 * The one rule for "local only" mixes: no cloud id, a local source type, and a URI that is a
 * file or a MediaStore/SAF document. Streams (`ytmusic://`, `jiosaavn://`, `telegram://`, …),
 * web URLs and local proxy URLs (`http://127.0.0.1:…`) are rejected.
 */
object OfflineSongFilter {

    private val REMOTE_SCHEMES: Set<String> = REMOTE_MEDIA_SCHEMES + setOf("http", "https")
    private val LOCAL_SCHEMES: Set<String> = setOf("content", "file")

    fun isPlayableOffline(song: Song): Boolean {
        if (!LibrarySourceFilter.isLocal(song)) return false
        val uri = song.contentUriString.trim()
        if (uri.isEmpty()) return false
        if (uri.startsWith("/")) return true
        val scheme = uri.substringBefore(':', missingDelimiterValue = "").lowercase()
        if (scheme.isEmpty() || scheme in REMOTE_SCHEMES) return false
        return scheme in LOCAL_SCHEMES
    }

    fun filter(songs: List<Song>): List<Song> = songs.filter(::isPlayableOffline)
}
