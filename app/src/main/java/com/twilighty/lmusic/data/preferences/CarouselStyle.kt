package com.twilighty.lmusic.data.preferences

object CarouselStyle {
    /**
     * One cover, no carousel: a horizontal swipe past a threshold changes the song, and every song
     * change zooms and blurs the old cover out and the new one in (like an iPhone app closing and
     * opening). The default.
     */
    const val ZOOM_BLUR = "zoom_blur"
    const val NO_PEEK = "no_peek"
    const val ONE_PEEK = "one_peek"
    const val TWO_PEEK = "two_peek"

    const val DEFAULT = ZOOM_BLUR
}
