package com.twilighty.lmusic.presentation.screens

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.twilighty.lmusic.R
import com.twilighty.lmusic.utils.OemBackgroundGuide

/**
 * Settings › Playback › Background playback: Android's battery optimisation exemption with its
 * real current state, and help for the phone maker's own battery manager.
 */
@Composable
fun BackgroundPlaybackBatteryItems() {
    val context = LocalContext.current
    var exempt by remember { mutableStateOf(isExemptFromBatteryOptimization(context)) }
    // The user changes this in system settings; read it again on return (no polling).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { exempt = isExemptFromBatteryOptimization(context) }
    var showMakerHelp by remember { mutableStateOf(false) }

    SettingsItem(
        title = stringResource(R.string.setcat_battery_optimization_title),
        subtitle = stringResource(
            if (exempt) R.string.setcat_battery_optimization_status_off
            else R.string.setcat_battery_optimization_status_on
        ),
        onClick = {
            if (exempt) {
                Toast.makeText(context, context.getString(R.string.toast_battery_already_disabled), Toast.LENGTH_SHORT).show()
            } else {
                requestBatteryOptimizationExemption(context)
            }
        },
        leadingIcon = { Icon(painterResource(R.drawable.rounded_all_inclusive_24), null, tint = MaterialTheme.colorScheme.secondary) }
    )
    SettingsItem(
        title = stringResource(R.string.background_help_title),
        subtitle = stringResource(R.string.background_help_subtitle),
        onClick = { showMakerHelp = true },
        leadingIcon = { Icon(painterResource(R.drawable.rounded_settings_24), null, tint = MaterialTheme.colorScheme.secondary) }
    )

    if (showMakerHelp) {
        val guide = remember { OemBackgroundGuide.forDevice(Build.MANUFACTURER, Build.BRAND) }
        AlertDialog(
            onDismissRequest = { showMakerHelp = false },
            title = { Text(stringResource(R.string.background_help_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.background_help_intro))
                    Text(stringResource(guide.stepsRes))
                    Text(
                        stringResource(R.string.background_help_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showMakerHelp = false
                    openMakerBatterySettings(context, guide)
                }) { Text(stringResource(R.string.background_help_open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { showMakerHelp = false }) { Text(stringResource(R.string.background_help_close)) }
            }
        )
    }
}

private fun isExemptFromBatteryOptimization(context: Context): Boolean = runCatching {
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
}.getOrDefault(false)

private fun requestBatteryOptimizationExemption(context: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = "package:${context.packageName}".toUri()
        },
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )
    if (intents.none { startSettingsActivity(context, it) }) {
        Toast.makeText(context, context.getString(R.string.toast_battery_settings_unavailable), Toast.LENGTH_SHORT).show()
    }
}

/** Tries the maker's screens, then LMusic's app info page, which every phone has. */
private fun openMakerBatterySettings(context: Context, guide: OemBackgroundGuide) {
    val intents = guide.settingsScreens.map { (pkg, activity) ->
        Intent().setComponent(ComponentName(pkg, activity))
    } + Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
    if (intents.none { startSettingsActivity(context, it) }) {
        Toast.makeText(context, context.getString(R.string.toast_battery_settings_unavailable), Toast.LENGTH_SHORT).show()
    }
}

/** False when the screen is missing or not open to other apps (both are common for maker screens). */
private fun startSettingsActivity(context: Context, intent: Intent): Boolean = runCatching {
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)
