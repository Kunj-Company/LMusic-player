package com.twilighty.lmusic.presentation.streaming

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twilighty.lmusic.data.stream.StreamingCollection
import com.twilighty.lmusic.data.stream.StreamingShelf
import com.twilighty.lmusic.data.stream.StreamingTrack
import com.twilighty.lmusic.presentation.components.ShimmerBox
import com.twilighty.lmusic.presentation.components.subcomps.PlayingEqIcon
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuAvatar
import com.twilighty.lmusic.presentation.yuyu.YuyuButton
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonSize
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuCoverCard
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuSectionHeader
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuSongRow
import com.twilighty.lmusic.presentation.yuyu.YuyuType

// Pieces of the shared streaming dashboard (YouTube Music and JioSaavn), on the Yuyu design system.

/** What a row or card can do with a song or collection, shared by every shelf on the screen. */
internal class StreamingRowActions<T : StreamingTrack, C : StreamingCollection>(
    private val currentSongIdProvider: () -> String?,
    private val isPlayingProvider: () -> Boolean,
    val songIdOf: (T) -> String,
    val play: (tracks: List<T>, start: T, queueName: String) -> Unit,
    val open: (C) -> Unit,
    val more: (T) -> Unit,
    val download: (T) -> Unit,
) {
    // Read where a row is built, so one instance lasts the whole screen: a song change or
    // play/pause then recomposes only the rows that show it, not every row holding these actions.
    val currentSongId: String? get() = currentSongIdProvider()
    val isPlaying: Boolean get() = isPlayingProvider()
}

/** Rows shown in a list shelf before "See all". */
private const val COLLAPSED_ROWS = 4

