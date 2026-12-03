package com.twilighty.lmusic.presentation.settings.pages

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.backup.model.BackupOperationType
import com.twilighty.lmusic.data.backup.model.BackupSection
import com.twilighty.lmusic.presentation.backup.AutoBackupSettingItem
import com.twilighty.lmusic.presentation.components.BackupModuleSelectionDialog
import com.twilighty.lmusic.presentation.screens.ActionSettingsItem
import com.twilighty.lmusic.presentation.screens.SliderSettingsItem
import com.twilighty.lmusic.presentation.settings.SettingsGroup
import com.twilighty.lmusic.presentation.settings.SettingsPageContext
import com.twilighty.lmusic.presentation.settings.SettingsRow
import com.twilighty.lmusic.presentation.settings.SettingsRowIds
import com.twilighty.lmusic.presentation.settings.SettingsSearchEntry
import kotlinx.coroutines.flow.collectLatest

// Owner: page agent B4. Page: SettingsPage.DATA.
// Backup and storage: back up, restore, storage, with the backup dialogs and launchers.
// How to write a page: see the guide at the top of SettingsPageScreen.kt.
// The dialogs themselves are in DataSettingsPageParts.kt.

private const val PAGE_ID = "data"

private const val ROW_EXPORT = "export_backup"
private const val ROW_IMPORT = "import_backup"
private const val ROW_CACHE_LIMIT = "album_art_cache_limit_mb"

private const val SECTION_BACK_UP = "Back up"
private const val SECTION_RESTORE = "Restore"
private const val SECTION_STORAGE = "Storage"

/**
 * Search entries for this page: one per tagged row, with the same row id. Leave `path` empty
 * (it is built from the page title and `section`). The page itself is already searchable.
 */
val dataSearchEntries: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        rowId = ROW_EXPORT, pageId = PAGE_ID, title = "Export backup",
        keywords = listOf(
            "create backup", "back up", "save data", "export", "pxpl", "backup file",
            "select and export", "playlists", "favourites", "favorites", "stats", "settings",
            "move to a new phone", "transfer",
        ),
        section = SECTION_BACK_UP,
    ),
    SettingsSearchEntry(
        rowId = SettingsRowIds.AUTO_BACKUP, pageId = PAGE_ID, title = "Automatic backup",
        keywords = listOf(
            "auto backup", "weekly backup", "scheduled backup", "last backup", "backup folder",
        ),
        section = SECTION_BACK_UP,
    ),
    SettingsSearchEntry(
        rowId = ROW_IMPORT, pageId = PAGE_ID, title = "Import backup",
        keywords = listOf(
            "restore backup", "restore", "import", "recover data", "recent backups", "pxpl",
            "select and restore", "load backup", "move to a new phone",
        ),
        section = SECTION_RESTORE,
    ),
    SettingsSearchEntry(
        rowId = ROW_CACHE_LIMIT, pageId = PAGE_ID, title = "Album art cache limit",
        keywords = listOf(
            "cache", "cache size", "storage", "space", "images", "covers", "artwork cache", "mb",
            "free up space",
        ),
        section = SECTION_STORAGE,
    ),
)

