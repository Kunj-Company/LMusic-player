package com.twilighty.lmusic.presentation.viewmodel

/**
 * Why a connection to a Cast device did not work. Kept free of Android and Cast classes so the
 * mapping can be unit tested.
 */
enum class CastFailureReason {
    /** The device did not answer in time. */
    TIMEOUT,

    /** The phone could not reach the device (different network, Wi-Fi dropped). */
    NETWORK,

    /** The device turned the connection down. */
    REFUSED,

    /** The player app on the device could not be started. */
    RECEIVER_APP,

    /** The session started but the device could not load the queue. */
    MEDIA_LOAD,

    /** LMusic could not start the local server that hands songs to the device. */
    LOCAL_SERVER,

    /** Anything else; the status code is shown when there is one. */
    UNKNOWN
}

/**
 * The last failed attempt to connect, shown in the Connect device sheet until the next attempt,
 * a successful connection, or the sheet closing.
 */
data class CastConnectionFailure(
    val routeId: String?,
    val routeName: String?,
    val reason: CastFailureReason,
    val statusCode: Int? = null
)

/**
 * Maps a Cast SDK status code (`CastStatusCodes` / `CommonStatusCodes`) to a reason, or null when
 * the code is not a failure worth showing: success, or the user cancelling the attempt.
 *
 * The codes are written as numbers so this stays plain Kotlin.
 */
fun castFailureReasonForStatus(statusCode: Int): CastFailureReason? = when (statusCode) {
    0 -> null // SUCCESS
    16, 2002 -> null // CommonStatusCodes.CANCELED, CastStatusCodes.CANCELED
    15 -> CastFailureReason.TIMEOUT // TIMEOUT
    7 -> CastFailureReason.NETWORK // NETWORK_ERROR
    2016 -> CastFailureReason.NETWORK // DEVICE_CONNECTION_SUSPENDED
    2000, 2003 -> CastFailureReason.REFUSED // AUTHENTICATION_FAILED, NOT_ALLOWED
    2004, 2005 -> CastFailureReason.RECEIVER_APP // APPLICATION_NOT_FOUND, APPLICATION_NOT_RUNNING
    else -> CastFailureReason.UNKNOWN
}
