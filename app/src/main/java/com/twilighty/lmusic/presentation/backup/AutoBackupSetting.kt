package com.twilighty.lmusic.presentation.backup

import android.text.format.DateUtils
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.backup.auto.AutoBackupRepository
import com.twilighty.lmusic.presentation.screens.SwitchSettingItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AutoBackupViewModel @Inject constructor(
    private val repository: AutoBackupRepository,
) : ViewModel() {
    val enabled: StateFlow<Boolean> =
        repository.enabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val lastBackupAt: StateFlow<Long> =
        repository.lastBackupAt.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val folderPath: String get() = repository.folder.absolutePath

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(enabled) }
    }
}

/** Settings › Backup & restore › Automatic backup (weekly, to the app's own files folder). */
@Composable
fun AutoBackupSettingItem(
    enabledControls: Boolean = true,
    viewModel: AutoBackupViewModel = hiltViewModel(),
) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val lastAt by viewModel.lastBackupAt.collectAsStateWithLifecycle()
    val keep = AutoBackupRepository.KEEP_FILES
    val subtitle = when {
        !enabled -> stringResource(R.string.setcat_auto_backup_subtitle_off, keep)
        lastAt <= 0L -> stringResource(R.string.setcat_auto_backup_subtitle_never, keep, viewModel.folderPath)
        else -> stringResource(
            R.string.setcat_auto_backup_subtitle_last,
            DateUtils.getRelativeTimeSpanString(lastAt).toString(),
            keep,
            viewModel.folderPath
        )
    }
    SwitchSettingItem(
        title = stringResource(R.string.setcat_auto_backup_title),
        subtitle = subtitle,
        checked = enabled,
        onCheckedChange = viewModel::setEnabled,
        leadingIcon = { Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.secondary) },
        enabled = enabledControls
    )
}
