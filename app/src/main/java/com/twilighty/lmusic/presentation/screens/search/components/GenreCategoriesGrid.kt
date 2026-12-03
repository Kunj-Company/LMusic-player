package com.twilighty.lmusic.presentation.screens.search.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.data.model.Genre
import com.twilighty.lmusic.data.repository.GenreArtwork
import com.twilighty.lmusic.presentation.components.SmartImage
import com.twilighty.lmusic.presentation.haptics.LMusicHaptics
import com.twilighty.lmusic.presentation.utils.GenreIconProvider
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuArt
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuType
import com.twilighty.lmusic.ui.theme.GenreThemeColor
import com.twilighty.lmusic.ui.theme.GenreThemeUtils
import com.twilighty.lmusic.ui.theme.LocalLMusicDarkTheme
import com.twilighty.lmusic.utils.formatSongCount

/** Height of a genre tile in the "Browse all" grid. */
private val GenreTileHeight = 104.dp

/** Height of a genre tile in list mode (full width, covers fanned out on the right). */
private val GenreListTileHeight = 92.dp

/** Width of a "Your top genres" card. */
private val GenreTopCardWidth = 156.dp

/** Gap between tiles, both ways. */
private val GenreGap = 12.dp

private const val UNKNOWN_GENRE_ID = "unknown"

/** The genre's own colour (from [GenreThemeUtils]) for the current light/dark theme. */
@Composable
private fun rememberGenreColors(genre: Genre): GenreThemeColor {
    val isDark = LocalLMusicDarkTheme.current
    return remember(genre, isDark) {
        GenreThemeUtils.getGenreThemeColor(genre = genre, isDark = isDark, fallbackGenreId = genre.id)
    }
}

/** Diagonal wash from the genre colour into a slightly deeper/lighter shade of it. */
private fun genreBrush(colors: GenreThemeColor): Brush = Brush.linearGradient(
    listOf(colors.container, lerp(colors.container, colors.onContainer, 0.18f))
)

/** A cover tilted like a record sleeve leaning on the tile's edge, with a soft shadow. */
@Composable
private fun TiltedCover(
    uri: String,
    key: String,
    size: Dp,
    rotation: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = rotation
                shadowElevation = 10.dp.toPx()
                shape = YuyuShapes.md
                clip = true
            }
    ) {
        YuyuArt(model = uri, title = key, size = size, shape = YuyuShapes.md)
    }
}

/** No covers for this genre: its illustration (or the user's custom icon) in a soft circle. */
@Composable
private fun GenreIconFallback(
    genre: Genre,
    customIcons: Map<String, Int>,
    colors: GenreThemeColor,
    circleSize: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(circleSize)
            .clip(CircleShape)
            .background(colors.onContainer.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        SmartImage(
            model = GenreIconProvider.getGenreImageResource(genre.name, customIcons),
            contentDescription = null,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer { rotationZ = -12f },
            colorFilter = ColorFilter.tint(colors.onContainer.copy(alpha = 0.85f)),
            contentScale = ContentScale.Fit,
            placeHolderBackgroundColor = androidx.compose.ui.graphics.Color.Transparent,
        )
    }
}

/**
 * A genre tile: the genre's colour as a gradient, its name in bold top-left, the song count
 * bottom-left and real covers from the user's own songs leaning in from the right. Without
 * covers it shows the genre's illustration instead. In list mode up to three covers fan out.
 */
@Composable
fun GenreArtTile(
    genre: Genre,
    artwork: GenreArtwork?,
    customIcons: Map<String, Int>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
) {
    val colors = rememberGenreColors(genre)
    val brush = remember(colors) { genreBrush(colors) }
    val covers = artwork?.artUris.orEmpty()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (wide) GenreListTileHeight else GenreTileHeight)
            .clip(YuyuShapes.xl)
            .background(brush)
            .clickable(role = Role.Button, onClick = { LMusicHaptics.get().tap(); onClick() }),
    ) {
        when {
            covers.isEmpty() -> GenreIconFallback(
                genre = genre,
                customIcons = customIcons,
                colors = colors,
                circleSize = 84.dp,
                iconSize = 46.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 18.dp, y = 18.dp),
            )

            wide -> {
                // Back to front, so the biggest album sits on top.
                val shown = covers.take(3)
                for (index in shown.indices.reversed()) {
                    TiltedCover(
                        uri = shown[index],
                        key = genre.name,
                        size = 66.dp,
                        rotation = 16f - index * 10f,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 8.dp - (index * 52).dp, y = 12.dp + (index * 4).dp),
                    )
                }
            }

            else -> TiltedCover(
                uri = covers.first(),
                key = genre.name,
                size = 70.dp,
                rotation = 22f,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 14.dp, y = 12.dp),
            )
        }

        Text(
            text = genre.name,
            style = YuyuType.title.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.onContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 14.dp, top = 12.dp, end = if (wide) 176.dp else 36.dp),
        )
        if (artwork != null && artwork.songCount > 0) {
            Text(
                text = formatSongCount(artwork.songCount),
                style = YuyuType.caption.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onContainer.copy(alpha = 0.78f),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 12.dp),
            )
        }
    }
}

