package com.twilighty.lmusic.data.equalizer

import android.media.AudioDeviceInfo
import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.data.dsp.OutputKind
import com.twilighty.lmusic.data.dsp.OutputRoute
import org.junit.jupiter.api.Test

class OutputRouteMonitorTest {

    @Test
    fun `the phone speaker has no name in its key`() {
        val route = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Pixel 8a")

        assertThat(route).isEqualTo(OutputRoute.SPEAKER)
    }

    @Test
    fun `everything on the headphone jack shares one profile`() {
        val headset = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_WIRED_HEADSET, "Pixel 8a")
        val headphones = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, null)
        val lineOut = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_LINE_ANALOG, "x")

        assertThat(headset).isEqualTo(OutputRoute(key = "wired", kind = OutputKind.WIRED, label = ""))
        assertThat(headphones).isEqualTo(headset)
        assertThat(lineOut).isEqualTo(headset)
    }

    @Test
    fun `bluetooth and usb devices are keyed by product name`() {
        val buds = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, " Buds Pro ")
        val bleBuds = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_BLE_HEADSET, "Buds Pro")
        val dac = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_USB_HEADSET, "USB DAC")
        val nameless = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, null)

        assertThat(buds).isEqualTo(OutputRoute(key = "bt:Buds Pro", kind = OutputKind.BLUETOOTH, label = "Buds Pro"))
        assertThat(bleBuds).isEqualTo(buds)
        assertThat(dac).isEqualTo(OutputRoute(key = "usb:USB DAC", kind = OutputKind.USB, label = "USB DAC"))
        assertThat(nameless).isEqualTo(OutputRoute(key = "bt", kind = OutputKind.BLUETOOTH, label = ""))
    }

    @Test
    fun `hdmi and unknown outputs`() {
        val tv = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_HDMI, "TV")
        val unknown = OutputRouteMonitor.routeFor(AudioDeviceInfo.TYPE_TELEPHONY, "")

        assertThat(tv.key).isEqualTo("hdmi")
        assertThat(tv.kind).isEqualTo(OutputKind.HDMI)
        assertThat(unknown).isEqualTo(OutputRoute(key = "other", kind = OutputKind.OTHER, label = ""))
    }
}
