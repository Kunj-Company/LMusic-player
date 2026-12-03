package com.twilighty.lmusic.presentation.recap

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.presentation.yuyu.YuyuArt
import com.twilighty.lmusic.presentation.yuyu.YuyuButton
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonSize
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuType
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// Stories sit on dark, cover-tinted backgrounds, so their text is always light.
internal val StoryBase = Color(0xFF0E0B16)
internal val StoryText = Color.White
internal val StoryMuted = Color.White.copy(alpha = 0.72f)

/** Deep colour pairs for stories without a cover. */
private val FallbackPairs = listOf(
    Color(0xFF3B1E8C) to Color(0xFF120A2E),
    Color(0xFF0F5C4D) to Color(0xFF06201B),
    Color(0xFF8C1E4A) to Color(0xFF2A0716),
    Color(0xFF1E4F8C) to Color(0xFF07162A),
    Color(0xFF8C5A1E) to Color(0xFF2A1907),
    Color(0xFF5A1E8C) to Color(0xFF1A072A),
)

internal fun fallbackGradient(seed: Int): Brush {
    val (top, bottom) = FallbackPairs[abs(seed) % FallbackPairs.size]
    return Brush.verticalGradient(listOf(top, bottom))
}

internal enum class RecapPage {
    INTRO, MINUTES, TOP_SONG, TOP_SONGS, TOP_ARTIST, TOP_ARTISTS, TOP_ALBUM, GENRES, MOODS,
    PERSONALITY, STREAK, DISCOVERIES, SKIPS, SOURCES, SUMMARY
}

/** Only pages with enough data to be worth a story. */
internal fun pagesFor(data: RecapData): List<RecapPage> = buildList {
    add(RecapPage.INTRO)
    add(RecapPage.MINUTES)
    if (data.topSongs.isNotEmpty()) add(RecapPage.TOP_SONG)
    if (data.topSongs.size >= 3) add(RecapPage.TOP_SONGS)
    if (data.topArtists.isNotEmpty()) add(RecapPage.TOP_ARTIST)
    if (data.topArtists.size >= 3) add(RecapPage.TOP_ARTISTS)
    if (data.topAlbum != null && data.topAlbum.plays >= 2) add(RecapPage.TOP_ALBUM)
    if (data.genres.isNotEmpty()) add(RecapPage.GENRES)
    if (!data.moods.isNullOrEmpty()) add(RecapPage.MOODS)
    if (data.totalDurationMs >= 10 * 60_000L && data.dayParts.values.sum() > 0L) add(RecapPage.PERSONALITY)
    if ((data.longestStreak?.days ?: 0) >= 2) add(RecapPage.STREAK)
    if (data.selection.period != RecapPeriod.ALL && data.newSongCount > 0) add(RecapPage.DISCOVERIES)
    if ((data.mostSkipped.firstOrNull()?.skips ?: 0) >= 2) add(RecapPage.SKIPS)
    if (data.sources.size >= 2) add(RecapPage.SOURCES)
    add(RecapPage.SUMMARY)
}

internal fun backgroundArt(page: RecapPage, data: RecapData): String? = when (page) {
    RecapPage.INTRO, RecapPage.TOP_SONG, RecapPage.SUMMARY -> data.topSongs.firstOrNull()?.artUri
    RecapPage.TOP_SONGS -> (data.topSongs.getOrNull(1) ?: data.topSongs.firstOrNull())?.artUri
    RecapPage.TOP_ARTIST, RecapPage.TOP_ARTISTS -> data.topArtists.firstOrNull()?.imageUri
    RecapPage.TOP_ALBUM -> data.topAlbum?.artUri
    RecapPage.DISCOVERIES -> data.discoveries.firstOrNull()?.artUri
    RecapPage.SKIPS -> data.mostSkipped.firstOrNull()?.song?.artUri
    else -> null
}?.takeIf { it.isNotBlank() }

@Composable
internal fun StoryBackground(page: RecapPage, art: String?, colors: RecapArtColors?) {
    val (fallbackTop, fallbackBottom) = FallbackPairs[page.ordinal % FallbackPairs.size]
    val top by animateColorAsState(
        colors?.let { lerp(Color(it.primary), Color.Black, 0.25f) } ?: fallbackTop, tween(600), label = "recapTop"
    )
    val bottom by animateColorAsState(
        colors?.let { lerp(Color(it.secondary), Color.Black, 0.6f) } ?: fallbackBottom, tween(600), label = "recapBottom"
    )
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom)))) {
        if (art != null) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(56.dp)
                    .graphicsLayer { alpha = 0.4f }
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.35f),
                        0.35f to Color.Black.copy(alpha = 0.1f),
                        1f to Color.Black.copy(alpha = 0.65f),
                    )
                )
        )
    }
}

