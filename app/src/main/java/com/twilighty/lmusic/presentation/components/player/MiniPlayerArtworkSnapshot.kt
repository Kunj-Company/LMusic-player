package com.twilighty.lmusic.presentation.components.player

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Size

/** The size the mini player asks Coil for. The full player's placeholder asks for the same. */
internal val MiniPlayerArtworkSize = Size(150, 150)

private val SnapshotShape = RoundedCornerShape(20.dp) // the carousel artwork's corner

/**
 * The song's artwork at the mini player's size, as a square as tall as the space it gets. The
 * mini player has just shown it, so Coil's memory cache already holds it and it is drawn in the
 * first frame: opening the full player shows the song's art while the large carousel artwork is
 * still being composed or decoded.
 *
 * Draws nothing while it loads or when it fails, so whatever is under it stays visible.
 */
@Composable
internal fun MiniPlayerArtworkSnapshot(
    model: String?,
    modifier: Modifier = Modifier
) {
    val data = model?.takeIf { it.isNotBlank() } ?: return
    val context = LocalContext.current
    val request = remember(context, data) {
        ImageRequest.Builder(context)
            .data(data)
            .size(MiniPlayerArtworkSize)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .crossfade(150)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxHeight()
            .aspectRatio(1f, matchHeightConstraintsFirst = true)
            .clip(SnapshotShape)
    )
}
