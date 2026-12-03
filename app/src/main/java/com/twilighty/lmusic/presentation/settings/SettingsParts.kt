package com.twilighty.lmusic.presentation.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.haptics.HapticSheetLifecycleEffect
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics
import com.twilighty.lmusic.presentation.screens.ExpressiveSettingsGroup

// Shared pieces of the redesigned Settings. Read the guide at the top of SettingsPageScreen.kt
// first: it shows how these fit together on a page.
//
// Look: the same as the kit in presentation/screens/SettingsComponents.kt, so kit rows
// (SettingsItem, SwitchSettingItem, ThemeSelectorItem, SliderSettingsItem, ActionSettingsItem …)
// and these rows can sit in one group. Rows are surfaceContainerLow with a 10 dp radius, a group
// clips its rows to 24 dp and spaces them 2 dp apart, leading icons sit in a 40 dp
// surfaceContainerHigh box.

private val RowShape = RoundedCornerShape(10.dp)
private val GroupShape = RoundedCornerShape(24.dp)
private const val DisabledAlpha = 0.6f

// ---------------------------------------------------------------------------------------------
// Headers and groups
// ---------------------------------------------------------------------------------------------

/** A section title above a group. Marked as a heading for screen readers. */
@Composable
fun SettingsSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(start = 12.dp, top = 8.dp, bottom = 4.dp)
            .semantics { heading() }
    )
}

/**
 * One group of rows: an optional [title] header, then the rows clipped to 24 dp corners and
 * spaced 2 dp apart, then 10 dp of space before the next group. Put every row of a page in one.
 *
 * This replaces the private `SettingsSubsection` of the old SettingsCategoryScreen.
 */
@Composable
fun SettingsGroup(
    title: String? = null,
    modifier: Modifier = Modifier,
    addBottomSpace: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (title != null) {
        SettingsSectionHeader(title)
    }
    ExpressiveSettingsGroup(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content
        )
    }
    if (addBottomSpace) {
        Spacer(modifier = Modifier.height(10.dp))
    }
}

/** A short explanatory paragraph between groups (not a row, not clickable). */
@Composable
fun SettingsNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 10.dp)
    )
}

// ---------------------------------------------------------------------------------------------
// Highlight (search results and deep links)
// ---------------------------------------------------------------------------------------------

/**
 * Where the highlighted row is and how strongly it is lit. Owned by the page scaffold; pages
 * never touch it, they only tag rows with [SettingsRow] / [settingsRow].
 */
@Stable
class SettingsHighlightState internal constructor() {
    /** The column holding the page's rows; row offsets are measured inside it. */
    internal var container: LayoutCoordinates? by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())

    /** The highlighted row, once it has been laid out. */
    internal var row: LayoutCoordinates? by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())

    /** 0 = not lit, 1 = fully lit. Animated once by the scaffold. */
    internal val pulse: Animatable<Float, AnimationVector1D> = Animatable(0f)

    internal var color: Color = Color.Transparent
    internal var cornerRadiusPx: Float = 0f

    /** Top of the highlighted row inside [container], or null while either is not laid out. */
    internal fun rowOffsetPx(): Float? {
        val container = container ?: return null
        val row = row ?: return null
        if (!container.isAttached || !row.isAttached) return null
        return container.localPositionOf(row, Offset.Zero).y
    }
}

/**
 * Tags a composable as the settings row [rowId] so search results and deep links can scroll to
 * it and light it up briefly. Costs nothing for rows that are not the highlighted one.
 *
 * Use this on rows that take a `modifier` (every row in this file). Kit rows that take none
 * go inside [SettingsRow] instead.
 */
fun Modifier.settingsRow(ctx: SettingsPageContext, rowId: String): Modifier {
    if (ctx.highlightRowId != rowId) return this
    val state = ctx.highlight
    return this
        .onGloballyPositioned { coordinates -> state.row = coordinates }
        .drawWithContent {
            drawContent()
            val strength = state.pulse.value
            if (strength > 0f) {
                drawRoundRect(
                    color = state.color.copy(alpha = 0.22f * strength),
                    cornerRadius = CornerRadius(state.cornerRadiusPx, state.cornerRadiusPx)
                )
            }
        }
}

/**
 * Wraps any row (or a parent row together with the rows that depend on it) and tags it as
 * [rowId]. See [settingsRow].
 *
 * ```
 * SettingsRow(ctx, "persistent_shuffle_enabled") {
 *     SwitchSettingItem(title = …, subtitle = …, checked = …, onCheckedChange = …)
 * }
 * ```
 */
