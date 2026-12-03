package com.twilighty.lmusic.presentation.viewmodel

import android.bluetooth.BluetoothClass
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class CastConnectionFailureTest {

    @Test
    fun `success and cancelling are not failures`() {
        assertThat(castFailureReasonForStatus(0)).isNull()
        assertThat(castFailureReasonForStatus(16)).isNull()
        assertThat(castFailureReasonForStatus(2002)).isNull()
    }

    @Test
    fun `known Cast status codes map to a reason the sheet can explain`() {
        assertThat(castFailureReasonForStatus(15)).isEqualTo(CastFailureReason.TIMEOUT)
        assertThat(castFailureReasonForStatus(7)).isEqualTo(CastFailureReason.NETWORK)
        assertThat(castFailureReasonForStatus(2016)).isEqualTo(CastFailureReason.NETWORK)
        assertThat(castFailureReasonForStatus(2000)).isEqualTo(CastFailureReason.REFUSED)
        assertThat(castFailureReasonForStatus(2003)).isEqualTo(CastFailureReason.REFUSED)
        assertThat(castFailureReasonForStatus(2004)).isEqualTo(CastFailureReason.RECEIVER_APP)
        assertThat(castFailureReasonForStatus(2005)).isEqualTo(CastFailureReason.RECEIVER_APP)
    }

    @Test
    fun `any other code is an unknown failure, not silence`() {
        assertThat(castFailureReasonForStatus(13)).isEqualTo(CastFailureReason.UNKNOWN)
        assertThat(castFailureReasonForStatus(-1)).isEqualTo(CastFailureReason.UNKNOWN)
    }

    @Test
    fun `bluetooth class maps to the icon kind`() {
        val audioVideo = BluetoothClass.Device.Major.AUDIO_VIDEO
        assertThat(bluetoothAudioDeviceKind(audioVideo, BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES))
            .isEqualTo(BluetoothAudioDeviceKind.HEADPHONES)
        assertThat(bluetoothAudioDeviceKind(audioVideo, BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET))
            .isEqualTo(BluetoothAudioDeviceKind.HEADPHONES)
        assertThat(bluetoothAudioDeviceKind(audioVideo, BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER))
            .isEqualTo(BluetoothAudioDeviceKind.SPEAKER)
        assertThat(bluetoothAudioDeviceKind(audioVideo, BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER))
            .isEqualTo(BluetoothAudioDeviceKind.TV)
        assertThat(bluetoothAudioDeviceKind(audioVideo, BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO))
            .isEqualTo(BluetoothAudioDeviceKind.CAR)
        assertThat(bluetoothAudioDeviceKind(audioVideo, BluetoothClass.Device.AUDIO_VIDEO_UNCATEGORIZED))
            .isEqualTo(BluetoothAudioDeviceKind.UNKNOWN)
    }

    @Test
    fun `only a wrist watch among wearables is a watch`() {
        val wearable = BluetoothClass.Device.Major.WEARABLE
        assertThat(bluetoothAudioDeviceKind(wearable, BluetoothClass.Device.WEARABLE_WRIST_WATCH))
            .isEqualTo(BluetoothAudioDeviceKind.WATCH)
        assertThat(bluetoothAudioDeviceKind(wearable, BluetoothClass.Device.WEARABLE_GLASSES))
            .isEqualTo(BluetoothAudioDeviceKind.UNKNOWN)
    }
}