internal fun formatTrackDuration(ms: Long): String? {
    if (ms <= 0L) return null
    val seconds = ms / 1000
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

internal fun formatTotalDuration(ms: Long): String? {
    val minutes = (ms / 60_000L).toInt()
    return when {
        minutes <= 0 -> null
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

/**
 * Shelves as section headers with horizontal carousels: playlists and albums as cover
 * cards, artists round, songs as cover cards or (when [listMode] says so) a short list
 * that "See all" expands.
 */
internal fun <T : StreamingTrack, C : StreamingCollection> LazyListScope.streamingShelfItems(
    shelves: List<StreamingShelf<T, C>>,
    keyPrefix: String,
    fallbackTitle: String,
    expanded: SnapshotStateMap<String, Boolean>,
    actions: StreamingRowActions<T, C>,
    listMode: (StreamingShelf<T, C>) -> Boolean,
) {
    shelves.forEachIndexed { index, shelf ->
        // Keys include the shelf's index: untitled shelves can share items.
        val tracks = shelf.tracks.distinctBy { it.key }
        val collections = shelf.playlists.distinctBy { it.key }
        if (tracks.isEmpty() && collections.isEmpty()) return@forEachIndexed
        val shelfKey = "$keyPrefix-$index"
        val asList = listMode(shelf)
        val isExpanded = expanded[shelfKey] == true
        val canExpand = asList && tracks.size > COLLAPSED_ROWS
        val title = shelf.title.ifBlank {
            when {
                tracks.isNotEmpty() -> "Songs"
                collections.all { it.isArtist } -> "Artists"
                collections.all { it.isAlbum } -> "Albums"
                else -> "Playlists"
            }
        }
        item(key = "$shelfKey-header", contentType = "shelf-header") {
            YuyuSectionHeader(
                title = title,
                actionLabel = if (canExpand) (if (isExpanded) "Show less" else "See all") else null,
                onAction = { expanded[shelfKey] = !isExpanded },
                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
            )
        }
        if (collections.isNotEmpty()) {
            // A shelf can mix artists with playlists (search does this); give the artists their own
            // row so round artist cards don't sit under a "Playlists" title.
            val artists = collections.filter { it.isArtist }
            val others = collections.filterNot { it.isArtist }
            if (artists.isNotEmpty() && others.isNotEmpty()) {
                item(key = "$shelfKey-collections", contentType = "collection-row") {
                    CollectionCarousel(collections = others, keyPrefix = shelfKey, onOpen = actions.open)
                }
                item(key = "$shelfKey-artists-header", contentType = "shelf-header") {
                    YuyuSectionHeader(
                        title = "Artists",
                        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
                    )
                }
                item(key = "$shelfKey-artists", contentType = "collection-row") {
                    CollectionCarousel(collections = artists, keyPrefix = "$shelfKey-a", onOpen = actions.open)
                }
            } else {
                item(key = "$shelfKey-collections", contentType = "collection-row") {
                    CollectionCarousel(collections = collections, keyPrefix = shelfKey, onOpen = actions.open)
                }
            }
        }
        if (tracks.isNotEmpty()) {
            val queueName = shelf.title.ifBlank { fallbackTitle }
            if (asList) {
                val shown = if (canExpand && !isExpanded) tracks.take(COLLAPSED_ROWS) else tracks
                items(shown, key = { "$shelfKey-t-${it.key}" }, contentType = { "track-row" }) { track ->
                    val isCurrent = actions.currentSongId == actions.songIdOf(track)
                    StreamingTrackRow(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && actions.isPlaying,
                        onClick = { actions.play(tracks, track, queueName) },
                        onMore = { actions.more(track) },
                        onDownload = { actions.download(track) },
                    )
                }
            } else {
                item(key = "$shelfKey-tracks", contentType = "track-carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(tracks, key = { "$shelfKey-c-${it.key}" }) { track ->
                            YuyuCoverCard(
                                artModel = track.thumbnailUrl,
                                artKey = track.albumName.ifBlank { track.title },
                                title = track.title,
                                meta = track.artist,
                                highlighted = actions.currentSongId == actions.songIdOf(track),
                                onClick = { actions.play(tracks, track, queueName) },
                                onLongClick = { actions.more(track) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <C : StreamingCollection> CollectionCarousel(
    collections: List<C>,
    keyPrefix: String,
    onOpen: (C) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(collections, key = { "$keyPrefix-p-${it.key}" }) { collection ->
            if (collection.isArtist) {
                ArtistCard(collection = collection, onClick = { onOpen(collection) })
            } else {
                YuyuCoverCard(
                    artModel = collection.thumbnailUrl,
                    artKey = collection.title,
                    title = collection.title,
                    meta = collection.subtitle.ifBlank { if (collection.isAlbum) "Album" else "Playlist" },
                    onClick = { onOpen(collection) },
                )
            }
        }
    }
}

@Composable
private fun ArtistCard(collection: StreamingCollection, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(YuyuShapes.lg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YuyuAvatar(model = collection.thumbnailUrl, name = collection.title, size = 132.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            collection.title,
            style = YuyuType.title.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
            color = Yuyu.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Text(
            collection.subtitle.ifBlank { "Artist" },
            style = YuyuType.caption,
            color = Yuyu.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** A song: art, title, artist · length, now-playing bars, download and more options. */
@Composable
internal fun <T : StreamingTrack> StreamingTrackRow(
    track: T,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitle = listOfNotNull(track.artist.takeIf { it.isNotBlank() }, formatTrackDuration(track.durationMs))
        .joinToString(" · ")
    YuyuSongRow(
        title = track.title,
        subtitle = subtitle,
        artModel = track.thumbnailUrl,
        artKey = track.albumName.ifBlank { track.title },
        isCurrent = isCurrent,
        onClick = onClick,
        modifier = modifier.padding(horizontal = 16.dp),
        trailing = {
            if (isCurrent) {
                PlayingEqIcon(
                    modifier = Modifier.size(width = 18.dp, height = 16.dp),
                    color = Yuyu.accentText,
                    isPlaying = isPlaying,
                )
            }
            Row {
                YuyuIconButton(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download ${track.title}",
                    onClick = onDownload,
                    size = 36.dp,
                    iconSize = 20.dp,
                    tint = Yuyu.textMuted,
                )
                YuyuIconButton(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${track.title}",
                    onClick = onMore,
                    size = 36.dp,
                    iconSize = 20.dp,
                    tint = Yuyu.textMuted,
                )
            }
        },
    )
}

/** The service's mark: a brand-coloured rounded square with a white glyph. */
@Composable
internal fun StreamingServiceBadge(color: Color, icon: ImageVector, size: Dp = 32.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(YuyuShapes.md)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = onBrand(color), modifier = Modifier.size(size * 0.6f))
    }
}

internal fun onBrand(color: Color): Color = if (color.luminance() > 0.45f) Color(0xFF111111) else Color.White

/** Signed-out Library tab: what signing in adds, and the button. */
@Composable
internal fun StreamingSignInCard(
    serviceName: String,
    body: String,
    brandColor: Color,
    brandIcon: ImageVector,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(YuyuShapes.xl)
            .background(brandColor.copy(alpha = 0.10f))
            .border(1.dp, brandColor.copy(alpha = 0.28f), YuyuShapes.xl)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StreamingServiceBadge(color = brandColor, icon = brandIcon, size = 48.dp)
        Text("Your $serviceName library", style = YuyuType.h2, color = Yuyu.text)
        Text(body, style = YuyuType.body, color = Yuyu.textSecondary)
        Spacer(Modifier.height(4.dp))
        YuyuButton(
            text = "Sign in to $serviceName",
            onClick = onSignIn,
            style = YuyuButtonStyle.Accent,
            accent = brandColor,
            onAccent = onBrand(brandColor),
            icon = rememberVectorPainter(Icons.AutoMirrored.Rounded.Login),
        )
    }
}

/** A suggestion while typing: tap searches it, the arrow puts it in the field to edit. */
@Composable
internal fun StreamingSuggestionRow(text: String, onPick: () -> Unit, onFill: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(YuyuShapes.md)
            .clickable(role = Role.Button, onClick = onPick)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Yuyu.textMuted, modifier = Modifier.size(20.dp))
        Text(text, style = YuyuType.body, color = Yuyu.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        YuyuIconButton(
            imageVector = Icons.Rounded.NorthWest,
            contentDescription = "Edit \"$text\"",
            onClick = onFill,
            size = 40.dp,
            iconSize = 18.dp,
            tint = Yuyu.textMuted,
        )
    }
}

/** A search from this session: tap searches it again, the cross forgets it. */
@Composable
internal fun StreamingRecentRow(text: String, onPick: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(YuyuShapes.md)
            .clickable(role = Role.Button, onClick = onPick)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Icons.Rounded.History, contentDescription = null, tint = Yuyu.textMuted, modifier = Modifier.size(20.dp))
        Text(text, style = YuyuType.body, color = Yuyu.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        YuyuIconButton(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Remove \"$text\" from recent searches",
            onClick = onRemove,
            size = 40.dp,
            iconSize = 18.dp,
            tint = Yuyu.textMuted,
        )
    }
}

// ---------------------------------------------------------------- Loading skeletons

@Composable
internal fun ShelfSkeleton() {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        ShimmerBox(
            Modifier
                .padding(horizontal = 16.dp)
                .size(width = 150.dp, height = 22.dp)
                .clip(YuyuShapes.pill)
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.padding(start = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(3) {
                Column {
                    ShimmerBox(Modifier.size(148.dp).clip(YuyuShapes.lg))
                    Spacer(Modifier.height(10.dp))
                    ShimmerBox(Modifier.size(width = 110.dp, height = 14.dp).clip(YuyuShapes.pill))
                    Spacer(Modifier.height(6.dp))
                    ShimmerBox(Modifier.size(width = 70.dp, height = 12.dp).clip(YuyuShapes.pill))
                }
            }
        }
    }
}

@Composable
internal fun TrackRowSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ShimmerBox(Modifier.size(48.dp).clip(YuyuShapes.md))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ShimmerBox(Modifier.size(width = 180.dp, height = 14.dp).clip(YuyuShapes.pill))
            ShimmerBox(Modifier.size(width = 110.dp, height = 12.dp).clip(YuyuShapes.pill))
        }
    }
}

@Composable
internal fun SmallLoadingAvatar(size: Dp) {
    ShimmerBox(Modifier.size(size).clip(CircleShape))
}

@Composable
internal fun StreamingSmallButton(text: String, icon: ImageVector, onClick: () -> Unit, enabled: Boolean = true) {
    YuyuButton(
        text = text,
        onClick = onClick,
        style = YuyuButtonStyle.Secondary,
        size = YuyuButtonSize.Small,
        enabled = enabled,
        icon = rememberVectorPainter(icon),
    )
}
