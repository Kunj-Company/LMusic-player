package com.twilighty.lmusic.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twilighty.lmusic.presentation.components.decodeRecentDevices
import com.twilighty.lmusic.presentation.components.encodeRecentDevices
import com.twilighty.lmusic.presentation.components.pushRecentDevice
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Backs the Connect device sheet (CastBottomSheet) with the parts that belong to the sheet rather
 * than to playback: looking for devices only while the sheet is on screen, the last connection
 * failure, and the devices used before.
 */
@HiltViewModel
class CastSheetViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val castStateHolder: CastStateHolder,
    private val connectivityStateHolder: ConnectivityStateHolder
) : ViewModel() {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val connectionFailure: StateFlow<CastConnectionFailure?> = castStateHolder.connectionFailure
    val isBluetoothDiscovering: StateFlow<Boolean> = connectivityStateHolder.isBluetoothDiscovering

    private val _recentDeviceIds = MutableStateFlow(
        decodeRecentDevices(prefs.getString(KEY_RECENT_DEVICES, null))
    )
    val recentDeviceIds: StateFlow<List<String>> = _recentDeviceIds.asStateFlow()

    private var sheetVisible = false

    /**
     * The sheet came on screen. [scanBluetooth] is false while music is playing over Bluetooth,
     * because a Bluetooth scan can make that audio stutter; the refresh button still scans.
     */
    fun onSheetShown(scanBluetooth: Boolean) {
        if (sheetVisible) return
        sheetVisible = true
        castStateHolder.beginDiscovery(viewModelScope)
        connectivityStateHolder.refreshLocalConnectionInfo(refreshBluetoothDevices = scanBluetooth)
    }

    /** The sheet left the screen (closed, or the app went to the background). */
    fun onSheetHidden() {
        if (!sheetVisible) return
        sheetVisible = false
        castStateHolder.endDiscovery()
        connectivityStateHolder.stopBluetoothDiscovery()
    }

    /** The refresh button: scan again for Cast and Bluetooth devices. */
    fun rescan() {
        if (sheetVisible) {
            castStateHolder.refreshRoutes(viewModelScope)
        }
        connectivityStateHolder.refreshLocalConnectionInfo(refreshBluetoothDevices = true)
    }

    /** Re-reads Wi-Fi and Bluetooth state, e.g. after a permission was granted in settings. */
    fun refreshConnectionInfo() {
        connectivityStateHolder.refreshLocalConnectionInfo(refreshBluetoothDevices = false)
    }

    /** Remembers a device that sound was actually sent to, for the "used before" ordering. */
    fun markDeviceUsed(id: String) {
        val updated = pushRecentDevice(_recentDeviceIds.value, id)
        if (updated == _recentDeviceIds.value) return
        _recentDeviceIds.value = updated
        prefs.edit().putString(KEY_RECENT_DEVICES, encodeRecentDevices(updated)).apply()
    }

    fun dismissFailure() {
        castStateHolder.clearConnectionFailure()
    }

    override fun onCleared() {
        onSheetHidden()
        super.onCleared()
    }

    private companion object {
        const val PREFS_NAME = "cast_sheet"
        const val KEY_RECENT_DEVICES = "recent_devices"
    }
}