/** Fades and lifts content in, one [step] after another, as the story appears. Drawing only. */
private fun Modifier.rise(reveal: () -> Float, step: Int): Modifier = graphicsLayer {
    val t = (reveal() * 1.8f - step * 0.18f).coerceIn(0f, 1f)
    alpha = t
    translationY = (1f - t) * 28.dp.toPx()
}

// ---------------------------------------------------------------- Labels and formatting

@Composable
internal fun periodTitle(selection: RecapSelection, startDate: LocalDate): String = when (selection.period) {
    RecapPeriod.ALL -> stringResource(R.string.recap_story_all_time)
    RecapPeriod.WEEK -> when (selection.offset) {
        0 -> stringResource(R.string.recap_story_this_week)
        1 -> stringResource(R.string.recap_story_last_week)
        else -> stringResource(R.string.recap_story_week_of, startDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())))
    }
    RecapPeriod.MONTH -> if (selection.offset == 0) stringResource(R.string.recap_story_this_month)
    else startDate.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    RecapPeriod.YEAR -> if (selection.offset == 0) stringResource(R.string.recap_story_this_year)
    else startDate.year.toString()
}

@Composable
private fun previousLabel(period: RecapPeriod): String = stringResource(
    when (period) {
        RecapPeriod.WEEK -> R.string.recap_story_prev_week
        RecapPeriod.MONTH -> R.string.recap_story_prev_month
        else -> R.string.recap_story_prev_year
    }
)

@Composable
private fun formatDuration(ms: Long): String {
    val totalMinutes = ms / 60_000
    val hours = (totalMinutes / 60).toInt()
    val minutes = (totalMinutes % 60).toInt()
    return when {
        hours > 0 && minutes > 0 -> stringResource(R.string.recap_story_duration_hm, hours, minutes)
        hours > 0 -> stringResource(R.string.recap_story_duration_h, hours)
        totalMinutes > 0 -> stringResource(R.string.recap_story_duration_m, minutes)
        else -> stringResource(R.string.recap_story_duration_s, (ms / 1000).toInt())
    }
}

private fun formatNumber(value: Long): String = NumberFormat.getIntegerInstance().format(value)

private fun formatHour(hour: Int): String =
    LocalTime.of(hour.coerceIn(0, 23), 0).format(DateTimeFormatter.ofPattern("h a", Locale.getDefault()))

private fun dayPartLabel(part: DayPart): Int = when (part) {
    DayPart.MORNING -> R.string.recap_story_morning
    DayPart.AFTERNOON -> R.string.recap_story_afternoon
    DayPart.EVENING -> R.string.recap_story_evening
    DayPart.NIGHT -> R.string.recap_story_night
}

private fun personalityTitle(p: RecapPersonality): Int = when (p) {
    RecapPersonality.EXPLORER -> R.string.recap_story_personality_explorer
    RecapPersonality.SUPERFAN -> R.string.recap_story_personality_superfan
    RecapPersonality.REPEATER -> R.string.recap_story_personality_repeater
    RecapPersonality.EARLY_BIRD -> R.string.recap_story_personality_early_bird
    RecapPersonality.DAYDREAMER -> R.string.recap_story_personality_daydreamer
    RecapPersonality.SUNSET -> R.string.recap_story_personality_sunset
    RecapPersonality.NIGHT_OWL -> R.string.recap_story_personality_night_owl
    RecapPersonality.ALL_ROUNDER -> R.string.recap_story_personality_all_rounder
}

private fun personalityBody(p: RecapPersonality): Int = when (p) {
    RecapPersonality.EXPLORER -> R.string.recap_story_personality_explorer_body
    RecapPersonality.SUPERFAN -> R.string.recap_story_personality_superfan_body
    RecapPersonality.REPEATER -> R.string.recap_story_personality_repeater_body
    RecapPersonality.EARLY_BIRD -> R.string.recap_story_personality_early_bird_body
    RecapPersonality.DAYDREAMER -> R.string.recap_story_personality_daydreamer_body
    RecapPersonality.SUNSET -> R.string.recap_story_personality_sunset_body
    RecapPersonality.NIGHT_OWL -> R.string.recap_story_personality_night_owl_body
    RecapPersonality.ALL_ROUNDER -> R.string.recap_story_personality_all_rounder_body
}

private fun sourceLabel(source: RecapSource): Int = when (source) {
    RecapSource.LOCAL -> R.string.recap_story_source_local
    RecapSource.YOUTUBE_MUSIC -> R.string.recap_story_source_youtube
    RecapSource.JIOSAAVN -> R.string.recap_story_source_jiosaavn
    RecapSource.OTHER -> R.string.recap_story_source_other
}

