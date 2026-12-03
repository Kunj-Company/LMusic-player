package com.twilighty.lmusic.presentation.equalizer

import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.dsp.EqMode
import com.twilighty.lmusic.data.dsp.EqPreset
import com.twilighty.lmusic.presentation.components.MiniPlayerHeight
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ExpandedTopBarHeight = 156.dp
private val CollapsedTopBarHeight = 64.dp

/** Screens at least this tall keep the graph pinned above the scrolling controls. */
private val PinnedGraphMinScreenHeight = 640.dp

/**
 * The equalizer: a response graph that stays in view (and folds to a strip), then the controls for the chosen mode
 * (Simple, Graphic or Parametric) and the sound options.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun EqualizerScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    viewModel: EqualizerViewModel = hiltViewModel(),
) {
    val uiStateHolder = viewModel.uiState.collectAsStateWithLifecycle()
    val uiState = uiStateHolder.value
    val profile = uiState.profile
    val graphCollapsed by viewModel.graphCollapsed.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalLMusicHaptics.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedBand by rememberSaveable { mutableIntStateOf(-1) }
    var showPresets by rememberSaveable { mutableStateOf(false) }
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<EqPreset?>(null) }
    var deleteTarget by remember { mutableStateOf<EqPreset?>(null) }

    // Undo or a preset can remove the band that was selected.
    val parametricBandCount = profile.parametricBands.size
    LaunchedEffect(parametricBandCount) {
        if (selectedBand >= parametricBandCount) selectedBand = -1
    }

    val importName = stringResource(R.string.equalizer_import_default_name)
    val exportFileName = stringResource(R.string.equalizer_export_file_name)
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importFromUri(uri, importName)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) viewModel.exportTo(uri)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            val message = when (event) {
                is EqualizerEvent.ImportSucceeded -> if (event.skippedLines > 0) {
                    context.resources.getQuantityString(
                        R.plurals.equalizer_import_done_skipped,
                        event.skippedLines,
                        event.presetName,
                        event.skippedLines,
                    )
                } else {
                    context.getString(R.string.equalizer_import_done, event.presetName)
                }
                is EqualizerEvent.ImportFailed -> if (event.reason.isNullOrBlank()) {
                    context.getString(R.string.equalizer_import_failed)
                } else {
                    context.getString(R.string.equalizer_import_failed_reason, event.reason)
                }
                is EqualizerEvent.PresetSaved -> context.getString(R.string.equalizer_preset_saved, event.presetName)
                EqualizerEvent.Exported -> context.getString(R.string.equalizer_export_done)
                EqualizerEvent.ExportFailed -> context.getString(R.string.equalizer_export_failed)
            }
            if (event is EqualizerEvent.ImportFailed || event is EqualizerEvent.ExportFailed) haptics.error()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun pasteFromClipboard() {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        if (text.isNullOrBlank()) {
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.equalizer_paste_empty)) }
        } else {
            viewModel.importText(text, importName)
        }
    }

    // Collapsing top bar, the same way the app's other screens do it.
    val listState = rememberLazyListState()
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeightPx = with(density) { (CollapsedTopBarHeight + statusBarHeight).toPx() }
    val maxTopBarHeightPx = with(density) { (ExpandedTopBarHeight + statusBarHeight).toPx() }
    // Starts collapsed to leave room for the controls; pulling down at the top shows the large title.
    val topBarHeight = remember { Animatable(minTopBarHeightPx) }
    LaunchedEffect(minTopBarHeightPx, maxTopBarHeightPx) {
        // The status bar inset can arrive after the first frame.
        topBarHeight.snapTo(topBarHeight.value.coerceIn(minTopBarHeightPx, maxTopBarHeightPx))
    }

    val nestedScrollConnection = remember(minTopBarHeightPx, maxTopBarHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val scrollingDown = delta < 0
                val listAtTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (!scrollingDown && !listAtTop) return Offset.Zero

                val previous = topBarHeight.value
                val next = (previous + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = next - previous
                if (consumed.roundToInt() != 0) {
                    scope.launch { topBarHeight.snapTo(next) }
                }
                val canConsume = !(scrollingDown && next == minTopBarHeightPx)
                return if (canConsume) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) {
            val expand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2f &&
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            val target = if (expand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != target) {
                topBarHeight.animateTo(target, spring(stiffness = Spring.StiffnessMedium))
            }
        }
    }

    val stateProvider = remember(uiStateHolder) { { uiStateHolder.value } }
    val selectedBandProvider = remember { { selectedBand } }
    val bottomPadding = MiniPlayerHeight +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
    val margin = Modifier.padding(horizontal = EqScreenMargin)
    // Controls stay usable while the equalizer is off, but step back visually.
    val dim = if (uiState.enabled) Modifier else Modifier.alpha(0.55f)

    BoxWithConstraints(
        modifier = Modifier
            .nestedScroll(nestedScrollConnection)
            .fillMaxSize(),
    ) {
        val pinGraph = maxHeight >= PinnedGraphMinScreenHeight
        val graphCard: @Composable (Modifier) -> Unit = { cardModifier ->
            EqualizerGraphCard(
                state = stateProvider,
                selectedBand = selectedBandProvider,
                onSelectBand = { selectedBand = it },
                onUpdate = viewModel::update,
                onCommit = viewModel::commit,
                onUndo = {
                    haptics.tap()
                    viewModel.undo()
                },
                onRedo = {
                    haptics.tap()
                    viewModel.redo()
                },
                onCompare = viewModel::setCompare,
                collapsed = graphCollapsed,
                onCollapsedChange = { collapsed ->
                    haptics.tap()
                    viewModel.setGraphCollapsed(collapsed)
                },
                graphHeight = if (pinGraph) 200.dp else 180.dp,
                modifier = cardModifier,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                // Read the bar height during layout, so collapsing does not recompose the screen.
                .layout { measurable, constraints ->
                    val top = topBarHeight.value.roundToInt()
                    val placeable = measurable.measure(
                        Constraints.fixed(constraints.maxWidth, (constraints.maxHeight - top).coerceAtLeast(0)),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, top) }
                },
        ) {
            if (pinGraph) {
                graphCard(margin.padding(top = 8.dp, bottom = 4.dp))
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!pinGraph) {
                    item(key = "graph") { graphCard(margin) }
                }
                // Until the saved state is read only the empty graph shows, so nothing jumps.
                if (uiState.loaded) {
                    if (uiState.unavailable) {
                        item(key = "unavailable") {
                            EqNotice(
                                icon = Icons.Rounded.Cast,
                                text = stringResource(R.string.equalizer_unavailable),
                                modifier = margin,
                            )
                        }
                    }
                    if (!uiState.enabled) {
                        item(key = "off") {
                            EqNotice(
                                icon = Icons.Rounded.PowerSettingsNew,
                                text = stringResource(R.string.equalizer_off_notice),
                                modifier = margin,
                                actionLabel = stringResource(R.string.equalizer_turn_on),
                                onAction = {
                                    haptics.toggleOn()
                                    viewModel.setEnabled(true)
                                },
                            )
                        }
                    }
                    item(key = "mode") {
                        EqModeSelector(
                            mode = profile.mode,
                            onModeSelected = { mode -> viewModel.edit { it.copy(mode = mode) } },
                            modifier = margin.then(dim),
                        )
                    }
                    if (profile.mode != EqMode.PARAMETRIC) {
                        item(key = "presets") {
                            EqPresetChips(
                                presets = uiState.presets,
                                selectedPresetId = uiState.selectedPreset?.id,
                                onPresetSelected = viewModel::applyPreset,
                                onManageClick = { showPresets = true },
                                modifier = dim,
                            )
                        }
                    }
                    when (profile.mode) {
                        EqMode.SIMPLE -> item(key = "simple") {
                            SimpleSection(
                                profile = profile,
                                onUpdate = viewModel::update,
                                onCommit = viewModel::commit,
                                modifier = margin.then(dim),
                            )
                        }
                        EqMode.GRAPHIC -> item(key = "graphic") {
                            GraphicSection(
                                profile = profile,
                                onUpdate = viewModel::update,
                                onCommit = viewModel::commit,
                                onEdit = viewModel::edit,
                                modifier = margin.then(dim),
                            )
                        }
                        EqMode.PARAMETRIC -> item(key = "parametric") {
                            ParametricSection(
                                profile = profile,
                                selectedBand = selectedBand,
                                onSelectBand = { selectedBand = it },
                                onUpdate = viewModel::update,
                                onCommit = viewModel::commit,
                                onEdit = viewModel::edit,
                                modifier = margin.then(dim),
                            )
                        }
                    }
                    item(key = "sound") {
                        SoundSection(
                            profile = profile,
                            effectivePreampDb = uiState.effectivePreampDb,
                            collapsible = profile.mode == EqMode.SIMPLE,
                            onUpdate = viewModel::update,
                            onCommit = viewModel::commit,
                            onEdit = viewModel::edit,
                            modifier = margin.then(dim),
                        )
                    }
                    if (uiState.enabled) {
                        item(key = "note") {
                            EqFootnote(
                                text = stringResource(R.string.equalizer_output_note),
                                modifier = margin,
                            )
                        }
                    }
                }
            }
        }

        EqualizerTopBar(
            heightPx = { topBarHeight.value },
            minHeightPx = minTopBarHeightPx,
            maxHeightPx = maxTopBarHeightPx,
            enabled = uiState.enabled,
            switchEnabled = uiState.loaded,
            perOutput = uiState.perOutput,
            onBack = { navController.popBackStack() },
            onEnabledChange = viewModel::setEnabled,
            onPresets = { showPresets = true },
            onSavePreset = { showSaveDialog = true },
            onReset = viewModel::reset,
            onImportFile = { importLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
            onPaste = { pasteFromClipboard() },
            onExport = { exportLauncher.launch(exportFileName) },
            onPerOutputChange = viewModel::setPerOutput,
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomPadding - 16.dp),
        )
    }

    if (showPresets) {
        EqPresetsSheet(
            presets = uiState.presets,
            selectedPresetId = uiState.selectedPreset?.id,
            onApply = viewModel::applyPreset,
            onRename = { renameTarget = it },
            onDelete = { deleteTarget = it },
            onSaveCurrent = { showSaveDialog = true },
            onDismiss = { showPresets = false },
        )
    }

    if (showSaveDialog) {
        EqNameDialog(
            title = stringResource(R.string.equalizer_save_preset_title),
            message = stringResource(R.string.equalizer_save_preset_message),
            // Saving under an existing name of the user's replaces that preset.
            initialName = uiState.selectedPreset?.takeIf { !it.builtIn }?.name.orEmpty(),
            onConfirm = viewModel::savePreset,
            onDismiss = { showSaveDialog = false },
        )
    }

    renameTarget?.let { preset ->
        EqNameDialog(
            title = stringResource(R.string.equalizer_rename_preset_dialog_title),
            initialName = preset.name,
            onConfirm = { name -> viewModel.renamePreset(preset.id, name) },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { preset ->
        EqConfirmDialog(
            title = stringResource(R.string.equalizer_delete_preset_title),
            message = stringResource(R.string.equalizer_delete_preset_message, preset.name),
            confirmLabel = stringResource(R.string.equalizer_delete_preset_confirm),
            onConfirm = { viewModel.deletePreset(preset.id) },
            onDismiss = { deleteTarget = null },
        )
    }
}

/** A tinted banner: casting, or the equalizer being off (with a button to turn it on). */
@Composable
private fun EqNotice(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.width(12.dp))
                Button(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun EqFootnote(text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