/** A "Your top genres" card: a 2×2 mosaic of the genre's covers (or one big cover), name and count. */
@Composable
private fun GenreTopCard(
    genre: Genre,
    artwork: GenreArtwork?,
    customIcons: Map<String, Int>,
    onClick: () -> Unit,
) {
    val colors = rememberGenreColors(genre)
    val brush = remember(colors) { genreBrush(colors) }
    val covers = artwork?.artUris.orEmpty()
    val inner = GenreTopCardWidth - 20.dp
    Column(
        modifier = Modifier
            .width(GenreTopCardWidth)
            .clip(YuyuShapes.xl)
            .background(brush)
            .clickable(role = Role.Button, onClick = { LMusicHaptics.get().tap(); onClick() })
            .padding(10.dp),
    ) {
        when {
            covers.size >= 4 -> {
                val cell = (inner - 4.dp) / 2
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (row in 0 until 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (col in 0 until 2) {
                                val index = row * 2 + col
                                YuyuArt(
                                    model = covers[index],
                                    title = genre.name,
                                    size = cell,
                                    shape = YuyuShapes.sm,
                                )
                            }
                        }
                    }
                }
            }

            covers.isNotEmpty() -> YuyuArt(
                model = covers.first(),
                title = genre.name,
                size = inner,
                shape = YuyuShapes.lg,
            )

            else -> Box(
                modifier = Modifier
                    .size(inner)
                    .clip(YuyuShapes.lg)
                    .background(colors.onContainer.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                GenreIconFallback(
                    genre = genre,
                    customIcons = customIcons,
                    colors = colors,
                    circleSize = 92.dp,
                    iconSize = 52.dp,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = genre.name,
            style = YuyuType.title.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.onContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Text(
            text = formatSongCount(artwork?.songCount ?: 0),
            style = YuyuType.caption,
            color = colors.onContainer.copy(alpha = 0.78f),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 2.dp),
        )
    }
}

/**
 * The genres the user has most songs in (at most [limit], "Unknown" left out), or nothing when
 * the library has too few genres for a separate row to help.
 */
fun topGenres(genres: List<Genre>, artwork: Map<String, GenreArtwork>, limit: Int = 8): List<Genre> {
    if (genres.size < 5 || artwork.isEmpty()) return emptyList()
    val top = genres
        .asSequence()
        .filter { it.id != UNKNOWN_GENRE_ID && !GenreNameFilter.isJunk(it.name) && (artwork[it.id]?.songCount ?: 0) > 0 }
        .sortedByDescending { artwork[it.id]?.songCount ?: 0 }
        .take(limit)
        .toList()
    return if (top.size >= 3) top else emptyList()
}

/**
 * Genres on the Search browse page, as rows of the page's LazyColumn (two tiles per row in grid
 * mode, one in list mode) so it scrolls as one list: an optional "Your top genres" row of mosaic
 * cards, then the "Browse all" header with the grid/list toggle, then every genre.
 */
fun LazyListScope.genreBrowseItems(
    genres: List<Genre>,
    artwork: Map<String, GenreArtwork>,
    topGenres: List<Genre>,
    customIcons: Map<String, Int>,
    isGridView: Boolean,
    topTitle: String,
    title: String,
    toggleContentDescription: String,
    onToggleView: () -> Unit,
    onGenreClick: (Genre) -> Unit,
) {
    val shownGenres = genres.filterNot { GenreNameFilter.isJunk(it.name) }
    if (shownGenres.isEmpty()) return
    if (topGenres.isNotEmpty()) {
        item(key = "genre_top", contentType = "genre_top") {
            Column {
                SearchSectionTitle(topTitle)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = SearchGutter),
                    horizontalArrangement = Arrangement.spacedBy(GenreGap),
                ) {
                    items(topGenres, key = { "genre_top_${it.id}" }) { genre ->
                        GenreTopCard(
                            genre = genre,
                            artwork = artwork[genre.id],
                            customIcons = customIcons,
                            onClick = { onGenreClick(genre) },
                        )
                    }
                }
            }
        }
    }
    item(key = "genre_header", contentType = "genre_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SearchGutter, end = SearchGutter - 4.dp, top = 20.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = YuyuType.h3,
                color = Yuyu.text,
                modifier = Modifier.weight(1f)
            )
            YuyuIconButton(
                imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                contentDescription = toggleContentDescription,
                onClick = onToggleView,
                style = YuyuIconButtonStyle.Tonal,
                size = 40.dp,
                iconSize = 20.dp
            )
        }
    }
    val columns = if (isGridView) 2 else 1
    val rows = shownGenres.chunked(columns)
    items(rows.size, key = { index -> "genre_row_${columns}_${rows[index].first().id}" }, contentType = { "genre_row_$columns" }) { index ->
        val row = rows[index]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SearchGutter, end = SearchGutter, bottom = GenreGap),
            horizontalArrangement = Arrangement.spacedBy(GenreGap)
        ) {
            row.forEach { genre ->
                Box(Modifier.weight(1f)) {
                    GenreArtTile(
                        genre = genre,
                        artwork = artwork[genre.id],
                        customIcons = customIcons,
                        onClick = { onGenreClick(genre) },
                        wide = !isGridView,
                    )
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
