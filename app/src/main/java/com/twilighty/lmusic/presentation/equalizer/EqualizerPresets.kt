package com.twilighty.lmusic.presentation.equalizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.presentation.haptics.HapticBottomSheetEffect
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics

/**
 * Every preset in one list: the user's first (they can be renamed and deleted), then the built-in
 * ones. Tapping a row applies it and leaves the sheet open, so presets can be tried one by one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EqPresetsSheet(
    presets: List<EqPreset>,
    selectedPresetId: String?,
    onApply: (EqPreset) -> Unit,
    onRename: (EqPreset) -> Unit,
    onDelete: (EqPreset) -> Unit,
    onSaveCurrent: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalLMusicHaptics.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val userPresets = remember(presets) { presets.filter { !it.builtIn } }
    val builtInPresets = remember(presets) { presets.filter { it.builtIn } }

    HapticBottomSheetEffect(sheetState)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.equalizer_presets_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(onClick = onSaveCurrent, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.equalizer_presets_save_current))
                    }
                }
            }

            item(key = "user_header") {
                PresetGroupHeader(stringResource(R.string.equalizer_presets_yours))
            }
            if (userPresets.isEmpty()) {
                item(key = "user_empty") {
                    Text(
                        text = stringResource(R.string.equalizer_presets_yours_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
            items(userPresets, key = { "user_${it.id}" }) { preset ->
                PresetRow(
                    preset = preset,
                    selected = preset.id == selectedPresetId,
                    onClick = {
                        haptics.selection()
                        onApply(preset)
                    },
                    onRename = { onRename(preset) },
                    onDelete = { onDelete(preset) },
                )
            }

            item(key = "builtin_header") {
                PresetGroupHeader(stringResource(R.string.equalizer_presets_built_in))
            }
            items(builtInPresets, key = { "builtin_${it.id}" }) { preset ->
                PresetRow(
                    preset = preset,
                    selected = preset.id == selectedPresetId,
                    onClick = {
                        haptics.selection()
                        onApply(preset)
                    },
                    onRename = null,
                    onDelete = null,
                )
            }
        }
    }
}

@Composable
private fun PresetGroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
    )
}

@Composable
private fun PresetRow(
    preset: EqPreset,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val name = presetDisplayName(preset)
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (preset.parametric) {
                        pluralStringResource(
                            R.plurals.equalizer_preset_kind_parametric,
                            preset.parametricBands.size,
                            preset.parametricBands.size,
                        )
                    } else {
                        stringResource(R.string.equalizer_preset_kind_graphic, preset.graphicLayout.bandCount)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onRename != null) {
                IconButton(onClick = onRename) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.equalizer_preset_rename, name))
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.equalizer_preset_delete, name),
                    )
                }
            }
        }
    }
}

/** Asks for a preset name (save or rename). Blank names are refused. */
@Composable
internal fun EqNameDialog(
    title: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    message: String? = null,
) {
    val haptics = LocalLMusicHaptics.current
    var name by remember { mutableStateOf(initialName) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(MAX_PRESET_NAME_LENGTH)
                        showError = false
                    },
                    label = { Text(stringResource(R.string.equalizer_preset_name)) },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.error_name_empty)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        showError = true
                        haptics.error()
                    } else {
                        haptics.success()
                        onConfirm(name.trim())
                        onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private const val MAX_PRESET_NAME_LENGTH = 40

/** Asks for an exact number. [parse] returns null for text that is not a value in range. */
@Composable
internal fun EqNumberDialog(
    title: String,
    initialText: String,
    supportingText: String,
    parse: (String) -> Float?,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalLMusicHaptics.current
    var text by remember { mutableStateOf(initialText) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it.take(12)
                    showError = false
                },
                singleLine = true,
                isError = showError,
                supportingText = { Text(supportingText) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = parse(text)
                    if (value == null) {
                        showError = true
                        haptics.error()
                    } else {
                        onConfirm(value)
                        onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** A yes/no question before something that cannot be undone. */
@Composable
internal fun EqConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