@Composable
fun DataSettingsPage(ctx: SettingsPageContext) {
    val context = LocalContext.current
    val settingsViewModel = ctx.settingsViewModel
    val uiState = ctx.uiState
    val dataTransferProgress by settingsViewModel.dataTransferProgress.collectAsStateWithLifecycle()

    var showExportDataDialog by remember { mutableStateOf(false) }
    var showImportFlow by remember { mutableStateOf(false) }
    var exportSections by remember { mutableStateOf(BackupSection.defaultSelection) }
    var importFileUri by remember { mutableStateOf<Uri?>(null) }
    // Slider draft: moves freely, saved once when the finger lifts.
    var albumArtCacheLimitDraft by remember(uiState.albumArtCacheLimitMb) {
        mutableStateOf(uiState.albumArtCacheLimitMb.toFloat())
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            settingsViewModel.exportAppData(uri, exportSections)
        }
    }

    val importFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            importFileUri = uri
            settingsViewModel.inspectBackupFile(uri)
        }
    }

    // "Backup exported", "Restore failed: …" and the other transfer messages.
    LaunchedEffect(Unit) {
        settingsViewModel.dataTransferEvents.collectLatest { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    if (!uiState.backupInfoDismissed) {
        DataBackupInfoNoticeCard(
            onDismiss = { settingsViewModel.setBackupInfoDismissed(true) }
        )
        Spacer(modifier = Modifier.height(10.dp))
    }

    SettingsGroup(title = stringResource(R.string.settings2_data_back_up)) {
        SettingsRow(ctx, ROW_EXPORT) {
            ActionSettingsItem(
                title = stringResource(R.string.settings2_data_export),
                subtitle = stringResource(
                    R.string.settings2_data_export_desc,
                    dataBackupSelectionSummary(context, exportSections)
                ),
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.outline_save_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                },
                primaryActionLabel = stringResource(R.string.settings2_data_export_action),
                onPrimaryAction = { showExportDataDialog = true },
                enabled = !uiState.isDataTransferInProgress
            )
        }
        // Directly next to export: weekly backup to the app's own files folder.
        SettingsRow(ctx, SettingsRowIds.AUTO_BACKUP) {
            AutoBackupSettingItem(
                enabledControls = !uiState.isDataTransferInProgress
            )
        }
    }

    SettingsGroup(title = stringResource(R.string.settings2_data_restore)) {
        SettingsRow(ctx, ROW_IMPORT) {
            ActionSettingsItem(
                title = stringResource(R.string.settings2_data_import),
                subtitle = stringResource(R.string.settings2_data_import_desc),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                },
                primaryActionLabel = stringResource(R.string.settings2_data_import_action),
                onPrimaryAction = { showImportFlow = true },
                enabled = !uiState.isDataTransferInProgress
            )
        }
    }

    SettingsGroup(title = stringResource(R.string.settings2_data_storage)) {
        SettingsRow(ctx, ROW_CACHE_LIMIT) {
            SliderSettingsItem(
                label = stringResource(R.string.settings2_data_cache_limit),
                value = albumArtCacheLimitDraft,
                valueRange = 50f..1500f,
                steps = 28, // 50, 100, 150, ... 1500 (30 stops)
                onValueChange = { albumArtCacheLimitDraft = it },
                onValueChangeFinished = {
                    val selectedLimit = albumArtCacheLimitDraft.toInt()
                    if (selectedLimit != ctx.uiState.albumArtCacheLimitMb) {
                        settingsViewModel.setAlbumArtCacheLimitMb(selectedLimit)
                    }
                },
                valueText = { value ->
                    context.getString(R.string.settings2_data_cache_limit_value, value.toInt())
                }
            )
        }
    }

    // The "Creating backup… / Restoring…" dialog while a transfer runs.
    DataBackupTransferProgressDialogHost(progress = dataTransferProgress)

    // Export: choose the sections, then pick where to save the file.
    if (showExportDataDialog) {
        DataBackupSectionSelectionDialog(
            operation = BackupOperationType.EXPORT,
            title = stringResource(R.string.settings2_data_export),
            supportingText = stringResource(R.string.backup_dialog_supporting_export),
            selectedSections = exportSections,
            confirmLabel = stringResource(R.string.backup_confirm_export_pxpl),
            inProgress = uiState.isDataTransferInProgress,
            onDismiss = { showExportDataDialog = false },
            onSelectionChanged = { exportSections = it },
            onConfirm = {
                showExportDataDialog = false
                val fileName = context.getString(R.string.backup_file_name_format, System.currentTimeMillis())
                exportLauncher.launch(fileName)
            }
        )
    }

    // Import: pick a file (or a recent backup), then choose what to restore from it.
    if (showImportFlow) {
        val restorePlan = uiState.restorePlan
        if (restorePlan != null && importFileUri != null) {
            // Step 2: Module selection from inspected backup
            BackupModuleSelectionDialog(
                plan = restorePlan,
                inProgress = uiState.isDataTransferInProgress,
                onDismiss = {
                    showImportFlow = false
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onBack = {
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onSelectionChanged = { settingsViewModel.updateRestorePlanSelection(it) },
                onConfirm = {
                    settingsViewModel.restoreFromPlan(importFileUri!!)
                    showImportFlow = false
                    importFileUri = null
                }
            )
        } else {
            // Step 1: File selection with backup history
            DataImportFileSelectionDialog(
                backupHistory = uiState.backupHistory,
                isInspecting = uiState.isInspectingBackup,
                onDismiss = {
                    showImportFlow = false
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onBrowseFile = { importFilePicker.launch("*/*") },
                onHistoryItemSelected = { entry ->
                    val uri = entry.uri.toUri()
                    importFileUri = uri
                    settingsViewModel.inspectBackupFile(uri)
                },
                onRemoveHistoryEntry = { settingsViewModel.removeBackupHistoryEntry(it) }
            )
        }
    }
}
