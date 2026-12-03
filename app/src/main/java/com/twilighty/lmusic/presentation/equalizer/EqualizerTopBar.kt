package com.twilighty.lmusic.presentation.equalizer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.presentation.components.CollapsibleCommonTopBar
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics

/**
 * The app's collapsing top bar with the master switch and the overflow menu.
 *
 * It reads [heightPx] itself, so only the bar recomposes while it collapses.
 */
@Composable
internal fun EqualizerTopBar(
    heightPx: () -> Float,
    minHeightPx: Float,
    maxHeightPx: Float,
    enabled: Boolean,
    switchEnabled: Boolean,
    perOutput: Boolean,
    onBack: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onPresets: () -> Unit,
    onSavePreset: () -> Unit,
    onReset: () -> Unit,
    onImportFile: () -> Unit,
    onPaste: () -> Unit,
    onExport: () -> Unit,
    onPerOutputChange: (Boolean) -> Unit,
) {
    val haptics = LocalLMusicHaptics.current
    val height = heightPx()
    val span = (maxHeightPx - minHeightPx).coerceAtLeast(1f)
    val collapseFraction = 1f - ((height - minHeightPx) / span).coerceIn(0f, 1f)
    val switchDescription = stringResource(R.string.settings_category_equalizer_title)

    CollapsibleCommonTopBar(
        title = stringResource(R.string.settings_category_equalizer_title),
        collapseFraction = collapseFraction,
        headerHeight = with(LocalDensity.current) { height.toDp() },
        onBackClick = onBack,
        expandedTitleStartPadding = 20.dp,
        collapsedTitleStartPadding = 72.dp,
        // Leaves room for the switch and the menu button when the title sits beside them.
        collapsedTitleEndPadding = 136.dp,
        actions = {
            Switch(
                checked = enabled,
                enabled = switchEnabled,
                onCheckedChange = { on ->
                    haptics.toggle(on)
                    onEnabledChange(on)
                },
                modifier = Modifier.semantics { contentDescription = switchDescription },
            )
            Spacer(Modifier.width(8.dp))
            EqualizerMenu(
                perOutput = perOutput,
                onPresets = onPresets,
                onSavePreset = onSavePreset,
                onReset = onReset,
                onImportFile = onImportFile,
                onPaste = onPaste,
                onExport = onExport,
                onPerOutputChange = onPerOutputChange,
            )
            Spacer(Modifier.width(12.dp))
        },
    )
}

@Composable
private fun EqualizerMenu(
    perOutput: Boolean,
    onPresets: () -> Unit,
    onSavePreset: () -> Unit,
    onReset: () -> Unit,
    onImportFile: () -> Unit,
    onPaste: () -> Unit,
    onExport: () -> Unit,
    onPerOutputChange: (Boolean) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val perOutputState = stringResource(if (perOutput) R.string.equalizer_state_on else R.string.equalizer_state_off)

    // Every item closes the menu before it acts.
    fun closing(action: () -> Unit): () -> Unit = {
        open = false
        action()
    }

    Box {
        FilledIconButton(
            onClick = { open = true },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.equalizer_menu))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MenuItem(stringResource(R.string.equalizer_presets_title), Icons.Rounded.Tune, closing(onPresets))
            MenuItem(stringResource(R.string.equalizer_menu_save_preset), Icons.Rounded.Save, closing(onSavePreset))
            MenuItem(stringResource(R.string.action_reset), Icons.Rounded.RestartAlt, closing(onReset))
            HorizontalDivider()
            MenuItem(stringResource(R.string.equalizer_menu_import), Icons.Rounded.FileOpen, closing(onImportFile))
            MenuItem(stringResource(R.string.equalizer_menu_paste), Icons.Rounded.ContentPaste, closing(onPaste))
            MenuItem(stringResource(R.string.action_export), Icons.Rounded.IosShare, closing(onExport))
            HorizontalDivider()
            // Shown as a tick box: the label alone would not say whether it is on.
            MenuItem(
                label = stringResource(R.string.equalizer_menu_per_output),
                icon = if (perOutput) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                onClick = closing { onPerOutputChange(!perOutput) },
                modifier = Modifier.semantics { stateDescription = perOutputState },
            )
        }
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
        modifier = modifier,
    )
}
