package com.twilighty.lmusic.presentation.equalizer

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.dsp.EqMode
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics

/** Corner radius of the screen's cards. */
internal val EqCardShape = RoundedCornerShape(28.dp)

/** Side margin of everything on the screen. */
internal val EqScreenMargin = 16.dp

/** A rounded surfaceContainer card; the building block of the screen. */
@Composable
internal fun EqCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = EqCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
internal fun EqSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** "plus 3.0 decibels", for screen readers. */
@Composable
internal fun spokenDb(db: Float): String {
    val number = formatDbValue(db).trimStart('+', '−')
    val tenths = Math.round(db * 10f)
    return when {
        tenths > 0 -> stringResource(R.string.equalizer_a11y_db_plus, number)
        tenths < 0 -> stringResource(R.string.equalizer_a11y_db_minus, number)
        else -> stringResource(R.string.equalizer_a11y_db_zero)
    }
}

/** "250 hertz" / "1.2 kilohertz", for screen readers. */
@Composable
internal fun spokenFrequency(hz: Float): String = stringResource(
    if (isKilohertz(hz)) R.string.equalizer_a11y_kilohertz else R.string.equalizer_a11y_hertz,
    formatFrequencyValue(hz),
)

/**
 * A labelled horizontal slider: name on the left, current value on the right, slider below.
 *
 * [onValueChange] is called live while dragging and [onValueChangeFinished] once on release, so
 * callers can make the whole drag one undo step. [detent] gives a haptic tick when the thumb
 * reaches or passes that value (0 dB, centre balance). [step] snaps the value while dragging.
 * [onValueClick] makes the value tappable, for typing an exact number.
 */
@Composable
internal fun EqSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    detent: Float? = null,
    step: Float? = null,
    spokenValue: String = valueText,
    onValueClick: (() -> Unit)? = null,
) {
    val haptics = LocalLMusicHaptics.current
    val description = stringResource(R.string.equalizer_a11y_slider, label, spokenValue)
    val contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.5f)

    fun change(requested: Float) {
        val snapped = if (step != null) snapTo(requested, step) else requested
        val newValue = snapped.coerceIn(valueRange.start, valueRange.endInclusive)
        if (newValue == value) return
        if (detent != null && crossedDetent(value, newValue, detent)) haptics.seekTick()
        onValueChange(newValue)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val valueStyle = MaterialTheme.typography.labelLarge
            if (onValueClick != null && enabled) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            onClickLabel = stringResource(R.string.equalizer_enter_value),
                            role = Role.Button,
                            onClick = onValueClick,
                        )
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = valueText, style = valueStyle, color = MaterialTheme.colorScheme.primary)
                }
            } else {
                Text(
                    text = valueText,
                    style = valueStyle,
                    color = if (enabled) MaterialTheme.colorScheme.primary else contentColor,
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = { change(it) },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics {
                    contentDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                        range = valueRange,
                    )
                    if (enabled) {
                        setProgress { requested ->
                            change(requested.coerceIn(valueRange.start, valueRange.endInclusive))
                            onValueChangeFinished()
                            true
                        }
                    }
                },
        )
    }
}

/** A title, an optional second line and a switch; the whole row toggles. */
@Composable
internal fun EqSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val haptics = LocalLMusicHaptics.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    haptics.toggle(it)
                    onCheckedChange(it)
                },
            )
            .heightIn(min = 56.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Simple / Graphic / Parametric. */
@Composable
internal fun EqModeSelector(
    mode: EqMode,
    onModeSelected: (EqMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalLMusicHaptics.current
    val modes = EqMode.entries
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, item ->
            SegmentedButton(
                selected = item == mode,
                onClick = {
                    if (item != mode) {
                        haptics.selection()
                        onModeSelected(item)
                    }
                },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                // No tick icon: three labels would not fit beside it on a phone.
                icon = {},
                label = {
                    Text(
                        text = stringResource(modeLabel(item)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@StringRes
private fun modeLabel(mode: EqMode): Int = when (mode) {
    EqMode.SIMPLE -> R.string.equalizer_mode_simple
    EqMode.GRAPHIC -> R.string.equalizer_mode_graphic
    EqMode.PARAMETRIC -> R.string.equalizer_mode_parametric
}

/**
 * A scrolling row of preset chips. "Custom" leads the row while the curve matches no preset, and
 * the last chip opens the full preset list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EqPresetChips(
    presets: List<EqPreset>,
    selectedPresetId: String?,
    onPresetSelected: (EqPreset) -> Unit,
    onManageClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalLMusicHaptics.current
    val listState = rememberLazyListState()
    val isCustom = presets.none { it.id == selectedPresetId }

    // Bring the selected chip into view when the selection changes (preset applied, undo, import).
    LaunchedEffect(selectedPresetId, presets.size) {
        val index = presets.indexOfFirst { it.id == selectedPresetId }
        if (index >= 0) listState.animateScrollToItem(index) else listState.animateScrollToItem(0)
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(horizontal = EqScreenMargin),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isCustom) {
            item(key = "custom") {
                PresetChip(label = stringResource(R.string.equalizer_preset_custom), selected = true, onClick = {})
            }
        }
        items(presets, key = { "preset_${it.id}" }) { preset ->
            PresetChip(
                label = presetDisplayName(preset),
                selected = preset.id == selectedPresetId,
                onClick = {
                    haptics.selection()
                    onPresetSelected(preset)
                },
            )
        }
        item(key = "manage") {
            AssistChip(
                onClick = onManageClick,
                label = { Text(stringResource(R.string.equalizer_presets_all)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                },
            )
        }
    }
}

@Composable
private fun PresetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label, maxLines = 1) },
        // The tick marks the selection for people who cannot tell the colours apart.
        leadingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else {
            null
        },
    )
}

/** Built-in presets are translated by id; the user's keep the name they were given. */
@Composable
internal fun presetDisplayName(preset: EqPreset): String {
    val resource = if (preset.builtIn) builtInPresetName(preset.id) else null
    return if (resource != null) stringResource(resource) else preset.name
}

@StringRes
private fun builtInPresetName(id: String): Int? = when (id) {
    "flat" -> R.string.equalizer_preset_flat
    "bass_boost" -> R.string.equalizer_preset_bass_boost
    "bass_reducer" -> R.string.equalizer_preset_bass_reducer
    "treble_boost" -> R.string.equalizer_preset_treble_boost
    "treble_reducer" -> R.string.equalizer_preset_treble_reducer
    "vocal" -> R.string.equalizer_preset_vocal
    "rock" -> R.string.equalizer_preset_rock
    "pop" -> R.string.equalizer_preset_pop
    "jazz" -> R.string.equalizer_preset_jazz
    "classical" -> R.string.equalizer_preset_classical
    "electronic" -> R.string.equalizer_preset_electronic
    "hip_hop" -> R.string.equalizer_preset_hip_hop
    "acoustic" -> R.string.equalizer_preset_acoustic
    "rnb" -> R.string.equalizer_preset_rnb
    "dance" -> R.string.equalizer_preset_dance
    "metal" -> R.string.equalizer_preset_metal
    "loudness" -> R.string.equalizer_preset_loudness
    "small_speakers" -> R.string.equalizer_preset_small_speakers
    "late_night" -> R.string.equalizer_preset_late_night
    "podcast" -> R.string.equalizer_preset_podcast
    else -> null
}
