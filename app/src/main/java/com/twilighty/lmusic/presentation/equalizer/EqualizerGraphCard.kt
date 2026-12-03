package com.twilighty.lmusic.presentation.equalizer

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.dsp.EqProfile
import com.twilighty.lmusic.data.dsp.OutputKind
import com.twilighty.lmusic.data.dsp.OutputRoute
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics

/**
 * The centrepiece: which output is playing, undo/redo, the response graph, the preamp legend and
 * the hold-to-compare button.
 *
 * [collapsed] folds it to a strip that leaves the screen to the controls: the same header, a small
 * curve and an icon-only compare button.
 */
@Composable
internal fun EqualizerGraphCard(
    state: () -> EqualizerUiState,
    selectedBand: () -> Int,
    onSelectBand: (Int) -> Unit,
    onUpdate: ((EqProfile) -> EqProfile) -> Unit,
    onCommit: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCompare: (Boolean) -> Unit,
    collapsed: Boolean,
    onCollapsedChange: (Boolean) -> Unit,
    graphHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val ui = state()
    val context = LocalContext.current
    var comparing by remember { mutableStateOf(false) }
    val currentOnCompare by rememberUpdatedState(onCompare)

    fun setComparing(value: Boolean) {
        if (comparing != value) {
            comparing = value
            currentOnCompare(value)
        }
    }

    // Leaving the screen mid-press must not leave the sound bypassed.
    DisposableEffect(Unit) {
        onDispose { currentOnCompare(false) }
    }

    val description = remember(context, state) {
        {
            val current = state()
            context.getString(
                R.string.equalizer_graph_description,
                formatDb(current.curve.valueAt(60f)),
                formatDb(current.curve.valueAt(1_000f)),
                formatDb(current.curve.valueAt(10_000f)),
                formatDb(current.effectivePreampDb),
            )
        }
    }

    val collapseState = stringResource(
        if (collapsed) R.string.equalizer_graph_state_collapsed else R.string.equalizer_graph_state_expanded,
    )

    EqCard(
        modifier = modifier.animateContentSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutputLabel(route = ui.route, perOutput = ui.perOutput, modifier = Modifier.weight(1f))
            IconButton(onClick = onUndo, enabled = ui.canUndo) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.action_undo))
            }
            IconButton(onClick = onRedo, enabled = ui.canRedo) {
                Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = stringResource(R.string.equalizer_redo))
            }
            IconButton(
                onClick = { onCollapsedChange(!collapsed) },
                modifier = Modifier.semantics { stateDescription = collapseState },
            ) {
                Icon(
                    imageVector = if (collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                    contentDescription = stringResource(
                        if (collapsed) R.string.equalizer_graph_expand else R.string.equalizer_graph_collapse,
                    ),
                )
            }
        }

        if (collapsed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EqualizerSparkline(
                    state = state,
                    muted = { comparing },
                    description = description,
                    modifier = Modifier
                        .weight(1f)
                        .height(CollapsedGraphHeight)
                        .alpha(if (ui.loaded) 1f else 0.5f),
                )
                Spacer(Modifier.width(8.dp))
                CompareButton(
                    active = comparing,
                    enabled = ui.loaded && ui.enabled,
                    compact = true,
                    onChange = { setComparing(it) },
                )
            }
        } else {
            EqualizerGraph(
                state = state,
                muted = { comparing },
                selectedBand = selectedBand,
                onSelectBand = onSelectBand,
                onUpdate = onUpdate,
                onCommit = onCommit,
                description = description,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(graphHeight)
                    .alpha(if (ui.loaded) 1f else 0.5f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PreampLegend(
                    text = if (ui.loaded) {
                        stringResource(R.string.equalizer_graph_after_preamp, formatDb(ui.effectivePreampDb))
                    } else {
                        ""
                    },
                    modifier = Modifier.weight(1f),
                )
                CompareButton(
                    active = comparing,
                    enabled = ui.loaded && ui.enabled,
                    compact = false,
                    onChange = { setComparing(it) },
                )
            }
        }
    }
}

/** Height of the curve in the collapsed card. */
private val CollapsedGraphHeight = 56.dp

@Composable
private fun OutputLabel(route: OutputRoute, perOutput: Boolean, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = outputIcon(route.kind),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = route.label.ifBlank { stringResource(outputName(route.kind)) },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    if (perOutput) R.string.equalizer_output_own_settings else R.string.equalizer_output_shared_settings,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun outputIcon(kind: OutputKind): ImageVector = when (kind) {
    OutputKind.SPEAKER -> Icons.Rounded.Speaker
    OutputKind.WIRED -> Icons.Rounded.Headphones
    OutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth
    OutputKind.USB -> Icons.Rounded.Usb
    OutputKind.HDMI -> Icons.Rounded.Tv
    OutputKind.OTHER -> Icons.Rounded.SpeakerGroup
}

@StringRes
private fun outputName(kind: OutputKind): Int = when (kind) {
    OutputKind.SPEAKER -> R.string.equalizer_output_speaker
    OutputKind.WIRED -> R.string.equalizer_output_wired
    OutputKind.BLUETOOTH -> R.string.equalizer_output_bluetooth
    OutputKind.USB -> R.string.equalizer_output_usb
    OutputKind.HDMI -> R.string.equalizer_output_hdmi
    OutputKind.OTHER -> R.string.equalizer_output_other
}

/** A dashed sample of the "after preamp" line with its value. */
@Composable
private fun PreampLegend(text: String, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(width = 22.dp, height = 12.dp)) {
            drawLine(
                color = color,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Plays the unprocessed sound for as long as it is pressed. Screen readers get a plain on/off
 * click instead, because a press-and-hold cannot be performed through them.
 *
 * [compact] shows only the icon (the collapsed card); the label is then spoken instead of shown.
 */
@Composable
private fun CompareButton(active: Boolean, enabled: Boolean, compact: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalLMusicHaptics.current
    val currentOnChange by rememberUpdatedState(onChange)
    val currentActive by rememberUpdatedState(active)
    val stateText = stringResource(
        if (active) R.string.equalizer_compare_state_original else R.string.equalizer_compare_state_equalized,
    )
    val label = stringResource(if (active) R.string.equalizer_compare_active else R.string.equalizer_compare)
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = stateText
                if (compact) contentDescription = label
                if (enabled) {
                    onClick {
                        currentOnChange(!currentActive)
                        true
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    haptics.tap()
                    currentOnChange(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        currentOnChange(false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = if (active) colors.tertiary else colors.surfaceContainerHighest,
            contentColor = if (active) colors.onTertiary else colors.onSurface,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = if (compact) 9.dp else 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Hearing, contentDescription = null, modifier = Modifier.size(18.dp))
                if (!compact) {
                    Spacer(Modifier.width(8.dp))
                    Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}
