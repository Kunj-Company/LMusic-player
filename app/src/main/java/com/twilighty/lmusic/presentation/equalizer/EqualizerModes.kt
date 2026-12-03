package com.twilighty.lmusic.presentation.equalizer

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.dsp.EqLayouts
import com.twilighty.lmusic.data.dsp.EqLimits
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.GraphicLayout
import com.twilighty.lmusic.data.dsp.ToneControl
import com.twilighty.lmusic.data.dsp.ToneMacro
import com.twilighty.lmusic.data.dsp.withLayout
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics

/** SIMPLE mode: Bass, Mid and Treble (macros over the graphic gains) and a bass boost. */
@Composable
internal fun SimpleSection(
    profile: EqProfile,
    onUpdate: ((EqProfile) -> EqProfile) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val limit = EqLimits.GRAPHIC_GAIN_DB
    EqCard(modifier = modifier) {
        EqSectionTitle(stringResource(R.string.equalizer_tone_title))
        Spacer(Modifier.height(12.dp))
        ToneControl.entries.forEach { control ->
            val value = remember(control, profile.graphicLayout, profile.graphicGains) {
                ToneMacro.value(control, profile.graphicLayout, profile.graphicGains).coerceIn(-limit, limit)
            }
            EqSliderRow(
                label = stringResource(toneLabel(control)),
                valueText = formatDb(value),
                value = value,
                valueRange = -limit..limit,
                onValueChange = { target ->
                    onUpdate { current ->
                        current.copy(
                            graphicGains = ToneMacro.apply(control, current.graphicLayout, current.graphicGains, target),
                            presetId = null,
                        )
                    }
                },
                onValueChangeFinished = onCommit,
                detent = 0f,
                step = 0.5f,
                spokenValue = spokenDb(value),
            )
        }
        EqSliderRow(
            label = stringResource(R.string.equalizer_bass_boost),
            valueText = formatDb(profile.bassBoostDb),
            value = profile.bassBoostDb,
            valueRange = 0f..EqLimits.MAX_BASS_BOOST_DB,
            onValueChange = { boost -> onUpdate { it.copy(bassBoostDb = boost) } },
            onValueChangeFinished = onCommit,
            step = 0.5f,
            spokenValue = spokenDb(profile.bassBoostDb),
        )
    }
}

@StringRes
private fun toneLabel(control: ToneControl): Int = when (control) {
    ToneControl.BASS -> R.string.equalizer_tone_bass
    ToneControl.MID -> R.string.equalizer_tone_mid
    ToneControl.TREBLE -> R.string.equalizer_tone_treble
}

private val BandSliderHeight = 196.dp
private val BandSlotMinWidth = 48.dp