private fun summaryTitle(period: RecapPeriod): Int = when (period) {
    RecapPeriod.WEEK -> R.string.recap_story_summary_week
    RecapPeriod.MONTH -> R.string.recap_story_summary_month
    RecapPeriod.YEAR -> R.string.recap_story_summary_year
    RecapPeriod.ALL -> R.string.recap_story_summary_all
}

// ---------------------------------------------------------------- Shared pieces

@Composable
private fun Kicker(text: String, reveal: () -> Float) {
    Text(text, style = YuyuType.h2, color = StoryText, modifier = Modifier.rise(reveal, 0))
}

@Composable
private fun Big(text: String, size: Int, modifier: Modifier = Modifier, maxLines: Int = 2) {
    Text(text, style = YuyuType.display(size.sp), color = StoryText, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
private fun Line(text: String, modifier: Modifier = Modifier) {
    Text(text, style = YuyuType.bodyLarge, color = StoryMuted, modifier = modifier)
}

@Composable
private fun PlayButton(text: String, songs: List<Song>, start: Song?, queueName: String, onPlay: RecapPlay, modifier: Modifier = Modifier) {
    val first = start ?: songs.firstOrNull()
    YuyuButton(
        text = text,
        onClick = { if (first != null) onPlay(songs.ifEmpty { listOf(first) }, first, queueName) },
        enabled = first != null,
        style = YuyuButtonStyle.Inverse,
        size = YuyuButtonSize.Medium,
        icon = rememberVectorPainter(Icons.Rounded.PlayArrow),
        modifier = modifier
    )
}

@Composable
private fun RankRow(rank: Int, title: String, subtitle: String, art: String?, round: Boolean, modifier: Modifier = Modifier, artSize: Dp = 52.dp) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(rank.toString(), style = YuyuType.h2, color = StoryText, modifier = Modifier.width(26.dp))
        YuyuArt(model = art, title = title, size = artSize, shape = if (round) CircleShape else YuyuShapes.md)
        Column(Modifier.weight(1f)) {
            Text(title, style = YuyuType.title, color = StoryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = YuyuType.meta, color = StoryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Horizontal share bar whose fill grows in with the story. */
@Composable
private fun ShareBar(label: String, value: String, share: Float, reveal: () -> Float, step: Int, highlight: Boolean = false) {
    Column(Modifier.fillMaxWidth().rise(reveal, step).padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = YuyuType.title, color = StoryText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(value, style = YuyuType.label, color = StoryMuted)
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(YuyuShapes.pill).background(StoryText.copy(alpha = 0.16f))) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(share.coerceIn(0.02f, 1f))
                    .graphicsLayer {
                        scaleX = reveal().coerceIn(0f, 1f)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .clip(YuyuShapes.pill)
                    .background(if (highlight) StoryText else StoryText.copy(alpha = 0.7f))
            )
        }
    }
}

/** A square cover that takes the free height, centred. */
@Composable
private fun ColumnScope.HeroArt(model: String?, title: String, round: Boolean, reveal: () -> Float) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Box(Modifier.graphicsLayer {
            val t = reveal().coerceIn(0f, 1f)
            alpha = t
            scaleX = 0.85f + 0.15f * t
            scaleY = 0.85f + 0.15f * t
        }) {
            YuyuArt(model = model, title = title, size = side, shape = if (round) CircleShape else YuyuShapes.xl)
        }
    }
}

// ---------------------------------------------------------------- Pages

@Composable
internal fun RecapStoryPage(
    page: RecapPage,
    data: RecapData,
    reveal: () -> Float,
    artColors: Map<String, RecapArtColors>,
    onPlay: RecapPlay,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        when (page) {
            RecapPage.INTRO -> IntroPage(data, reveal)
            RecapPage.MINUTES -> MinutesPage(data, reveal)
            RecapPage.TOP_SONG -> TopSongPage(data, reveal, onPlay)
            RecapPage.TOP_SONGS -> TopSongsPage(data, reveal, onPlay)
            RecapPage.TOP_ARTIST -> TopArtistPage(data, reveal)
            RecapPage.TOP_ARTISTS -> TopArtistsPage(data, reveal)
            RecapPage.TOP_ALBUM -> TopAlbumPage(data, reveal)
            RecapPage.GENRES -> GenresPage(data, reveal)
            RecapPage.MOODS -> MoodsPage(data, reveal)
            RecapPage.PERSONALITY -> PersonalityPage(data, reveal)
            RecapPage.STREAK -> StreakPage(data, reveal)
            RecapPage.DISCOVERIES -> DiscoveriesPage(data, reveal, onPlay)
            RecapPage.SKIPS -> SkipsPage(data, reveal)
            RecapPage.SOURCES -> SourcesPage(data, reveal)
            RecapPage.SUMMARY -> SummaryPage(data, reveal, artColors, onPlay, onReplay)
        }
    }
}

