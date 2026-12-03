package com.twilighty.lmusic.presentation.components

import androidx.mediarouter.media.MediaRouter
import com.twilighty.lmusic.presentation.viewmodel.BluetoothAudioDeviceKind

/*
 * Plain-Kotlin rules for the Connect device sheet (CastBottomSheet): what state a row is in, what
 * kind of device it is and where it sits in the list. No Compose here, so it runs in JVM tests.
 */

/** The id of the "This phone" row. */
internal const val CAST_PHONE_DEVICE_ID = "phone"

/** Prefix of Bluetooth row ids, so they can never collide with a Cast route id. */
internal const val CAST_BLUETOOTH_ID_PREFIX = "bluetooth_"

internal enum class CastRowState { CONNECTED, CONNECTING, FAILED, AVAILABLE }

internal enum class CastDeviceKind { PHONE, SPEAKER, TV, HEADPHONES, WATCH, CAR, CAST, BLUETOOTH }

internal data class CastDeviceUi(
    val id: String,
    val name: String,
    val kind: CastDeviceKind,
    val state: CastRowState,
    /** True when sound is coming out of this device right now. */
    val isCurrentOutput: Boolean,
    /** Model or type line from the device itself, when it gives one. */
    val description: String? = null,
    val hasVariableVolume: Boolean = false,
    val volume: Int = 0,
    val volumeMax: Int = 0,
    val batteryPercent: Int? = null,
    val isBluetooth: Boolean = false
) {
    val isPhone: Boolean get() = id == CAST_PHONE_DEVICE_ID
}

/**
 * The state of a Cast route's row.
 *
 * [isSelectedRoute] is MediaRouter's selection; on its own it does not mean sound is playing
 * there, so "connected" also needs [isRemotePlaybackActive]. [isAwaitingSession] covers the short
 * gap between the tap and the Cast SDK reporting that it is starting a session.
 */
internal fun castRouteRowState(
    isSelectedRoute: Boolean,
    isCastConnecting: Boolean,
    isRemotePlaybackActive: Boolean,
    hasFailed: Boolean,
    isAwaitingSession: Boolean = false
): CastRowState = when {
    isSelectedRoute && isCastConnecting -> CastRowState.CONNECTING
    isSelectedRoute && isRemotePlaybackActive -> CastRowState.CONNECTED
    hasFailed -> CastRowState.FAILED
    isAwaitingSession -> CastRowState.CONNECTING
    else -> CastRowState.AVAILABLE
}

internal fun castRouteDeviceKind(deviceType: Int): CastDeviceKind = when (deviceType) {
    MediaRouter.RouteInfo.DEVICE_TYPE_TV -> CastDeviceKind.TV
    MediaRouter.RouteInfo.DEVICE_TYPE_REMOTE_SPEAKER,
    MediaRouter.RouteInfo.DEVICE_TYPE_BUILTIN_SPEAKER -> CastDeviceKind.SPEAKER
    MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH_A2DP -> CastDeviceKind.BLUETOOTH
    else -> CastDeviceKind.CAST
}

internal fun bluetoothDeviceKind(kind: BluetoothAudioDeviceKind): CastDeviceKind = when (kind) {
    BluetoothAudioDeviceKind.HEADPHONES -> CastDeviceKind.HEADPHONES
    BluetoothAudioDeviceKind.SPEAKER -> CastDeviceKind.SPEAKER
    BluetoothAudioDeviceKind.TV -> CastDeviceKind.TV
    BluetoothAudioDeviceKind.CAR -> CastDeviceKind.CAR
    BluetoothAudioDeviceKind.WATCH -> CastDeviceKind.WATCH
    BluetoothAudioDeviceKind.UNKNOWN -> CastDeviceKind.BLUETOOTH
}

/**
 * Orders the rows: the device that is playing or connecting first, then "This phone", then
 * devices used before (most recent first), then the rest in the order they were first seen.
 *
 * Ordering the rest by [firstSeenIds] rather than by name is what keeps the list still during a
 * scan: a newly found device goes to the end instead of pushing the rows under the user's finger.
 */
internal fun orderCastDevices(
    devices: List<CastDeviceUi>,
    recentIds: List<String>,
    firstSeenIds: List<String>
): List<CastDeviceUi> {
    val recentRank = recentIds.withIndex().associate { (index, id) -> id to index }
    val seenRank = firstSeenIds.withIndex().associate { (index, id) -> id to index }

    fun group(device: CastDeviceUi): Int = when {
        device.state == CastRowState.CONNECTED || device.state == CastRowState.CONNECTING -> 0
        device.isCurrentOutput -> 0
        device.isPhone -> 1
        device.id in recentRank -> 2
        else -> 3
    }

    fun rank(device: CastDeviceUi): Int = when (group(device)) {
        // The one that is actually playing goes above one that is only connecting or connected.
        0 -> if (device.isCurrentOutput) 0 else 1
        2 -> recentRank.getValue(device.id)
        3 -> seenRank[device.id] ?: Int.MAX_VALUE
        else -> 0
    }

    return devices
        .distinctBy { it.id }
        .sortedWith(
            compareBy<CastDeviceUi>({ group(it) }, { rank(it) })
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                .thenBy { it.id }
        )
}

/** Adds ids not seen before to the end. Ids that went away keep their place for when they return. */
internal fun rememberFirstSeen(firstSeenIds: List<String>, currentIds: List<String>): List<String> {
    val known = firstSeenIds.toHashSet()
    val added = currentIds.filter { known.add(it) }
    return if (added.isEmpty()) firstSeenIds else firstSeenIds + added
}

/** Puts [id] at the front of the recently used list, without duplicates, keeping [max] entries. */
internal fun pushRecentDevice(recentIds: List<String>, id: String, max: Int = MAX_RECENT_CAST_DEVICES): List<String> {
    if (id.isBlank() || id == CAST_PHONE_DEVICE_ID) return recentIds
    if (recentIds.firstOrNull() == id) return recentIds
    return (listOf(id) + recentIds.filterNot { it == id }).take(max.coerceAtLeast(1))
}

internal const val MAX_RECENT_CAST_DEVICES = 8

internal fun encodeRecentDevices(recentIds: List<String>): String = recentIds.joinToString(separator = "\n")

internal fun decodeRecentDevices(stored: String?): List<String> {
    return stored.orEmpty()
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(MAX_RECENT_CAST_DEVICES)
}
