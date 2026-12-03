package com.twilighty.lmusic.data.stream

/**
 * What the shared streaming dashboard needs from a catalog service's songs, playlists
 * and shelves. YouTube Music and JioSaavn models implement these.
 */
interface StreamingTrack {
    /** The service's own id for the song, unique within its catalog. */
    val key: String
    val title: String
    val artist: String
    val thumbnailUrl: String?
    /** Album name, blank when the service doesn't give one. */
    val albumName: String get() = ""
    /** Length in milliseconds, 0 when unknown. */
    val durationMs: Long get() = 0L
}

/** A playlist, album or artist that opens as its own page. */
interface StreamingCollection {
    val key: String
    val title: String
    val subtitle: String
    val thumbnailUrl: String?
    /** Only playlists and albums can be imported as LMusic playlists. */
    val importable: Boolean
    /** Artists are drawn round; playlists and albums square. */
    val isArtist: Boolean get() = !importable
    /** True for albums (as opposed to playlists and artists). */
    val isAlbum: Boolean get() = false
}

interface StreamingShelf<T : StreamingTrack, C : StreamingCollection> {
    val title: String
    val tracks: List<T>
    val playlists: List<C>
}