@Composable
private fun ColumnScope.IntroPage(data: RecapData, reveal: () -> Float) {
    Text(
        stringResource(R.string.recap_story_watermark).uppercase(),
        style = YuyuType.overline,
        color = StoryMuted,
        modifier = Modifier.rise(reveal, 0)
    )
    Spacer(Modifier.height(10.dp))
    Big(
        stringResource(
            when (data.selection.period) {
                RecapPeriod.WEEK -> R.string.recap_story_intro_week
                RecapPeriod.MONTH -> R.string.recap_story_intro_month
                RecapPeriod.YEAR -> R.string.recap_story_intro_year
                RecapPeriod.ALL -> R.string.recap_story_intro_all
            }
        ),
        size = 52,
        maxLines = 3,
        modifier = Modifier.rise(reveal, 1)
    )
    Spacer(Modifier.height(8.dp))
    Line(periodTitle(data.selection, data.startDate), Modifier.rise(reveal, 2))
    // A tilted collage of the top covers.
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth * 0.55f, maxHeight * 0.6f)
        val covers = data.topSongs.take(3)
        covers.asReversed().forEachIndexed { reversedIndex, song ->
            val index = covers.lastIndex - reversedIndex
            val angle = listOf(0f, -9f, 9f)[index]
            val shift = listOf(0f, -0.32f, 0.32f)[index]
            Box(
                Modifier.graphicsLayer {
                    val t = (reveal() * 1.6f - index * 0.15f).coerceIn(0f, 1f)
                    alpha = t
                    rotationZ = angle * t
                    translationX = side.toPx() * shift * t
                    scaleX = (if (index == 0) 1f else 0.82f) * (0.8f + 0.2f * t)
                    scaleY = (if (index == 0) 1f else 0.82f) * (0.8f + 0.2f * t)
                }
            ) {
                YuyuArt(model = song.artUri, title = song.title, size = side, shape = YuyuShapes.xl)
            }
        }
    }
    if (data.isLowData) {
        Line(stringResource(R.string.recap_story_intro_low_data), Modifier.rise(reveal, 3))
        Spacer(Modifier.height(8.dp))
    }
    Text(stringResource(R.string.recap_story_intro_hint), style = YuyuType.caption, color = StoryMuted, modifier = Modifier.rise(reveal, 4))
}

