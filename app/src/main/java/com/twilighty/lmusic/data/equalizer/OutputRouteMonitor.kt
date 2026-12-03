package com.twilighty.lmusic.data.equalizer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.twilighty.lmusic.data.dsp.OutputKind
import com.twilighty.lmusic.data.dsp.OutputRoute
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The output that media audio is routed to, for per-output equalizer profiles.
 *
 * The device callback stays registered for the life of the app: it only fires when an output is
 * plugged in or removed, so there is nothing to save by tying it to collectors.
 */
@Singleton
class OutputRouteMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mediaAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val _route = MutableStateFlow(OutputRoute.SPEAKER)
    val route: StateFlow<OutputRoute> = _route.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    init {
        // Registering also delivers the devices that are already connected.
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        }
        refresh()
    }

    /** Re-reads the route now. The callback covers plugging and unplugging. */
    fun refresh() {
        val manager = audioManager ?: return
        // getAudioDevicesForAttributes is API 33, the app's minSdk.
        val device = runCatching { manager.getAudioDevicesForAttributes(mediaAttributes).firstOrNull() }.getOrNull()
        _route.value = if (device == null) {
            OutputRoute.SPEAKER
        } else {
            routeFor(device.type, device.productName?.toString())
        }
    }

    companion object {
        /**
         * Keys use the product name, never the address: addresses are private and may be redacted.
         * Speaker and wired outputs have an empty label; the UI names them from [OutputRoute.kind].
         */
        fun routeFor(deviceType: Int, productName: String?): OutputRoute {
            val name = productName?.trim().orEmpty()
            return when (deviceType) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> OutputRoute.SPEAKER

                // One profile for everything on the headphone jack: the phone cannot tell them apart.
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_LINE_ANALOG,
                AudioDeviceInfo.TYPE_AUX_LINE -> OutputRoute(key = "wired", kind = OutputKind.WIRED, label = "")

                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY ->OutputRoute(key = named("usb", name), kind = OutputKind.USB, label = name)

                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_BLE_BROADCAST,
                AudioDeviceInfo.TYPE_HEARING_AID -> OutputRoute(key = named("bt", name), kind = OutputKind.BLUETOOTH, label = name)

                AudioDeviceInfo.TYPE_HDMI,
                AudioDeviceInfo.TYPE_HDMI_ARC,
                AudioDeviceInfo.TYPE_HDMI_EARC -> OutputRoute(key = "hdmi", kind = OutputKind.HDMI, label = name)

                else -> OutputRoute(key = "other", kind = OutputKind.OTHER, label = name)
            }
        }

        private fun named(prefix: String, name: String): String = if (name.isEmpty()) prefix else "$prefix:$name"
    }
}
