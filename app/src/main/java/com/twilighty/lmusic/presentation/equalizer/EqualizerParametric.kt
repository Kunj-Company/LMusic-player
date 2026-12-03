package com.twilighty.lmusic.presentation.equalizer

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.dsp.EqBand
import com.twilighty.lmusic.data.dsp.EqFilterType
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.convertedToParametric
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics

private const val NEW_BAND_Q = 1.41f

private enum class BandField { FREQUENCY, GAIN, Q }

/**
 * PARAMETRIC mode: the list of free bands and, under it, the editor for the selected one.
 * [selectedBand] is an index into the profile's parametric bands, or -1.
 */
@Composable
internal fun ParametricSection(
    profile: EqProfile,
    selectedBand: Int,
    onSelectBand: (Int) -> Unit,
    onUpdate: ((EqProfile) -> EqProfile) -> Unit,
    onCommit: () -> Unit,
    onEdit: ((EqProfile) -> EqProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalLMusicHaptics.current
    val bands = profile.parametricBands
    val canAdd = bands.size < EqLimits.MAX_PARAMETRIC_BANDS
    var confirmCopy by rememberSaveable { mutableStateOf(false) }

    fun changeBand(index: Int, live: Boolean, transform: (EqBand) -> EqBand) {
        val change: (EqProfile) -> EqProfile = { current ->
            val band = current.parametricBands.getOrNull(index)
            if (band == null) {
                current
            } else {
                val updated = current.parametricBands.toMutableList()
                updated[index] = transform(band)
                current.copy(parametricBands = updated, presetId = null)
            }
        }
        if (live) onUpdate(change) else onEdit(change)
    }

    fun copyFromGraphic() {
        onEdit { it.convertedToParametric().copy(presetId = null) }
        onSelectBand(-1)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EqSectionTitle(stringResource(R.string.equalizer_bands_title), modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(
                        R.string.equalizer_parametric_count,
                        bands.size,
                        EqLimits.MAX_PARAMETRIC_BANDS,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (bands.isEmpty()) {
                Text(
                    text = stringResource(R.string.equalizer_parametric_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    bands.forEachIndexed { index, band ->
                        BandRow(
                            number = index + 1,
                            band = band,
                            selected = index == selectedBand,
                            onClick = {
                                haptics.selection()
                                onSelectBand(if (index == selectedBand) -1 else index)
                            },
                            onEnabledChange = { enabled ->
                                haptics.toggle(enabled)
                                changeBand(index, live = false) { it.copy(enabled = enabled) }
                            },
                            onDelete = {
                                onEdit { current ->
                                    current.copy(
                                        parametricBands = current.parametricBands.filterIndexed { i, _ -> i != index },
                                        presetId = null,
                                    )
                                }
                                onSelectBand(
                                    when {
                                        selectedBand == index -> -1
                                        selectedBand > index -> selectedBand - 1
                                        else -> selectedBand
                                    },
                                )
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            ParametricActions(
                canAdd = canAdd,
                onAdd = {
                    onEdit { current ->
                        if (current.parametricBands.size >= EqLimits.MAX_PARAMETRIC_BANDS) {
                            current
                        } else {
                            val band = EqBand(
                                type = EqFilterType.PEAK,
                                freqHz = largestGapFrequency(current.parametricBands.map { it.freqHz }),
                                gainDb = 0f,
                                q = NEW_BAND_Q,
                            )
                            current.copy(parametricBands = current.parametricBands + band, presetId = null)
                        }
                    }
                    // The new band is last; select it so its editor opens.
                    onSelectBand(bands.size)
                },
                onCopyFromGraphic = { if (bands.isEmpty()) copyFromGraphic() else confirmCopy = true },
            )
        }

        val selected = bands.getOrNull(selectedBand)
        if (selected != null) {
            BandEditor(
                number = selectedBand + 1,
                band = selected,
                onLiveChange = { transform -> changeBand(selectedBand, live = true, transform) },
                onChange = { transform -> changeBand(selectedBand, live = false, transform) },
                onCommit = onCommit,
            )
        }
    }

    if (confirmCopy) {
        EqConfirmDialog(
            title = stringResource(R.string.equalizer_copy_graphic_title),
            message = stringResource(R.string.equalizer_copy_graphic_message),
            confirmLabel = stringResource(R.string.equalizer_copy_graphic_confirm),
            onConfirm = { copyFromGraphic() },
            onDismiss = { confirmCopy = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParametricActions(canAdd: Boolean, onAdd: () -> Unit, onCopyFromGraphic: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FilledTonalButton(onClick = onAdd, enabled = canAdd, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.equalizer_add_band))
        }
        TextButton(onClick = onCopyFromGraphic, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.equalizer_copy_graphic))
        }
    }
}

/** "Peak" on the first line, "1.2 kHz · +3.0 dB · Q 1.41" on the second. */
@Composable
private fun BandRow(
    number: Int,
    band: EqBand,
    selected: Boolean,
    onClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val summary = buildString {
        append(formatFrequency(band.freqHz))
        if (band.type.hasGain()) append(" · ").append(formatDb(band.gainDb))
        append(" · Q ").append(formatQ(band.q))
    }
    val typeName = stringResource(filterTypeName(band.type))
    val rowDescription = stringResource(R.string.equalizer_a11y_band_row, number, typeName, summary)
    val switchDescription = stringResource(R.string.equalizer_a11y_band_enabled, number)

    Surface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        // The outline marks the selected row for people who cannot tell the two fills apart.
        border = if (selected) BorderStroke(2.dp, colors.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (selected) colors.primary else colors.surfaceContainerHighest,
                    contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = number.toString(), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clearAndSetSemantics { contentDescription = rowDescription },
            ) {
                Text(
                    text = typeName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = band.enabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.semantics { contentDescription = switchDescription },
            )
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.equalizer_delete_band, number),
                )
            }
        }
    }
}

/** Type, frequency, gain and Q of one band. The values can be tapped to type an exact number. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BandEditor(
    number: Int,
    band: EqBand,
    onLiveChange: ((EqBand) -> EqBand) -> Unit,
    onChange: ((EqBand) -> EqBand) -> Unit,
    onCommit: () -> Unit,
) {
    val haptics = LocalLMusicHaptics.current
    var editing by remember { mutableStateOf<BandField?>(null) }
    val gainLimit = EqLimits.PARAMETRIC_GAIN_DB

    EqCard {
        EqSectionTitle(stringResource(R.string.equalizer_band_editor_title, number))
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            EqFilterType.entries.forEach { type ->
                val selected = type == band.type
                FilterChip(
                    selected = selected,
                    onClick = {
                        if (!selected) {
                            haptics.selection()
                            onChange { it.copy(type = type) }
                        }
                    },
                    label = { Text(stringResource(filterTypeName(type))) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        EqSliderRow(
            label = stringResource(R.string.equalizer_frequency),
            valueText = formatFrequency(band.freqHz),
            value = logFraction(band.freqHz, EqLimits.MIN_FREQ_HZ, EqLimits.MAX_FREQ_HZ),
            valueRange = 0f..1f,
            onValueChange = { fraction ->
                val freq = roundFrequency(logValue(fraction, EqLimits.MIN_FREQ_HZ, EqLimits.MAX_FREQ_HZ))
                onLiveChange { it.copy(freqHz = freq) }
            },
            onValueChangeFinished = onCommit,
            spokenValue = spokenFrequency(band.freqHz),
            onValueClick = { editing = BandField.FREQUENCY },
        )
        if (band.type.hasGain()) {
            EqSliderRow(
                label = stringResource(R.string.equalizer_gain),
                valueText = formatDb(band.gainDb),
                value = band.gainDb,
                valueRange = -gainLimit..gainLimit,
                onValueChange = { gain -> onLiveChange { it.copy(gainDb = gain) } },
                onValueChangeFinished = onCommit,
                detent = 0f,
                step = 0.1f,
                spokenValue = spokenDb(band.gainDb),
                onValueClick = { editing = BandField.GAIN },
            )
        }
        EqSliderRow(
            label = stringResource(R.string.equalizer_q),
            valueText = formatQ(band.q),
            value = logFraction(band.q, EqLimits.MIN_Q, EqLimits.MAX_Q),
            valueRange = 0f..1f,
            onValueChange = { fraction ->
                val q = snapTo(logValue(fraction, EqLimits.MIN_Q, EqLimits.MAX_Q), 0.01f)
                    .coerceIn(EqLimits.MIN_Q, EqLimits.MAX_Q)
                onLiveChange { it.copy(q = q) }
            },
            onValueChangeFinished = onCommit,
            onValueClick = { editing = BandField.Q },
        )
        Text(
            text = stringResource(R.string.equalizer_q_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    when (editing) {
        BandField.FREQUENCY -> EqNumberDialog(
            title = stringResource(R.string.equalizer_frequency),
            initialText = formatFrequencyValue(band.freqHz).let { if (isKilohertz(band.freqHz)) "${it}k" else it },
            supportingText = stringResource(R.string.equalizer_frequency_entry_hint),
            parse = { text ->
                parseFrequency(text)?.takeIf { it in EqLimits.MIN_FREQ_HZ..EqLimits.MAX_FREQ_HZ }
            },
            onConfirm = { freq -> onChange { it.copy(freqHz = freq) } },
            onDismiss = { editing = null },
        )
        BandField.GAIN -> EqNumberDialog(
            title = stringResource(R.string.equalizer_gain),
            initialText = formatDbValue(band.gainDb),
            supportingText = stringResource(
                R.string.equalizer_gain_entry_hint,
                formatDbValue(-gainLimit),
                formatDbValue(gainLimit),
            ),
            parse = { text -> parseNumber(text)?.takeIf { it in -gainLimit..gainLimit } },
            onConfirm = { gain -> onChange { it.copy(gainDb = gain) } },
            onDismiss = { editing = null },
        )
        BandField.Q -> EqNumberDialog(
            title = stringResource(R.string.equalizer_q),
            initialText = formatQ(band.q),
            supportingText = stringResource(
                R.string.equalizer_q_entry_hint,
                formatQ(EqLimits.MIN_Q),
                formatQ(EqLimits.MAX_Q),
            ),
            parse = { text -> parseNumber(text)?.takeIf { it in EqLimits.MIN_Q..EqLimits.MAX_Q } },
            onConfirm = { q -> onChange { it.copy(q = q) } },
            onDismiss = { editing = null },
        )
        null -> Unit
    }
}

@StringRes
internal fun filterTypeName(type: EqFilterType): Int = when (type) {
    EqFilterType.PEAK -> R.string.equalizer_type_peak
    EqFilterType.LOW_SHELF -> R.string.equalizer_type_low_shelf
    EqFilterType.HIGH_SHELF -> R.string.equalizer_type_high_shelf
    EqFilterType.LOW_PASS -> R.string.equalizer_type_low_pass
    EqFilterType.HIGH_PASS -> R.string.equalizer_type_high_pass
    EqFilterType.NOTCH -> R.string.equalizer_type_notch
}
