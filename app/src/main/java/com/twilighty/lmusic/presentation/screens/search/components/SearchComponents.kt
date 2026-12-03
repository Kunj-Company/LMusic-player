package com.twilighty.lmusic.presentation.screens.search.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuAvatar
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuSectionHeader
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuType

/** Side margin of every Search row; horizontal rows use it as content padding so they scroll edge to edge. */
val SearchGutter: Dp = 16.dp

/** How well a title matches the query, for picking the "Top result". */
object SearchMatch {
    /** 0 = same text, 1 = starts with the query, 2 = a word starts with it; null = not a top-result match. */
    fun rank(query: String, text: String): Int? {
        val q = normalize(query)
        val t = normalize(text)
        if (q.isEmpty() || t.isEmpty()) return null
        return when {
            t == q -> 0
            t.startsWith(q) -> 1
            t.split(' ').any { it.startsWith(q) } -> 2
            else -> null
        }
    }

    // Compiled once: ranking a result list calls normalize() twice per candidate.
    private val whitespaceRuns = Regex("\\s+")

    private fun normalize(text: String): String =
        text.trim().lowercase().replace(whitespaceRuns, " ")
}

/** Section title with an optional "See all"-style action, padded like the rest of Search. */
@Composable
fun SearchSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    YuyuSectionHeader(
        title = title,
        actionLabel = actionLabel,
        onAction = onAction,
        modifier = modifier.padding(start = SearchGutter, end = SearchGutter - 8.dp, top = 20.dp, bottom = 8.dp),
    )
}

/**
 * A recent search: a clock in a soft circle, the query, an arrow that puts the query in the search
 * box to edit (when [onFill] is set), and an x that removes it.
 */
@Composable
fun SearchHistoryRow(
    text: String,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    onFill: (() -> Unit)? = null,
) {
    SearchTextRow(
        text = text,
        leadingIcon = { SearchSoftIcon(Icons.Rounded.Schedule) },
        onClick = onClick,
        modifier = modifier,
        trailing = {
            if (onFill != null) {
                YuyuIconButton(
                    imageVector = Icons.Rounded.NorthWest,
                    contentDescription = stringResource(R.string.search_rv_fill_query),
                    onClick = onFill,
                    size = 40.dp,
                    iconSize = 18.dp,
                    tint = Yuyu.textMuted,
                )
            }
            YuyuIconButton(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.cd_delete_search_history_item),
                onClick = onRemove,
                size = 40.dp,
                iconSize = 18.dp,
                tint = Yuyu.textMuted,
            )
        },
    )
}

/** A small icon in a soft round chip, the leading mark of Search's text rows. */
@Composable
private fun SearchSoftIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Yuyu.muted),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Yuyu.textSecondary, modifier = Modifier.size(18.dp))
    }
}

/** "Show more" / "Show less" under a shortened list. */
@Composable
fun SearchShowMoreRow(expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchGutter - 4.dp)
            .heightIn(min = 44.dp)
            .clip(YuyuShapes.lg)
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(if (expanded) R.string.search_rv_show_less else R.string.search_rv_show_more),
            style = YuyuType.label,
            color = Yuyu.textSecondary,
        )
        Icon(
            if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = Yuyu.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** A service suggestion for the text being typed; tapping searches for it. */
@Composable
fun SearchSuggestionRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SearchTextRow(
        text = text,
        leadingIcon = { SearchSoftIcon(Icons.Rounded.Search) },
        onClick = onClick,
        modifier = modifier,
        trailing = {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.NorthWest,
                    contentDescription = stringResource(R.string.search_rv_use_suggestion),
                    tint = Yuyu.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
    )
}

@Composable
private fun SearchTextRow(
    text: String,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchGutter - 8.dp)
            .heightIn(min = 56.dp)
            .clip(YuyuShapes.lg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leadingIcon()
        Text(
            text,
            style = YuyuType.body,
            color = Yuyu.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
    }
}

/** Flat result row: leading art, title, muted meta, and an optional round play button. */
@Composable
fun SearchResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onPlay: (() -> Unit)? = null,
    playContentDescription: String? = null,
    accentPlay: Boolean = false,
    highlighted: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchGutter - 4.dp)
            .heightIn(min = 68.dp)
            .clip(YuyuShapes.lg)
            .then(if (highlighted) Modifier.background(Yuyu.subtle) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, style = YuyuType.title, color = if (highlighted) Yuyu.accentText else Yuyu.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = YuyuType.meta, color = Yuyu.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onPlay != null) {
            YuyuIconButton(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = playContentDescription ?: stringResource(R.string.search_rv_play),
                onClick = onPlay,
                style = if (accentPlay) YuyuIconButtonStyle.Accent else YuyuIconButtonStyle.Tonal,
                size = 40.dp,
                iconSize = 22.dp,
            )
        }
    }
}

/** The "Top result": large art, title, what it is, and a play button. */
@Composable
fun SearchTopResultCard(
    title: String,
    typeLabel: String,
    art: @Composable () -> Unit,
    onClick: () -> Unit,
    onPlay: (() -> Unit)?,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchGutter)
            .clip(YuyuShapes.xl)
            .background(Yuyu.subtle)
            .border(if (highlighted) 1.5.dp else 1.dp, if (highlighted) Yuyu.accentText else Yuyu.border, YuyuShapes.xl)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        art()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = YuyuType.h3, color = if (highlighted) Yuyu.accentText else Yuyu.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(typeLabel, style = YuyuType.meta, color = Yuyu.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onPlay != null) {
            YuyuIconButton(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.search_rv_play),
                onClick = onPlay,
                style = YuyuIconButtonStyle.Accent,
                size = 52.dp,
                iconSize = 28.dp,
            )
        }
    }
}

/** Artist in a horizontal row: round avatar with the name (and meta) under it. */
@Composable
fun SearchArtistBubble(
    name: String,
    imageModel: Any?,
    meta: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
    highlighted: Boolean = false,
) {
    Column(
        modifier = modifier
            .width(size + 8.dp)
            .clip(YuyuShapes.lg)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YuyuAvatar(
            model = imageModel,
            name = name,
            size = size,
            modifier = if (highlighted) Modifier.border(2.dp, Yuyu.accentText, CircleShape) else Modifier,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            name,
            style = YuyuType.label,
            color = if (highlighted) Yuyu.accentText else Yuyu.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
        if (meta.isNotBlank()) {
            Text(
                meta,
                style = YuyuType.caption,
                color = Yuyu.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
        }
    }
}