/** GRAPHIC mode: 10, 15 or 31 fixed bands, one vertical slider each. */
@Composable
internal fun GraphicSection(
    profile: EqProfile,
    onUpdate: ((EqProfile) -> EqProfile) -> Unit,
    onCommit: () -> Unit,
    onEdit: ((EqProfile) -> EqProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val layout = profile.graphicLayout
    val frequencies = remember(layout) { EqLayouts.frequencies(layout) }

    EqCard(modifier = modifier, contentPadding = PaddingValues(vertical = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                EqSectionTitle(stringResource(R.string.equalizer_bands_title))
                Text(
                    text = stringResource(R.string.equalizer_bands_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            LayoutChooser(
                layout = layout,
                onLayoutSelected = { selected -> onEdit { it.withLayout(selected) } },
            )
        }
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // Every band keeps a full-size touch target; layouts that do not fit scroll sideways.
            val slotWidth = max(BandSlotMinWidth, (maxWidth - 16.dp) / frequencies.size)
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
            ) {
                for (index in frequencies.indices) {
                    key(index) {
                        BandSlider(
                            label = EqLayouts.label(frequencies[index]),
                            frequencyHz = frequencies[index],
                            value = profile.graphicGains.getOrElse(index) { 0f },
                            onValueChange = { gain ->
                                onUpdate { current ->
                                    current.copy(
                                        graphicGains = gainsWith(
                                            current.graphicGains,
                                            current.graphicLayout.bandCount,
                                            index,
                                            gain,
                                        ),
                                        presetId = null,
                                    )
                                }
                            },
                            onCommit = onCommit,
                            modifier = Modifier.width(slotWidth),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LayoutChooser(layout: GraphicLayout, onLayoutSelected: (GraphicLayout) -> Unit) {
    val haptics = LocalLMusicHaptics.current
    val layouts = GraphicLayout.entries
    val description = stringResource(R.string.equalizer_bands_count_description)
    SingleChoiceSegmentedButtonRow(modifier = Modifier.width(156.dp)) {
        layouts.forEachIndexed { index, item ->
            SegmentedButton(
                selected = item == layout,
                onClick = {
                    if (item != layout) {
                        haptics.selection()
                        onLayoutSelected(item)
                    }
                },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = layouts.size),
                icon = {},
                label = {
                    Text(
                        text = item.bandCount.toString(),
                        modifier = Modifier.clearAndSetSemantics {
                            contentDescription = "${item.bandCount} $description"
                        },
                    )
                },
            )
        }
    }
}

/**
 * One vertical gain slider, ±12 dB in 0.5 dB steps. Drag up and down to change it, double-tap to
 * put it back to 0. Sideways drags are left to the row so it can scroll.
 */
@Composable
private fun BandSlider(
    label: String,
    frequencyHz: Float,
    value: Float,
    onValueChange: (Float) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalLMusicHaptics.current
    val colors = MaterialTheme.colorScheme
    val limit = EqLimits.GRAPHIC_GAIN_DB
    val description = stringResource(R.string.equalizer_a11y_band, spokenFrequency(frequencyHz), spokenDb(value))
    val currentValue by rememberUpdatedState(value)
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnCommit by rememberUpdatedState(onCommit)

    fun moveTo(requested: Float) {
        val snapped = snapTo(requested.coerceIn(-limit, limit), 0.5f)
        if (snapped == currentValue) return
        if (crossedDetent(currentValue, snapped)) haptics.seekTick()
        currentOnValueChange(snapped)
    }

    Column(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = description
            progressBarRangeInfo = ProgressBarRangeInfo(current = value, range = -limit..limit, steps = 47)
            setProgress { requested ->
                moveTo(requested)
                currentOnCommit()
                true
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = formatDbValue(value),
            style = MaterialTheme.typography.labelSmall,
            color = if (value != 0f) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(BandSliderHeight)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (currentValue != 0f) {
                                haptics.selection()
                                currentOnValueChange(0f)
                                currentOnCommit()
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    val thumbInset = BandThumbInset.toPx()
                    var startValue = 0f
                    var dragged = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            startValue = currentValue
                            dragged = 0f
                        },
                        onDragEnd = { currentOnCommit() },
                        onDragCancel = { currentOnCommit() },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            dragged += dragAmount
                            val travel = (size.height - 2f * thumbInset).coerceAtLeast(1f)
                            moveTo(startValue - dragged / travel * 2f * limit)
                        },
                    )
                },
        ) {
            val inset = BandThumbInset.toPx()
            val centerX = size.width / 2f
            val top = inset
            val bottom = size.height - inset
            val zeroY = (top + bottom) / 2f
            val thumbY = bottom - (value.coerceIn(-limit, limit) + limit) / (2f * limit) * (bottom - top)
            val trackWidth = 6.dp.toPx()

            drawLine(
                color = colors.surfaceContainerHighest,
                start = Offset(centerX, top),
                end = Offset(centerX, bottom),
                strokeWidth = trackWidth,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = colors.outline,
                start = Offset(centerX - 9.dp.toPx(), zeroY),
                end = Offset(centerX + 9.dp.toPx(), zeroY),
                strokeWidth = 1.5.dp.toPx(),
            )
            if (value != 0f) {
                drawLine(
                    color = colors.primary,
                    start = Offset(centerX, zeroY),
                    end = Offset(centerX, thumbY),
                    strokeWidth = trackWidth,
                    cap = StrokeCap.Round,
                )
            }
            val thumbWidth = 24.dp.toPx()
            val thumbHeight = 10.dp.toPx()
            drawRoundRect(
                color = colors.primary,
                topLeft = Offset(centerX - thumbWidth / 2f, thumbY - thumbHeight / 2f),
                size = Size(thumbWidth, thumbHeight),
                cornerRadius = CornerRadius(thumbHeight / 2f),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private val BandThumbInset = 14.dp
