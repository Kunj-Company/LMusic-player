package com.twilighty.lmusic.data.service.player

/**
 * URI schemes of streamed songs that [DualPlayerEngine.resolveCloudUri] turns into a
 * playable URL (usually a local proxy). Every place that pre-resolves songs uses this
 * one set, so a new source cannot be missed in one of them.
 */
val REMOTE_MEDIA_SCHEMES: Set<String> = setOf(
    "telegram",
    "netease",
    "qqmusic",
    "navidrome",
    "jellyfin",
    "gdrive",
    "ytmusic",
    "jiosaavn",
)