@Composable
fun SettingsRow(
    ctx: SettingsPageContext,
    rowId: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .settingsRow(ctx, rowId),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content
    )
}

// ---------------------------------------------------------------------------------------------
// Rows
// ---------------------------------------------------------------------------------------------

/** The tinted icon the kit's rows use. Pass it as a row's `leadingIcon`. */
@Composable
fun SettingsLeadingIcon(icon: ImageVector) {
    Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
}

/** [SettingsLeadingIcon] for a drawable resource. */
@Composable
fun SettingsLeadingIcon(@DrawableRes iconRes: Int) {
    Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary
    )
}

/** The icon of a settings page, for rows that open it. */
@Composable
fun SettingsPageIcon(page: SettingsPage) {
    val vector = page.icon
    val res = page.iconRes
    if (vector != null) {
        SettingsLeadingIcon(vector)
    } else if (res != null) {
        SettingsLeadingIcon(res)
    }
}

@Composable
private fun LeadingIconBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .padding(end = 14.dp)
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun RowTexts(
    title: String,
    subtitle: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    below: (@Composable () -> Unit)? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else DisabledAlpha)
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else DisabledAlpha)
            )
        }
        if (below != null) {
            below()
        }
    }
}

/** The kit's "current value" pill (see ThemeSelectorItem). Silent for screen readers. */
@Composable
private fun ValuePill(value: String, enabled: Boolean, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = CircleShape,
        modifier = modifier.clearAndSetSemantics { }
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else DisabledAlpha),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/**
 * A row that opens something (a page, a screen, a dialog, a sheet) and shows the setting's
 * CURRENT VALUE. With `value = null` it is a plain navigation row.
 *
 * The whole row is one button; screen readers hear "title, subtitle, value".
 *
 * @param value the current value in a few words ("Dark", "2 s", "On"), or null for none.
 * @param subtitle one line saying what the setting does. Optional: a clear title needs none.
 * @param leadingIcon usually `{ SettingsLeadingIcon(Icons.Rounded.X) }`.
 * @param enabled false greys the row out and stops clicks; say why in [subtitle].
 * @param valueBelow put the value pill under the text instead of at the end of the row. Use it
 *   for values that can be long (more than ~14 characters).
 * @param showChevron the trailing arrow. Turn it off for rows that open a dialog or sheet.
 */