@Composable
private fun ColumnScope.MinutesPage(data: RecapData, reveal: () -> Float) {
    Kicker(stringResource(R.string.recap_story_minutes_kicker), reveal)
    Spacer(Modifier.weight(1f))
    // Count up as the story appears.
    val counted = (data.totalMinutes * reveal().coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }).roundToInt().toLong()
    Big(formatNumber(counted), size = 88, maxLines = 1)
    Text(
        pluralStringResource(R.plurals.recap_story_minutes_unit, data.totalMinutes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
        style = YuyuType.h2,
        color = StoryText,
        modifier = Modifier.rise(reveal, 1)
    )
    if (data.totalMinutes >= 120) {
        Spacer(Modifier.height(6.dp))
        val hours = data.totalMinutes / 60
        Line(
            stringResource(R.string.recap_story_minutes_hours, pluralStringResource(R.plurals.recap_story_hours, hours.toInt(), formatNumber(hours))),
            Modifier.rise(reveal, 2)
        )
    }
    Spacer(Modifier.height(20.dp))
    if (data.selection.period != RecapPeriod.ALL) {
        val change = data.changePercent
        val prev = previousLabel(data.selection.period)
        Text(
            when {
                change == null -> stringResource(R.string.recap_story_change_none)
                change > 0 -> stringResource(R.string.recap_story_change_up, change, prev)
                change < 0 -> stringResource(R.string.recap_story_change_down, abs(change), prev)
                else -> stringResource(R.string.recap_story_change_same, prev)
            },
            style = YuyuType.h3,
            color = StoryText,
            modifier = Modifier
                .rise(reveal, 3)
                .clip(YuyuShapes.lg)
                .background(StoryText.copy(alpha = 0.14f))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
        Spacer(Modifier.height(20.dp))
    }
    StatPills(data, reveal, step = 4)
    Spacer(Modifier.weight(1f))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatPills(data: RecapData, reveal: () -> Float, step: Int) {
    FlowRow(
        Modifier.rise(reveal, step),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            pluralStringResource(R.plurals.recap_story_plays_count, data.plays, formatNumber(data.plays.toLong())),
            pluralStringResource(R.plurals.recap_story_songs_count, data.uniqueSongs, formatNumber(data.uniqueSongs.toLong())),
            pluralStringResource(R.plurals.recap_story_artists_count, data.uniqueArtists, formatNumber(data.uniqueArtists.toLong())),
        ).forEach { text ->
            Text(
                text,
                style = YuyuType.label,
                color = StoryText,
                modifier = Modifier
                    .clip(YuyuShapes.pill)
                    .background(StoryText.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun songStat(song: RecapSongItem): String = stringResource(
    R.string.recap_story_stat_pair,
    pluralStringResource(R.plurals.recap_story_plays_count, song.plays, formatNumber(song.plays.toLong())),
    formatDuration(song.durationMs)
)

@Composable
private fun ColumnScope.TopSongPage(data: RecapData, reveal: () -> Float, onPlay: RecapPlay) {
    val song = data.topSongs.first()
    Kicker(stringResource(R.string.recap_story_top_song_kicker), reveal)
    HeroArt(song.artUri, song.title, round = false, reveal = reveal)
    Text(song.title, style = YuyuType.h1, color = StoryText, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.rise(reveal, 2))
    Text(song.artist, style = YuyuType.title, color = StoryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.rise(reveal, 2))
    Spacer(Modifier.height(6.dp))
    Line(songStat(song), Modifier.rise(reveal, 3))
    Spacer(Modifier.height(16.dp))
    PlayButton(
        text = stringResource(R.string.recap_story_play_it),
        songs = data.playableTopSongs,
        start = song.song,
        queueName = stringResource(R.string.recap_story_queue_name),
        onPlay = onPlay,
        modifier = Modifier.rise(reveal, 4)
    )
}

@Composable
private fun ColumnScope.TopSongsPage(data: RecapData, reveal: () -> Float, onPlay: RecapPlay) {
    Kicker(stringResource(R.string.recap_story_top_songs_kicker), reveal)
    Spacer(Modifier.weight(1f))
    data.topSongs.forEachIndexed { index, song ->
        RankRow(index + 1, song.title, "${song.artist} · ${formatDuration(song.durationMs)}", song.artUri, round = false, modifier = Modifier.rise(reveal, index + 1))
    }
    Spacer(Modifier.weight(1f))
    PlayButton(
        text = stringResource(R.string.recap_story_play_top),
        songs = data.playableTopSongs,
        start = null,
        queueName = stringResource(R.string.recap_story_queue_name),
        onPlay = onPlay,
        modifier = Modifier.rise(reveal, 6)
    )
}

@Composable
private fun ColumnScope.TopArtistPage(data: RecapData, reveal: () -> Float) {
    val artist = data.topArtists.first()
    Kicker(stringResource(R.string.recap_story_top_artist_kicker), reveal)
    HeroArt(artist.imageUri, artist.name, round = true, reveal = reveal)
    Big(artist.name, size = 44, modifier = Modifier.rise(reveal, 2))
    Spacer(Modifier.height(6.dp))
    Line(
        stringResource(
            R.string.recap_story_stat_pair,
            pluralStringResource(R.plurals.recap_story_plays_count, artist.plays, formatNumber(artist.plays.toLong())),
            formatDuration(artist.durationMs)
        ),
        Modifier.rise(reveal, 3)
    )
    if (data.totalDurationMs > 0L) {
        val share = (artist.durationMs * 100f / data.totalDurationMs).roundToInt()
        Line(stringResource(R.string.recap_story_artist_share, share), Modifier.rise(reveal, 3))
    }
}

@Composable
private fun ColumnScope.TopArtistsPage(data: RecapData, reveal: () -> Float) {
    Kicker(stringResource(R.string.recap_story_top_artists_kicker), reveal)
    Spacer(Modifier.weight(1f))
    data.topArtists.forEachIndexed { index, artist ->
        RankRow(
            index + 1,
            artist.name,
            "${pluralStringResource(R.plurals.recap_story_plays_count, artist.plays, formatNumber(artist.plays.toLong()))} · ${formatDuration(artist.durationMs)}",
            artist.imageUri,
            round = true,
            modifier = Modifier.rise(reveal, index + 1),
            artSize = 56.dp
        )
    }
    Spacer(Modifier.weight(1f))
}

@Composable
private fun ColumnScope.TopAlbumPage(data: RecapData, reveal: () -> Float) {
    val album = data.topAlbum ?: return
    Kicker(stringResource(R.string.recap_story_top_album_kicker), reveal)
    HeroArt(album.artUri, album.name, round = false, reveal = reveal)
    Text(album.name, style = YuyuType.h1, color = StoryText, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.rise(reveal, 2))
    album.artist?.let {
        Text(it, style = YuyuType.title, color = StoryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.rise(reveal, 2))
    }
    Spacer(Modifier.height(6.dp))
    Line(
        stringResource(
            R.string.recap_story_stat_pair,
            pluralStringResource(R.plurals.recap_story_songs_count, album.uniqueSongs, formatNumber(album.uniqueSongs.toLong())),
            formatDuration(album.durationMs)
        ),
        Modifier.rise(reveal, 3)
    )
}

@Composable
private fun ColumnScope.GenresPage(data: RecapData, reveal: () -> Float) {
    Kicker(stringResource(R.string.recap_story_genres_kicker), reveal)
    Line(stringResource(R.string.recap_story_genres_body), Modifier.rise(reveal, 1))
    Spacer(Modifier.weight(1f))
    val hasShares = data.genres.any { it.share > 0f }
    if (hasShares) {
        val maxShare = data.genres.maxOf { it.share }.coerceAtLeast(0.01f)
        data.genres.take(5).forEachIndexed { index, genre ->
            ShareBar(
                label = genre.name,
                value = stringResource(R.string.recap_story_percent, (genre.share * 100).roundToInt()),
                share = genre.share / maxShare,
                reveal = reveal,
                step = index + 2,
                highlight = index == 0
            )
        }
    } else {
        data.genres.take(5).forEachIndexed { index, genre ->
            Big(genre.name, size = if (index == 0) 48 else 30, maxLines = 1, modifier = Modifier.rise(reveal, index + 2))
        }
    }
    Spacer(Modifier.weight(1f))
}

@Composable
private fun ColumnScope.MoodsPage(data: RecapData, reveal: () -> Float) {
    val moods = data.moods.orEmpty().entries.sortedByDescending { it.value }.take(5)
    Kicker(stringResource(R.string.recap_story_moods_kicker), reveal)
    Spacer(Modifier.weight(1f))
    val maxShare = moods.maxOfOrNull { it.value }?.coerceAtLeast(0.01f) ?: 1f
    moods.forEachIndexed { index, (mood, share) ->
        ShareBar(
            label = mood.replaceFirstChar { it.titlecase(Locale.getDefault()) },
            value = stringResource(R.string.recap_story_percent, (share * 100).roundToInt()),
            share = share / maxShare,
            reveal = reveal,
            step = index + 1,
            highlight = index == 0
        )
    }
    Spacer(Modifier.weight(1f))
}

@Composable
private fun ColumnScope.PersonalityPage(data: RecapData, reveal: () -> Float) {
    val personality = data.personality
    Kicker(
        stringResource(if (personality != null) R.string.recap_story_personality_kicker else R.string.recap_story_time_kicker),
        reveal
    )
    Spacer(Modifier.height(16.dp))
    if (personality != null) {
        Big(stringResource(personalityTitle(personality)), size = 46, modifier = Modifier.rise(reveal, 1))
        Spacer(Modifier.height(6.dp))
        Line(stringResource(personalityBody(personality)), Modifier.rise(reveal, 2))
    }
    // Four bars: morning, afternoon, evening, night.
    val total = data.dayParts.values.sum().coerceAtLeast(1L)
    val maxPart = data.dayParts.values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Row(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        DayPart.entries.forEachIndexed { index, part ->
            val ms = data.dayParts[part] ?: 0L
            val isTop = ms == maxPart && ms > 0L
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.recap_story_percent, (ms * 100f / total).roundToInt()),
                    style = YuyuType.label,
                    color = if (isTop) StoryText else StoryMuted,
                    modifier = Modifier.rise(reveal, index + 3)
                )
                Spacer(Modifier.height(6.dp))
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight((ms.toFloat() / maxPart).coerceIn(0.04f, 1f))
                            .graphicsLayer {
                                scaleY = (reveal() * 1.4f - index * 0.1f).coerceIn(0f, 1f)
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                            }
                            .clip(YuyuShapes.md)
                            .background(if (isTop) StoryText else StoryText.copy(alpha = 0.35f))
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(dayPartLabel(part)), style = YuyuType.caption, color = StoryMuted, maxLines = 1)
            }
        }
    }
    data.peakHour?.let { Line(stringResource(R.string.recap_story_peak_hour, formatHour(it)), Modifier.rise(reveal, 7)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.StreakPage(data: RecapData, reveal: () -> Float) {
    val streak = data.longestStreak ?: return
    Kicker(stringResource(R.string.recap_story_streak_kicker), reveal)
    Spacer(Modifier.weight(1f))
    Big(streak.days.toString(), size = 120, maxLines = 1, modifier = Modifier.rise(reveal, 1))
    Text(pluralStringResource(R.plurals.recap_story_days_unit, streak.days), style = YuyuType.h2, color = StoryText, modifier = Modifier.rise(reveal, 1))
    Spacer(Modifier.height(8.dp))
    val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    Line(stringResource(R.string.recap_story_date_range, streak.start.format(fmt), streak.end.format(fmt)), Modifier.rise(reveal, 2))
    Spacer(Modifier.height(20.dp))
    // One dot per day for weeks and months.
    if (data.dayCount <= 31) {
        FlowRow(
            Modifier.rise(reveal, 3),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (i in 0 until data.dayCount) {
                val day = data.startDate.plusDays(i.toLong())
                val active = day in data.activeDates
                val inStreak = !day.isBefore(streak.start) && !day.isAfter(streak.end)
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                inStreak -> StoryText
                                active -> StoryText.copy(alpha = 0.55f)
                                else -> StoryText.copy(alpha = 0.15f)
                            }
                        )
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
    Line(stringResource(R.string.recap_story_active_days, data.activeDays, data.dayCount), Modifier.rise(reveal, 4))
    if (data.currentStreakDays >= 2) {
        Line(pluralStringResource(R.plurals.recap_story_current_streak, data.currentStreakDays, data.currentStreakDays), Modifier.rise(reveal, 5))
    }
    Spacer(Modifier.weight(1f))
}

@Composable
private fun ColumnScope.DiscoveriesPage(data: RecapData, reveal: () -> Float, onPlay: RecapPlay) {
    Kicker(stringResource(R.string.recap_story_discoveries_kicker), reveal)
    Spacer(Modifier.weight(1f))
    Big(formatNumber(data.newSongCount.toLong()), size = 96, maxLines = 1, modifier = Modifier.rise(reveal, 1))
    Text(pluralStringResource(R.plurals.recap_story_new_songs_unit, data.newSongCount), style = YuyuType.h3, color = StoryText, modifier = Modifier.rise(reveal, 1))
    if (data.newArtistCount > 0) {
        Line(pluralStringResource(R.plurals.recap_story_new_artists, data.newArtistCount, data.newArtistCount), Modifier.rise(reveal, 2))
    }
    if (data.discoveries.isNotEmpty()) {
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.recap_story_best_new_find).uppercase(), style = YuyuType.overline, color = StoryMuted, modifier = Modifier.rise(reveal, 3))
        data.discoveries.forEachIndexed { index, song ->
            RankRow(index + 1, song.title, song.artist, song.artUri, round = false, modifier = Modifier.rise(reveal, index + 4))
        }
    }
    Spacer(Modifier.weight(1f))
    val playable = data.discoveries.mapNotNull { it.song }
    if (playable.isNotEmpty()) {
        PlayButton(
            text = stringResource(R.string.recap_story_play_discoveries),
            songs = playable,
            start = null,
            queueName = stringResource(R.string.recap_story_queue_discoveries),
            onPlay = onPlay,
            modifier = Modifier.rise(reveal, 7)
        )
    }
}

@Composable
private fun ColumnScope.SkipsPage(data: RecapData, reveal: () -> Float) {
    Kicker(stringResource(R.string.recap_story_skips_kicker), reveal)
    Line(stringResource(R.string.recap_story_skips_body), Modifier.rise(reveal, 1))
    Spacer(Modifier.weight(1f))
    data.mostSkipped.forEachIndexed { index, item ->
        RankRow(
            index + 1,
            item.song.title,
            "${item.song.artist} · ${pluralStringResource(R.plurals.recap_story_skip_count, item.skips, item.skips)}",
            item.song.artUri,
            round = false,
            modifier = Modifier.rise(reveal, index + 2)
        )
    }
    Spacer(Modifier.height(20.dp))
    if (data.startedCount > 0) {
        val rate = data.skipRate
        Line(stringResource(R.string.recap_story_skip_rate, (rate * 100).roundToInt()), Modifier.rise(reveal, 5))
        Text(
            stringResource(if (rate < 0.2f) R.string.recap_story_skip_low else if (rate < 0.45f) R.string.recap_story_skip_mid else R.string.recap_story_skip_high),
            style = YuyuType.h3,
            color = StoryText,
            modifier = Modifier.rise(reveal, 6)
        )
    }
    Spacer(Modifier.weight(1f))
}

@Composable
private fun ColumnScope.SourcesPage(data: RecapData, reveal: () -> Float) {
    Kicker(stringResource(R.string.recap_story_sources_kicker), reveal)
    Spacer(Modifier.weight(1f))
    data.sources.firstOrNull()?.let { top ->
        Big(stringResource(R.string.recap_story_percent, (top.share * 100).roundToInt()), size = 96, maxLines = 1, modifier = Modifier.rise(reveal, 1))
        Text(stringResource(sourceLabel(top.source)), style = YuyuType.h2, color = StoryText, modifier = Modifier.rise(reveal, 1))
        Spacer(Modifier.height(24.dp))
    }
    data.sources.forEachIndexed { index, share ->
        ShareBar(
            label = stringResource(sourceLabel(share.source)),
            value = formatDuration(share.durationMs),
            share = share.share,
            reveal = reveal,
            step = index + 2,
            highlight = index == 0
        )
    }
    Spacer(Modifier.weight(1f))
}

@Composable
private fun ColumnScope.SummaryPage(
    data: RecapData,
    reveal: () -> Float,
    artColors: Map<String, RecapArtColors>,
    onPlay: RecapPlay,
    onReplay: () -> Unit,
) {
    val layer = rememberGraphicsLayer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chooser = stringResource(R.string.recap_story_share_chooser)
    val failed = stringResource(R.string.recap_story_share_failed)

    Box(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .rise(reveal, 0)
    ) {
        // Only the card is recorded, so the shared image has no buttons or blurred backdrop.
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
        ) {
            SummaryCard(data, artColors)
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(
        Modifier.fillMaxWidth().rise(reveal, 2),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        YuyuButton(
            text = stringResource(R.string.recap_story_share_card),
            onClick = {
                scope.launch {
                    shareRecapLayer(context, layer, "recap_${data.selection.period.routeValue}_${data.selection.offset}", chooser, failed)
                }
            },
            style = YuyuButtonStyle.Inverse,
            icon = rememberVectorPainter(Icons.Rounded.IosShare),
        )
        val playable = data.playableTopSongs
        if (playable.isNotEmpty()) {
            PlayButton(
                text = stringResource(R.string.recap_story_play_top),
                songs = playable,
                start = null,
                queueName = stringResource(R.string.recap_story_queue_name),
                onPlay = onPlay,
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        YuyuButton(
            text = stringResource(R.string.recap_story_watch_again),
            onClick = onReplay,
            style = YuyuButtonStyle.Secondary,
            size = YuyuButtonSize.Small,
            icon = rememberVectorPainter(Icons.Rounded.Replay),
        )
    }
}

/** The shareable card: one image with the period's headline numbers. */
@Composable
private fun SummaryCard(data: RecapData, artColors: Map<String, RecapArtColors>) {
    val topArt = data.topSongs.firstOrNull()?.artUri
    val colors = topArt?.let { artColors[it] }
    val brush = remember(colors) {
        if (colors != null) Brush.linearGradient(
            listOf(lerp(Color(colors.primary), Color.Black, 0.2f), lerp(Color(colors.secondary), Color.Black, 0.55f))
        ) else fallbackGradient(data.selection.period.ordinal + 2)
    }
    BoxWithConstraints(Modifier.fillMaxSize().clip(YuyuShapes.xxl).background(brush)) {
        val compact = maxHeight < 520.dp
        val listSize = if (compact) 3 else 5
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                YuyuArt(model = topArt, title = data.topSongs.firstOrNull()?.title ?: "LMusic", size = if (compact) 64.dp else 84.dp, shape = YuyuShapes.lg)
                Column(Modifier.weight(1f)) {
                    Text(periodTitle(data.selection, data.startDate).uppercase(), style = YuyuType.overline, color = StoryMuted, maxLines = 1)
                    Text(stringResource(summaryTitle(data.selection.period)), style = YuyuType.h2, color = StoryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
            Text(stringResource(R.string.recap_story_sum_minutes).uppercase(), style = YuyuType.overline, color = StoryMuted)
            Text(formatNumber(data.totalMinutes), style = YuyuType.display(if (compact) 40.sp else 52.sp), color = StoryText, maxLines = 1)
            Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SummaryList(stringResource(R.string.recap_story_sum_top_artists), data.topArtists.take(listSize).map { it.name }, Modifier.weight(1f))
                SummaryList(stringResource(R.string.recap_story_sum_top_songs), data.topSongs.take(listSize).map { it.title }, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SummaryFact(
                    stringResource(R.string.recap_story_sum_top_genre),
                    data.genres.firstOrNull()?.name ?: "—",
                    Modifier.weight(1f)
                )
                SummaryFact(
                    stringResource(R.string.recap_story_sum_streak),
                    data.longestStreak?.let { pluralStringResource(R.plurals.recap_story_days_count, it.days, it.days) } ?: "—",
                    Modifier.weight(1f)
                )
            }
            data.personality?.let {
                Spacer(Modifier.height(8.dp))
                SummaryFact(stringResource(R.string.recap_story_sum_personality), stringResource(personalityTitle(it)), Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.recap_story_watermark), style = YuyuType.caption, color = StoryMuted)
        }
    }
}

@Composable
private fun SummaryList(title: String, items: List<String>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title.uppercase(), style = YuyuType.overline, color = StoryMuted, maxLines = 1)
        items.forEachIndexed { index, item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", style = YuyuType.label, color = StoryMuted, modifier = Modifier.width(18.dp))
                Text(item, style = YuyuType.label, color = StoryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SummaryFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label.uppercase(), style = YuyuType.overline, color = StoryMuted, maxLines = 1)
        Text(value, style = YuyuType.title, color = StoryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
