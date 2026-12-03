package com.twilighty.lmusic.presentation.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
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
import com.twilighty.lmusic.data.crossfade.SmartCrossfadePreferences
import com.twilighty.lmusic.data.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SmartCrossfadeViewModel @Inject constructor(
    private val preferences: SmartCrossfadePreferences,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {
    val enabled: StateFlow<Boolean> =
        preferences.enabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Smart crossfade shapes the crossfade, so it does nothing while crossfade is off. */
    val crossfadeEnabled: StateFlow<Boolean> =
        userPreferencesRepository.isCrossfadeEnabledFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setEnabled(enabled) }
    }
}

/** Settings › Playback › Queue & transitions › Smart crossfade (shown right after the crossfade settings). */
@Composable
fun SmartCrossfadeSettingItem(
    viewModel: SmartCrossfadeViewModel = hiltViewModel(),
) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val crossfadeEnabled by viewModel.crossfadeEnabled.collectAsStateWithLifecycle()
    SwitchSettingItem(
        title = stringResource(R.string.smart_crossfade_title),
        subtitle = stringResource(
            if (crossfadeEnabled) R.string.smart_crossfade_subtitle else R.string.smart_crossfade_subtitle_crossfade_off
        ),
        checked = enabled,
        onCheckedChange = viewModel::setEnabled,
        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.secondary) },
        enabled = crossfadeEnabled
    )
}