@Composable
fun SettingsValueRow(
    title: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    valueBelow: Boolean = false,
    showChevron: Boolean = true,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .clip(RowShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (value != null) stateDescription = value }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(16.dp)
        ) {
            if (leadingIcon != null) {
                LeadingIconBox(leadingIcon)
            }
            RowTexts(
                title = title,
                subtitle = subtitle,
                enabled = enabled,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                below = if (value != null && valueBelow) {
                    {
                        ValuePill(
                            value = value,
                            enabled = enabled,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                } else {
                    null
                }
            )
            if (value != null && !valueBelow) {
                ValuePill(
                    value = value,
                    enabled = enabled,
                    modifier = Modifier.widthIn(max = 148.dp)
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else DisabledAlpha),
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}

/**
 * A switch row. Same look as the kit's `SwitchSettingItem`, but the whole row is the switch
 * (one target, announced as a switch with its on/off state), the subtitle is optional and a
 * disabled row can say why.
 *
 * Switches apply at once: call the setter straight from [onCheckedChange].
 *
 * @param disabledReason shown instead of [subtitle] while [enabled] is false, e.g.
 *   "Turn on Crossfade first".
 */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    val haptics = LocalLMusicHaptics.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .clip(RowShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { newValue ->
                    haptics.toggle(newValue)
                    onCheckedChange(newValue)
                }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(16.dp)
        ) {
            if (leadingIcon != null) {
                LeadingIconBox(leadingIcon)
            }
            RowTexts(
                title = title,
                subtitle = if (!enabled && disabledReason != null) disabledReason else subtitle,
                enabled = enabled,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = {
                    Icon(
                        imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize)
                    )
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    checkedIconColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    uncheckedIconColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    }
}

/**
 * A value row that opens a bottom sheet to pick one of [options]. The sheet is the kit's
 * (the same one ThemeSelectorItem shows); this row adds `enabled`, an optional subtitle and
 * any key type.
 *
 * @param options key → label, in display order (`mapOf` / `associateWith` keep their order).
 * @param selected the current key. Its label is shown as the row's value.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SettingsChoiceRow(
    title: String,
    options: Map<T, String>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    valueBelow: Boolean = false,
) {
    var showSheet by remember { mutableStateOf(false) }

    SettingsValueRow(
        title = title,
        value = options[selected] ?: selected.toString(),
        onClick = { showSheet = true },
        modifier = modifier,
        subtitle = subtitle,
        leadingIcon = leadingIcon,
        enabled = enabled,
        valueBelow = valueBelow,
        showChevron = false,
    )

    if (showSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            HapticSheetLifecycleEffect()
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .semantics { heading() }
                )
                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    options.forEach { (key, label) ->
                        val isSelected = key == selected
                        Surface(
                            shape = GroupShape,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            contentColor = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .clip(GroupShape)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        onSelected(key)
                                        showSheet = false
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(imageVector = Icons.Rounded.Check, contentDescription = null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Advanced fold
// ---------------------------------------------------------------------------------------------

/**
 * The collapsed "Advanced" block at the bottom of a page. Use it only when it holds three or
 * more rows; with fewer, show them under a plain "Advanced" [SettingsGroup] instead.
 *
 * It is its own group (do not put it inside a [SettingsGroup]). It opens by itself when the
 * highlighted row is one of [rowIds], so every row inside MUST be tagged with [SettingsRow] /
 * [settingsRow] and listed in [rowIds].
 *
 * @param summary what is inside, shown while collapsed: "Minimum song duration, minimum tracks
 *   per album, .lrc scanning".
 * @param rowIds the ids of every row inside the fold.
 */
@Composable
fun SettingsAdvancedFold(
    ctx: SettingsPageContext,
    summary: String,
    rowIds: List<String>,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.settings2_advanced_title),
    expandedInitially: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val highlighted = ctx.highlightRowId
    var expanded by rememberSaveable {
        mutableStateOf(expandedInitially || (highlighted != null && highlighted in rowIds))
    }
    val expandedLabel = stringResource(R.string.settings2_state_expanded)
    val collapsedLabel = stringResource(R.string.settings2_state_collapsed)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(GroupShape),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RowShape)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    heading()
                    stateDescription = if (expanded) expandedLabel else collapsedLabel
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(16.dp)
            ) {
                LeadingIconBox { SettingsLeadingIcon(Icons.Rounded.Tune) }
                RowTexts(
                    title = title,
                    subtitle = if (expanded) null else summary,
                    enabled = true,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(if (expanded) 180f else 0f)
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content
            )
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
}

// ---------------------------------------------------------------------------------------------
// Cost notes
// ---------------------------------------------------------------------------------------------

/** What a setting costs the user. Said in plain words at the END of the row's subtitle. */
enum class SettingsCost(@StringRes val textRes: Int) {
    BATTERY(R.string.settings2_cost_battery),
    MOBILE_DATA(R.string.settings2_cost_mobile_data),
    PERFORMANCE(R.string.settings2_cost_performance),
    STORAGE(R.string.settings2_cost_storage),
}

/**
 * The subtitle for a row that has a cost: `costNote("Lyrics move with the music.",
 * SettingsCost.BATTERY)` gives "Lyrics move with the music. Uses more battery."
 * Always build cost subtitles with this so the wording stays the same everywhere.
 */
@Composable
fun costNote(subtitle: String, cost: SettingsCost): String =
    joinCostNote(subtitle, stringResource(cost.textRes))

/** [costNote] without Compose, for code that already has the cost text. */
fun joinCostNote(subtitle: String, costText: String): String {
    val base = subtitle.trim()
    if (base.isEmpty()) return costText
    val last = base.last()
    val sentence = if (last == '.' || last == '!' || last == '?') base else "$base."
    return "$sentence $costText"
}

// ---------------------------------------------------------------------------------------------
// Dialogs
// ---------------------------------------------------------------------------------------------

/**
 * The confirm dialog for actions that cannot be undone. The buttons name the outcome:
 * [confirmLabel] is "Reset lyrics" or "Rebuild database", never "OK" / "Confirm".
 *
 * Show it from a `var show by remember { mutableStateOf(false) }` in the page; [onConfirm] and
 * [onDismiss] must both hide it.
 */
@Composable
fun SettingsConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = stringResource(R.string.cancel),
    destructive: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Warning,
                contentDescription = null,
                tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
            )
        },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                }
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissLabel) }
        }
    )
}

// ---------------------------------------------------------------------------------------------
// Placeholder (stub pages only)
// ---------------------------------------------------------------------------------------------

/** What a page shows until its rows are moved in. Page files delete this call. */
@Composable
fun SettingsPagePlaceholder(ctx: SettingsPageContext) {
    SettingsNote(
        text = stringResource(
            R.string.settings2_page_placeholder,
            stringResource(ctx.page.titleRes)
        ),
        modifier = Modifier.padding(top = 8.dp)
    )
}
