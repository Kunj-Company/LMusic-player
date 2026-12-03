package com.twilighty.lmusic.presentation.viewmodel

import android.content.Context
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.service.player.CastPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages Cast/Chromecast state.
 * Extracted from PlayerViewModel to improve modularity.
 * 
 * Note: Complex session transfer logic remains in PlayerViewModel
 * due to tight coupling with playback state.
 */
@Singleton
class CastStateHolder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val CAST_STATE_TAG = "CastStateHolder"

    // Cast session manager
    val sessionManager: SessionManager? by lazy {
        try {
            CastContext.getSharedInstance(context).sessionManager
        } catch (e: Exception) {
            Timber.tag(CAST_STATE_TAG).e(e, "Failed to get CastContext sharedInstance")
            null
        }
    }
    
    // Current cast session
    private val _castSession = MutableStateFlow<CastSession?>(null)
    val castSession: StateFlow<CastSession?> = _castSession.asStateFlow()
    
    // Cast player instance
    private var _castPlayer: CastPlayer? = null
    val castPlayer: CastPlayer? get() = _castPlayer
    
    // Is remote playback active
    private val _isRemotePlaybackActive = MutableStateFlow(false)
    val isRemotePlaybackActive: StateFlow<Boolean> = _isRemotePlaybackActive.asStateFlow()
    
    // Is currently connecting to cast
    private val _isCastConnecting = MutableStateFlow(false)
    val isCastConnecting: StateFlow<Boolean> = _isCastConnecting.asStateFlow()
    
    // Remote playback position
    private val _remotePosition = MutableStateFlow(0L)
    val remotePosition: StateFlow<Long> = _remotePosition.asStateFlow()
    
    // Pending cast route ID for connection
    private var _pendingCastRouteId: String? = null
    val pendingCastRouteId: String? get() = _pendingCastRouteId
    
    // Last known remote state
    var lastRemoteMediaStatus: MediaStatus? = null
        private set
    var lastRemoteQueue: List<Song> = emptyList()
        private set
    var lastRemoteSongId: String? = null
        private set
    var lastRemoteStreamPosition: Long = 0L
        private set
    var lastRemoteRepeatMode: Int = androidx.media3.common.Player.REPEAT_MODE_OFF
        private set
    var lastRemoteItemId: Int? = null
        private set
    
    // Pending remote song tracking
    var pendingRemoteSongId: String? = null
        private set
    var pendingRemoteSongMarkedAt: Long = 0L
        private set
    
    // Is currently seeking remotely
    private val _isRemotelySeeking = MutableStateFlow(false)
    val isRemotelySeeking: StateFlow<Boolean> = _isRemotelySeeking.asStateFlow()
    
    // Cast control category
    private val castControlCategory = CastMediaControlIntent.categoryForCast(
        CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
    )
    
    /**
     * Check if a route is a Cast route.
     */
    fun MediaRouter.RouteInfo.isCastRoute(): Boolean {
        return supportsControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK) ||
            supportsControlCategory(castControlCategory)
    }
    
    /**
     * Build a media route selector for Cast routes.
     */
    fun buildCastRouteSelector(): MediaRouteSelector {
        return MediaRouteSelector.Builder()
            .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
            .addControlCategory(castControlCategory)
            .build()
    }

    // State setters
    fun setCastSession(session: CastSession?) {
        _castSession.value = session
    }
    
    fun setCastPlayer(player: CastPlayer?) {
        if (_castPlayer === player) return
        _castPlayer?.release()
        _castPlayer = player
    }
    
    fun setRemotePlaybackActive(active: Boolean) {
        _isRemotePlaybackActive.value = active
        if (active) _connectionFailure.value = null
    }
    
    fun setCastConnecting(connecting: Boolean) {
        _isCastConnecting.value = connecting
    }
    
    fun setRemotePosition(position: Long) {
        _remotePosition.value = position
    }
    
    fun setPendingCastRouteId(routeId: String?) {
        _pendingCastRouteId = routeId
    }
    
    fun setRemotelySeeking(seeking: Boolean) {
        _isRemotelySeeking.value = seeking
    }
    
    fun updateLastRemoteState(
        mediaStatus: MediaStatus? = null,
        queue: List<Song>? = null,
        songId: String? = null,
        streamPosition: Long? = null,
        repeatMode: Int? = null,
        itemId: Int? = null
    ) {
        mediaStatus?.let { lastRemoteMediaStatus = it }
        queue?.let { lastRemoteQueue = it }
        songId?.let { lastRemoteSongId = it }
        streamPosition?.let { lastRemoteStreamPosition = it }
        repeatMode?.let { lastRemoteRepeatMode = it }
        itemId?.let { lastRemoteItemId = it }
    }
    
    fun setPendingRemoteSong(songId: String?, markedAt: Long = System.currentTimeMillis()) {
        pendingRemoteSongId = songId
        pendingRemoteSongMarkedAt = markedAt
    }
    
    fun clearRemoteState() {
        _castSession.value = null
        _castPlayer?.release()
        _castPlayer = null
        _isRemotePlaybackActive.value = false
        _isCastConnecting.value = false
        _pendingCastRouteId = null
        lastRemoteMediaStatus = null
        lastRemoteQueue = emptyList()
        lastRemoteSongId = null
        lastRemoteStreamPosition = 0L
        lastRemoteItemId = null
        pendingRemoteSongId = null
    }
    
    // MediaRouter State
    private val mediaRouter: MediaRouter = MediaRouter.getInstance(context)
    private val mediaRouterCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }
        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }
        override fun onRouteVolumeChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
             if (route.id == _selectedRoute.value?.id) {
                _routeVolume.value = route.volume
            }
        }
    }

    private val _castRoutes = MutableStateFlow<List<MediaRouter.RouteInfo>>(emptyList())
    val castRoutes: StateFlow<List<MediaRouter.RouteInfo>> = _castRoutes.asStateFlow()

    private val _selectedRoute = MutableStateFlow<MediaRouter.RouteInfo?>(null)
    val selectedRoute: StateFlow<MediaRouter.RouteInfo?> = _selectedRoute.asStateFlow()

    private val _routeVolume = MutableStateFlow(0)
    val routeVolume: StateFlow<Int> = _routeVolume.asStateFlow()

    private val _isRefreshingRoutes = MutableStateFlow(false)
    val isRefreshingRoutes: StateFlow<Boolean> = _isRefreshingRoutes.asStateFlow()

    // Last failed connection attempt, shown by the Connect device sheet.
    private val _connectionFailure = MutableStateFlow<CastConnectionFailure?>(null)
    val connectionFailure: StateFlow<CastConnectionFailure?> = _connectionFailure.asStateFlow()

    // The route the user last asked for, so a failure can name it even after the router drops it.
    private var lastRequestedRouteId: String? = null
    private var lastRequestedRouteName: String? = null

    /**
     * Records why the last connection attempt failed. [statusCode] is the Cast SDK code when the
     * SDK reported the failure; [fallbackReason] is used when LMusic itself gave up.
     */
    fun reportConnectionFailure(
        statusCode: Int? = null,
        fallbackReason: CastFailureReason = CastFailureReason.UNKNOWN
    ) {
        val reason = if (statusCode != null) {
            castFailureReasonForStatus(statusCode) ?: return
        } else {
            fallbackReason
        }
        _connectionFailure.value = CastConnectionFailure(
            routeId = lastRequestedRouteId,
            routeName = lastRequestedRouteName,
            reason = reason,
            statusCode = statusCode
        )
    }

    fun clearConnectionFailure() {
        _connectionFailure.value = null
    }

    private var refreshRoutesJob: kotlinx.coroutines.Job? = null
    private var refreshGeneration = 0

    // True while the Connect device sheet is on screen. Discovery is only requested then: the
    // callback stays registered the rest of the time so route and volume changes still arrive,
    // but it does not ask the system to look for devices.
    private var discoveryRequested = false
    private var callbackRegistered = false

    private fun registerCallback(flags: Int) {
        mediaRouter.removeCallback(mediaRouterCallback)
        mediaRouter.addCallback(buildCastRouteSelector(), mediaRouterCallback, flags)
        callbackRegistered = true
    }

    private fun idleCallbackFlags(): Int {
        return if (discoveryRequested) MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY else 0
    }

    /**
     * Scans actively for [ACTIVE_SCAN_MS], then falls back to plain discovery while the sheet is
     * open, or to no discovery at all when it is closed.
     */
    fun refreshRoutes(scope: kotlinx.coroutines.CoroutineScope) {
        refreshRoutesJob?.cancel()
        val generation = ++refreshGeneration
        refreshRoutesJob = scope.launch {
            _isRefreshingRoutes.value = true
            try {
                registerCallback(
                    MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
                )
                updateRoutes()
                syncSelectedRouteFromRouter(mediaRouter)

                kotlinx.coroutines.delay(ACTIVE_SCAN_MS)
            } finally {
                // A newer scan (or endDiscovery) owns the callback and the flag once it has started.
                if (generation == refreshGeneration) {
                    registerCallback(idleCallbackFlags())
                    updateRoutes()
                    syncSelectedRouteFromRouter(mediaRouter)
                    _isRefreshingRoutes.value = false
                }
            }
        }
    }

    /** Called once by the player view model: listens for route changes without discovering. */
    fun startDiscovery() {
        registerCallback(idleCallbackFlags())
        updateRoutes()
        syncSelectedRouteFromRouter(mediaRouter)
    }

    /** The Connect device sheet is on screen: look for devices. */
    fun beginDiscovery(scope: kotlinx.coroutines.CoroutineScope) {
        discoveryRequested = true
        refreshRoutes(scope)
    }

    /** The sheet is gone: stop looking for devices, keep listening to the routes already known. */
    fun endDiscovery() {
        discoveryRequested = false
        refreshGeneration++
        refreshRoutesJob?.cancel()
        refreshRoutesJob = null
        _isRefreshingRoutes.value = false
        if (callbackRegistered) {
            registerCallback(0)
        }
    }

    private fun updateRoutes() {
        _castRoutes.value = mediaRouter.routes
            .filter { it.isCastRoute() && (it.isEnabled || it.isSelected) }
            .distinctBy { it.id }
    }

    private fun syncSelectedRouteFromRouter(router: MediaRouter) {
        val selected = router.selectedRoute
        _selectedRoute.value = selected
        _routeVolume.value = selected.volume
    }

    fun selectRoute(route: MediaRouter.RouteInfo) {
        if (!route.isDefault) {
            lastRequestedRouteId = route.id
            lastRequestedRouteName = route.name
        }
        _connectionFailure.value = null
        mediaRouter.selectRoute(route)
    }

    fun setRouteVolume(volume: Int) {
        _routeVolume.value = volume
        _selectedRoute.value?.requestSetVolume(volume)
    }
    
    fun disconnect() {
        mediaRouter.selectRoute(mediaRouter.defaultRoute)
        syncSelectedRouteFromRouter(mediaRouter)
        updateRoutes()
    }
    
    fun onCleared() {
        discoveryRequested = false
        refreshGeneration++
        refreshRoutesJob?.cancel()
        refreshRoutesJob = null
        _isRefreshingRoutes.value = false
        mediaRouter.removeCallback(mediaRouterCallback)
        callbackRegistered = false
    }

    private companion object {
        const val ACTIVE_SCAN_MS = 8_000L
    }
}
