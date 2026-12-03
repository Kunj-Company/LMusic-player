package com.twilighty.lmusic.presentation.screens

import android.content.Context
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.utils.HighRefreshRateSettings
import com.twilighty.lmusic.utils.displaySupportsHighRefreshRate
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Holds the "Smooth motion" switch. MainActivity applies the change (utils/HighRefreshRate.kt). */
@HiltViewModel
class HighRefreshRateSettingViewModel @Inject constructor(
    @ApplicationContext context: Context
) : ViewModel() {
    private val settings = HighRefreshRateSettings(context)
    private val _enabled = MutableStateFlow(settings.isEnabled)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        settings.isEnabled = enabled
        _enabled.value = enabled
    }
}

/**
 * Settings row: "Smooth motion (high refresh rate)". Self-contained; place it on the Appearance
 * page. Shows nothing on a display that has no mode above 60 Hz.
 */
@Composable
fun HighRefreshRateSettingItem() {
    val context = LocalContext.current
    val supported = remember(context) { displaySupportsHighRefreshRate(context) }
    if (!supported) return

    val viewModel: HighRefreshRateSettingViewModel = hiltViewModel()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    SwitchSettingItem(
        title = stringResource(R.string.display_high_refresh_rate_title),
        subtitle = stringResource(R.string.display_high_refresh_rate_summary),
        checked = enabled,
        onCheckedChange = viewModel::setEnabled,
        leadingIcon = {
            com.twilighty.lmusic.presentation.settings.SettingsLeadingIcon(
                androidx.compose.material.icons.Icons.Rounded.Speed
            )
        }
    )
}
