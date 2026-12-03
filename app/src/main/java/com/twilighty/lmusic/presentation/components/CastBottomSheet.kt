package com.twilighty.lmusic.presentation.components

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.net.Uri
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import com.twilighty.lmusic.presentation.viewmodel.CastConnectionFailure
import com.twilighty.lmusic.presentation.viewmodel.CastFailureReason
import com.twilighty.lmusic.presentation.viewmodel.CastSheetViewModel
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import android.content.Intent
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.twilighty.lmusic.R
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.mediarouter.media.MediaRouter
import com.twilighty.lmusic.presentation.screens.TabAnimation
import com.twilighty.lmusic.presentation.viewmodel.BluetoothAudioDeviceState
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.ui.theme.GoogleSansRounded
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import android.content.pm.PackageManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import com.twilighty.lmusic.utils.shapes.RoundedStarShape
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastBottomSheet(
    playerViewModel: PlayerViewModel,
    onDismiss: () -> Unit,
    onExpansionChanged: (Float) -> Unit = {}
) {
    val sheetViewModel: CastSheetViewModel = hiltViewModel()
    val routes by playerViewModel.castRoutes.collectAsStateWithLifecycle()
    val selectedRoute by playerViewModel.selectedRoute.collectAsStateWithLifecycle()
    val routeVolume by playerViewModel.routeVolume.collectAsStateWithLifecycle()
    val isRefreshing by playerViewModel.isRefreshingRoutes.collectAsStateWithLifecycle()
    val isWifiEnabled by playerViewModel.isWifiEnabled.collectAsStateWithLifecycle()
    val isWifiRadioOn by playerViewModel.isWifiRadioOn.collectAsStateWithLifecycle()
    val wifiName by playerViewModel.wifiName.collectAsStateWithLifecycle()
    val isBluetoothEnabled by playerViewModel.isBluetoothEnabled.collectAsStateWithLifecycle()
    val bluetoothName by playerViewModel.bluetoothName.collectAsStateWithLifecycle()
    val bluetoothAudioDeviceStates by playerViewModel.bluetoothAudioDeviceStates.collectAsStateWithLifecycle()
    val isRemotePlaybackActive by playerViewModel.isRemotePlaybackActive.collectAsStateWithLifecycle()
    val isCastConnecting by playerViewModel.isCastConnecting.collectAsStateWithLifecycle()
    val trackVolume by playerViewModel.trackVolume.collectAsStateWithLifecycle()
    val isPlaying = playerViewModel.stablePlayerState.collectAsStateWithLifecycle().value.isPlaying
    val connectionFailure by sheetViewModel.connectionFailure.collectAsStateWithLifecycle()
    val isBluetoothDiscovering by sheetViewModel.isBluetoothDiscovering.collectAsStateWithLifecycle()
    val recentDeviceIds by sheetViewModel.recentDeviceIds.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Only Bluetooth needs a runtime permission. Cast devices are found by Google Play services
    // without one, so a missing permission never blocks the sheet: it is asked for inline.
    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            }
        }
    }
    var missingPermissions by remember { mutableStateOf(missingCastPermissions(context, requiredPermissions)) }
    // Set once Android stops showing the dialog; the button then leads to the app's settings page.
    var permissionDeniedForGood by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        missingPermissions = missingCastPermissions(context, requiredPermissions)
        if (missingPermissions.isEmpty()) {
            permissionDeniedForGood = false
            sheetViewModel.rescan()
        } else {
            val activity = context.findCastSheetActivity()
            permissionDeniedForGood = activity != null && missingPermissions.none {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
            }
        }
    }

    // Look for devices only while the sheet is on screen and the app is in the foreground.
    DisposableEffect(sheetViewModel) {
        // A Bluetooth scan can make Bluetooth audio stutter, so it is skipped while that is the output.
        sheetViewModel.onSheetShown(scanBluetooth = bluetoothName.isNullOrBlank())
        onDispose {
            sheetViewModel.onSheetHidden()
            sheetViewModel.dismissFailure()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // Back from the permission dialog or a settings page: read everything again.
        missingPermissions = missingCastPermissions(context, requiredPermissions)
        if (missingPermissions.isEmpty()) permissionDeniedForGood = false
        sheetViewModel.onSheetShown(scanBluetooth = false)
        sheetViewModel.refreshConnectionInfo()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        sheetViewModel.onSheetHidden()
    }

    val bluetoothNeedsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        Manifest.permission.BLUETOOTH_CONNECT in missingPermissions

    val activeRoute = selectedRoute?.takeUnless { it.isDefault }
    val isRemoteSession = (isRemotePlaybackActive || isCastConnecting) && activeRoute != null

    // The route that was tapped, until the Cast SDK says it is connecting (or a few seconds pass).
    var awaitingRouteId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(awaitingRouteId, isCastConnecting, isRemotePlaybackActive, connectionFailure) {
        if (awaitingRouteId == null) return@LaunchedEffect
        if (isCastConnecting || isRemotePlaybackActive || connectionFailure != null) {
            awaitingRouteId = null
        } else {
            delay(AWAIT_CAST_SESSION_MS)
            awaitingRouteId = null
        }
    }

    // Cast needs Wi-Fi, but the device that is playing stays listed if Wi-Fi drops.
    val availableRoutes = routes.filter { route ->
        !route.isDefault && (isWifiEnabled || route.id == activeRoute?.id)
    }
    val bluetoothDevices = bluetoothAudioDeviceStates
        .map { state -> state.copy(name = state.name.trim()) }
        .filter { it.name.isNotEmpty() }
        .distinctBy { it.stableId() }
    val activeBluetoothDevice = bluetoothName
        ?.trim()
        ?.takeIf { it.isNotEmpty() && isBluetoothEnabled }
        ?.let { activeName -> bluetoothDevices.firstOrNull { it.name == activeName } }
    val activeBluetoothName = activeBluetoothDevice?.name
    val bluetoothIsOutput = activeBluetoothName != null && !isRemoteSession
    val phoneIsOutput = !isRemoteSession && activeBluetoothName == null

    val unorderedDevices = buildList {
        add(
            CastDeviceUi(
                id = CAST_PHONE_DEVICE_ID,
                name = stringResource(R.string.presentation_batch_g_cast_this_phone),
                kind = CastDeviceKind.PHONE,
                state = if (phoneIsOutput) CastRowState.CONNECTED else CastRowState.AVAILABLE,
                isCurrentOutput = phoneIsOutput
            )
        )

        availableRoutes.forEach { route ->
            val isSelectedRoute = activeRoute?.id == route.id
            val state = castRouteRowState(
                isSelectedRoute = isSelectedRoute,
                isCastConnecting = isCastConnecting,
                isRemotePlaybackActive = isRemotePlaybackActive,
                hasFailed = connectionFailure?.routeId == route.id,
                isAwaitingSession = awaitingRouteId == route.id
            )
            add(
                CastDeviceUi(
                    id = route.id,
                    name = route.name,
                    kind = castRouteDeviceKind(route.deviceType),
                    state = state,
                    isCurrentOutput = state == CastRowState.CONNECTED,
                    description = route.description?.trim()?.takeIf { it.isNotEmpty() },
                    hasVariableVolume = route.volumeHandling == MediaRouter.RouteInfo.PLAYBACK_VOLUME_VARIABLE,
                    volume = if (isSelectedRoute) routeVolume else route.volume,
                    volumeMax = route.volumeMax
                )
            )
        }

        if (isBluetoothEnabled) {
            bluetoothDevices.forEach { bluetoothDevice ->
                val isActive = bluetoothDevice.name == activeBluetoothName
                add(
                    CastDeviceUi(
                        id = CAST_BLUETOOTH_ID_PREFIX + bluetoothDevice.stableId(),
                        name = bluetoothDevice.name,
                        kind = bluetoothDeviceKind(bluetoothDevice.kind),
                        state = if (isActive || bluetoothDevice.isConnected) {
                            CastRowState.CONNECTED
                        } else {
                            CastRowState.AVAILABLE
                        },
                        isCurrentOutput = isActive && bluetoothIsOutput,
                        batteryPercent = bluetoothDevice.batteryPercent,
                        isBluetooth = true
                    )
                )
            }
        }
    }

    // Rows keep the place they were first seen in, so the list holds still while it fills up.
    var firstSeenIds by remember { mutableStateOf(emptyList<String>()) }
    val seenIds = rememberFirstSeen(firstSeenIds, unorderedDevices.map { it.id })
    SideEffect {
        if (seenIds !== firstSeenIds) firstSeenIds = seenIds
    }
    val devices = orderCastDevices(unorderedDevices, recentDeviceIds, seenIds)

    val currentRemoteOutputId = devices.firstOrNull { it.isCurrentOutput && !it.isPhone }?.id
    LaunchedEffect(currentRemoteOutputId) {
        currentRemoteOutputId?.let(sheetViewModel::markDeviceUsed)
    }

    val activeDevice = if (isRemoteSession) {
        val remoteRoute = checkNotNull(activeRoute)
        ActiveDeviceUi(
            id = remoteRoute.id,
            title = remoteRoute.name,
            subtitle = stringResource(R.string.presentation_batch_g_cast_subtitle_session),
            isRemote = true,
            icon = castDeviceIcon(castRouteDeviceKind(remoteRoute.deviceType)),
            isConnecting = isCastConnecting,
            volume = routeVolume.toFloat().coerceAtLeast(0f),
            volumeRange = 0f..remoteRoute.volumeMax.toFloat().coerceAtLeast(1f),
            connectionLabel = if (isCastConnecting) stringResource(R.string.presentation_batch_g_cast_connecting) else stringResource(R.string.presentation_batch_g_cast_connected),
            canAdjustVolume = remoteRoute.volumeHandling == MediaRouter.RouteInfo.PLAYBACK_VOLUME_VARIABLE
        )
    } else {
        ActiveDeviceUi(
            id = CAST_PHONE_DEVICE_ID,
            title = activeBluetoothName ?: stringResource(R.string.presentation_batch_g_cast_this_phone),
            subtitle = if (activeBluetoothName != null) stringResource(R.string.presentation_batch_g_cast_bluetooth_audio) else stringResource(R.string.presentation_batch_g_cast_local_playback),
            isRemote = false,
            icon = if (activeBluetoothDevice != null) {
                castDeviceIcon(bluetoothDeviceKind(activeBluetoothDevice.kind))
            } else {
                castDeviceIcon(CastDeviceKind.PHONE)
            },
            isConnecting = false,
            volume = trackVolume,
            volumeRange = 0f..1f,
            connectionLabel = if (isPlaying) stringResource(R.string.presentation_batch_g_cast_playing) else stringResource(R.string.presentation_batch_g_cast_paused)
        )
    }

    val uiState = CastSheetUiState(
        wifiRadioOn = isWifiRadioOn,
        wifiEnabled = isWifiEnabled,
        wifiSsid = wifiName,
        isSearching = isRefreshing || isBluetoothDiscovering,
        devices = devices,
        activeDevice = activeDevice,
        isBluetoothEnabled = isBluetoothEnabled,
        bluetoothName = activeBluetoothName,
        bluetoothNeedsPermission = bluetoothNeedsPermission,
        permissionDeniedForGood = permissionDeniedForGood,
        failure = connectionFailure
    )

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true }
    )

    DisposableEffect(Unit) {
        onExpansionChanged(1f)
        onDispose { onExpansionChanged(0f) }
    }

    val disconnectRemote = {
        com.twilighty.lmusic.presentation.haptics.LMusicHaptics.get().toggleOff()
        awaitingRouteId = null
        // The sheet stays open: it now shows this phone as the output.
        playerViewModel.disconnect()
    }

    com.twilighty.lmusic.presentation.haptics.HapticBottomSheetEffect(sheetState)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 12.dp
    ) {
        // Overscroll is turned off for everything inside the sheet.
        CompositionLocalProvider(
            LocalOverscrollFactory provides null
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 18.dp)
            ) {
                CastSheetContent(
                    state = uiState,
                    onSelectDevice = { id ->
                        val device = devices.firstOrNull { it.id == id }
                        when {
                            device == null -> Unit
                            device.isPhone -> when {
                                isRemoteSession -> disconnectRemote()
                                bluetoothIsOutput -> openSystemOutputSwitcher(context)
                                else -> Unit
                            }
                            device.isBluetooth -> {
                                if (device.state == CastRowState.CONNECTED) {
                                    openSystemOutputSwitcher(context)
                                } else {
                                    openSettingsScreen(context, Settings.ACTION_BLUETOOTH_SETTINGS)
                                }
                            }
                            // Tapping the device that is playing disconnects; tapping one that is
                            // still connecting cancels the attempt.
                            device.state == CastRowState.CONNECTED ||
                                device.state == CastRowState.CONNECTING -> disconnectRemote()
                            else -> routes.firstOrNull { it.id == id }?.let { route ->
                                com.twilighty.lmusic.presentation.haptics.LMusicHaptics.get().toggleOn()
                                awaitingRouteId = id
                                playerViewModel.selectRoute(route)
                            }
                        }
                    },
                    onDisconnect = { disconnectRemote() },
                    onVolumeChange = { value ->
                        if (uiState.activeDevice.isRemote) {
                            playerViewModel.setRouteVolume(value.toInt())
                        } else {
                            playerViewModel.setTrackVolume(value)
                        }
                    },
                    onTurnOnWifi = { openSettingsScreen(context, Settings.ACTION_WIFI_SETTINGS) },
                    onOpenBluetoothSettings = {
                        openSettingsScreen(context, Settings.ACTION_BLUETOOTH_SETTINGS)
                    },
                    onRefresh = { sheetViewModel.rescan() },
                    onRequestPermission = {
                        if (permissionDeniedForGood) {
                            openAppSettings(context)
                        } else if (missingPermissions.isNotEmpty()) {
                            permissionLauncher.launch(missingPermissions.toTypedArray())
                        }
                    },
                    onDismissFailure = { sheetViewModel.dismissFailure() },
                    startWithControls = isRemoteSession
                )
            }
        }
    }
}

private const val AWAIT_CAST_SESSION_MS = 8_000L

private data class ActiveDeviceUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val isRemote: Boolean,
    val icon: ImageVector,
    val isConnecting: Boolean,
    val volume: Float,
    val volumeRange: ClosedFloatingPointRange<Float>,
    val connectionLabel: String,
    /** False for devices whose volume can only be changed on the device itself. */
    val canAdjustVolume: Boolean = true
)

private data class CastSheetUiState(
    val wifiRadioOn: Boolean,
    val wifiEnabled: Boolean,
    val wifiSsid: String? = null,
    /** A Cast or Bluetooth scan is running. */
    val isSearching: Boolean,
    /** Every row, "This phone" included, already in display order. */
    val devices: List<CastDeviceUi>,
    val activeDevice: ActiveDeviceUi,
    val isBluetoothEnabled: Boolean,
    val bluetoothName: String? = null,
    val bluetoothNeedsPermission: Boolean = false,
    val permissionDeniedForGood: Boolean = false,
    val failure: CastConnectionFailure? = null
) {
    val hasOtherDevices: Boolean get() = devices.any { !it.isPhone }

    /** Nothing can be found at all: no Wi-Fi, and Bluetooth is really off (not just not allowed). */
    val allConnectivityOff: Boolean
        get() = !wifiEnabled && !isBluetoothEnabled && !bluetoothNeedsPermission
}

private fun BluetoothAudioDeviceState.stableId(): String {
    return address ?: name.lowercase()
}

private fun castDeviceIcon(kind: CastDeviceKind): ImageVector = when (kind) {
    CastDeviceKind.PHONE -> Icons.Rounded.PhoneAndroid
    CastDeviceKind.SPEAKER -> Icons.Rounded.Speaker
    CastDeviceKind.TV -> Icons.Rounded.Tv
    CastDeviceKind.HEADPHONES -> Icons.Rounded.Headphones
    CastDeviceKind.WATCH -> Icons.Rounded.Watch
    CastDeviceKind.CAR -> Icons.Rounded.DirectionsCar
    CastDeviceKind.CAST -> Icons.Filled.Cast
    CastDeviceKind.BLUETOOTH -> Icons.Rounded.Bluetooth
}

private tailrec fun Context.findCastSheetActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findCastSheetActivity()
    else -> null
}

private fun openSettingsScreen(context: Context, action: String) {
    runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/**
 * Opens Android's own output picker, which is the only place the phone speaker and Bluetooth
 * devices can be switched between. Falls back to Bluetooth settings where it is not available.
 */
private fun openSystemOutputSwitcher(context: Context) {
    val shown = runCatching { SystemOutputSwitcherDialogController.showDialog(context) }.getOrDefault(false)
    if (!shown) openSettingsScreen(context, Settings.ACTION_BLUETOOTH_SETTINGS)
}

/** Shown in the device list while Bluetooth devices cannot be read. Cast keeps working without it. */
@Composable
private fun CastPermissionCard(
    deniedForGood: Boolean,
    onRequestPermission: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        tint = colors.primary
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.presentation_batch_g_cast_perm_bluetooth_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurface
                    )
                    Text(
                        text = stringResource(R.string.presentation_batch_g_cast_perm_inline_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            if (deniedForGood) {
                Text(
                    text = stringResource(R.string.presentation_batch_g_cast_perm_denied_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }

            Button(
                onClick = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = if (deniedForGood) {
                        stringResource(R.string.presentation_batch_g_cast_open_app_settings)
                    } else {
                        stringResource(R.string.presentation_batch_g_cast_allow_access)
                    }
                )
            }
        }
    }
}

@Composable
private fun castFailureReasonText(failure: CastConnectionFailure): String = when (failure.reason) {
    CastFailureReason.TIMEOUT -> stringResource(R.string.presentation_batch_g_cast_failure_timeout)
    CastFailureReason.NETWORK -> stringResource(R.string.presentation_batch_g_cast_failure_network)
    CastFailureReason.REFUSED -> stringResource(R.string.presentation_batch_g_cast_failure_refused)
    CastFailureReason.RECEIVER_APP -> stringResource(R.string.presentation_batch_g_cast_failure_receiver)
    CastFailureReason.MEDIA_LOAD -> stringResource(R.string.presentation_batch_g_cast_failure_media)
    CastFailureReason.LOCAL_SERVER -> stringResource(R.string.presentation_batch_g_cast_failure_server)
    CastFailureReason.UNKNOWN -> {
        val code = failure.statusCode
        if (code != null) {
            stringResource(R.string.presentation_batch_g_cast_failure_unknown_code, code)
        } else {
            stringResource(R.string.presentation_batch_g_cast_failure_unknown)
        }
    }
}

/** Says which device could not be reached and why, until dismissed or the next attempt. */
@Composable
private fun CastFailureBanner(
    failure: CastConnectionFailure,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val routeName = failure.routeName?.takeIf { it.isNotBlank() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(22.dp),
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (routeName != null) {
                        stringResource(R.string.presentation_batch_g_cast_failure_title_named, routeName)
                    } else {
                        stringResource(R.string.presentation_batch_g_cast_failure_title)
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = castFailureReasonText(failure),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.presentation_batch_g_cast_cd_dismiss_error)
                )
            }
        }
    }
}

/** Bluetooth devices are listed but Wi-Fi is not connected, so no Cast device can show up. */
@Composable
private fun CastWifiHint(onOpenWifiSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(
                onClickLabel = stringResource(R.string.presentation_batch_g_cast_wifi_settings),
                role = Role.Button,
                onClick = onOpenWifiSettings
            ),
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainer,
        contentColor = colors.onSurfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = Icons.Rounded.WifiOff, contentDescription = null)
            Text(
                text = stringResource(R.string.presentation_batch_g_cast_no_devices_wifi_hint),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun missingCastPermissions(context: Context, permissions: List<String>): List<String> {
    return permissions.filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }
}

@Composable
private fun CastSheetContent(
    state: CastSheetUiState,
    onSelectDevice: (String) -> Unit,
    onDisconnect: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onTurnOnWifi: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onDismissFailure: () -> Unit,
    startWithControls: Boolean = true
) {
    val allConnectivityOff = state.allConnectivityOff
    val configuration = LocalConfiguration.current
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val maxPagerHeight = (
        configuration.screenHeightDp.dp -
            safeInsets.calculateTopPadding() -
            safeInsets.calculateBottomPadding() -
            212.dp
        ).coerceAtLeast(280.dp)
    val pagerState = rememberPagerState(
        initialPage = if (startWithControls) 0 else 1,
        pageCount = { 2 }
    )
    val scope = rememberCoroutineScope()
    var heightAnimationEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        heightAnimationEnabled = true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // The spinner sits beside the title on both tabs, so a scan starting or ending never
            // changes the height of the sheet.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(start = 6.dp, end = 8.dp),
                    text = stringResource(R.string.presentation_batch_g_cast_title_connect),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.isSearching) {
                    val searchingLabel = stringResource(R.string.presentation_batch_g_cast_scanning_nearby)
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(22.dp)
                            .semantics { contentDescription = searchingLabel },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        strokeWidth = 2.5.dp,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxPagerHeight)
                .animateContentSize(
                    animationSpec = if (heightAnimationEnabled) {
                        tween(durationMillis = 280, easing = FastOutSlowInEasing)
                    } else {
                        snap()
                    },
                    alignment = Alignment.TopCenter
                )
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .wrapContentHeight()
                    .fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) { page ->
                when (page) {
                    0 -> CastControlsTabContent(
                        state = state,
                        allConnectivityOff = allConnectivityOff,
                        onDisconnect = onDisconnect,
                        onVolumeChange = onVolumeChange,
                        onTurnOnWifi = onTurnOnWifi,
                        onOpenBluetoothSettings = onOpenBluetoothSettings,
                        onRefresh = onRefresh,
                        onRequestPermission = onRequestPermission,
                        bottomSpacing = 20.dp,
                    )
                    1 -> CastDevicesTabContent(
                        state = state,
                        onSelectDevice = onSelectDevice,
                        onTurnOnWifi = onTurnOnWifi,
                        onOpenBluetoothSettings = onOpenBluetoothSettings,
                        onRefresh = onRefresh,
                        onRequestPermission = onRequestPermission,
                        onDismissFailure = onDismissFailure,
                        maxContentHeight = maxPagerHeight,
                    )
                }
            }
        }

        PrimaryTabRow(
            selectedTabIndex = pagerState.currentPage,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(5.dp),
            containerColor = Color.Transparent,
            divider = {},
            indicator = {}
        ) {
            TabAnimation(
                index = 0,
                title = stringResource(R.string.presentation_batch_g_cast_tab_controls),
                selectedIndex = pagerState.currentPage,
                onClick = {
                    scope.launch {
                        pagerState.animateScrollToPage(0)
                    }
                },
                transformOrigin = TransformOrigin(0f, 0.5f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Speaker,
                        contentDescription = null,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.presentation_batch_g_cast_tab_controls).uppercase(),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            TabAnimation(
                index = 1,
                title = stringResource(R.string.presentation_batch_g_cast_tab_devices),
                selectedIndex = pagerState.currentPage,
                onClick = {
                    scope.launch {
                        pagerState.animateScrollToPage(1)
                    }
                },
                transformOrigin = TransformOrigin(1f, 0.5f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Devices,
                        contentDescription = null,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.presentation_batch_g_cast_tab_devices).uppercase(),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun CastControlsTabContent(
    state: CastSheetUiState,
    allConnectivityOff: Boolean,
    onDisconnect: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onTurnOnWifi: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    bottomSpacing: Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ActiveDeviceHero(
            device = state.activeDevice,
            onDisconnect = onDisconnect,
            onVolumeChange = onVolumeChange
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.presentation_batch_g_cast_connectivity),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = if (allConnectivityOff) {
                            stringResource(R.string.presentation_batch_g_cast_turn_on_wifi_bt)
                        } else {
                            stringResource(R.string.presentation_batch_g_cast_manage_radios)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.presentation_batch_g_cast_cd_refresh_connections))
                }
            }
            QuickSettingsRow(
                wifiOn = state.wifiRadioOn,
                wifiConnected = state.wifiEnabled,
                wifiSsid = state.wifiSsid,
                onWifiClick = onTurnOnWifi,
                bluetoothEnabled = state.isBluetoothEnabled,
                bluetoothName = state.bluetoothName,
                onBluetoothClick = if (state.bluetoothNeedsPermission) onRequestPermission else onOpenBluetoothSettings,
                bluetoothNeedsPermission = state.bluetoothNeedsPermission
            )
        }

        if (allConnectivityOff) {
            WifiOffIllustration(
                onTurnOnWifi = onTurnOnWifi,
                onOpenBluetoothSettings = onOpenBluetoothSettings
            )
        }

        Spacer(modifier = Modifier.height(bottomSpacing))
    }
}

@Composable
private fun CastDevicesTabContent(
    state: CastSheetUiState,
    onSelectDevice: (String) -> Unit,
    onTurnOnWifi: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onDismissFailure: () -> Unit,
    maxContentHeight: Dp,
) {
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxContentHeight)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item(key = "deviceSectionHeader") {
            DeviceSectionHeader(
                modifier = Modifier.fillMaxWidth(),
                isSearching = state.isSearching,
                hasDevices = state.hasOtherDevices,
                onRefresh = onRefresh
            )
        }

        // Always the same height, so the rows do not shift when a scan starts or ends.
        item(key = "searchProgress") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
            ) {
                if (state.isSearching) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp)),
                        color = colors.primary,
                        trackColor = colors.primary.copy(alpha = 0.12f)
                    )
                }
            }
        }

        state.failure?.let { failure ->
            item(key = "connectionFailure") {
                CastFailureBanner(failure = failure, onDismiss = onDismissFailure)
            }
        }

        if (state.bluetoothNeedsPermission) {
            item(key = "bluetoothPermission") {
                CastPermissionCard(
                    deniedForGood = state.permissionDeniedForGood,
                    onRequestPermission = onRequestPermission
                )
            }
        }

        // "This phone" is always in the list, and the current output is always the first row.
        items(state.devices, key = { "device_${it.id}" }) { device ->
            CastDeviceRow(
                device = device,
                onClick = { onSelectDevice(device.id) },
                modifier = Modifier.animateItem()
            )
        }

        when {
            state.allConnectivityOff -> item(key = "wifiOff") {
                WifiOffIllustration(
                    onTurnOnWifi = onTurnOnWifi,
                    onOpenBluetoothSettings = onOpenBluetoothSettings
                )
            }
            !state.hasOtherDevices && state.isSearching -> item(key = "scanningPlaceholder") {
                ScanningPlaceholderList()
            }
            !state.hasOtherDevices -> item(key = "emptyDevices") {
                EmptyDeviceState(
                    wifiConnected = state.wifiEnabled,
                    onSearchAgain = onRefresh,
                    onOpenWifiSettings = onTurnOnWifi
                )
            }
            !state.wifiEnabled -> item(key = "wifiHint") {
                CastWifiHint(onOpenWifiSettings = onTurnOnWifi)
            }
        }
    }
}

@Composable
private fun CastSheetContainer(
    onDismiss: () -> Unit,
    onExpansionChanged: (Float) -> Unit = {},
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    val hiddenOffsetPx = remember { mutableFloatStateOf(0f) }
    val sheetOffset = remember { Animatable(0f) }
    val contentAlpha = remember { Animatable(0f) }
    var isVisible by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var pendingOpenAnimation by remember { mutableStateOf(false) }
    var dragOffsetCache by remember { mutableStateOf<Float?>(null) }
    var pendingDragTarget by remember { mutableStateOf<Float?>(null) }
    var dragSnapJob by remember { mutableStateOf<Job?>(null) }

    fun resetDragPipeline() {
        dragOffsetCache = null
        pendingDragTarget = null
        dragSnapJob?.cancel()
        dragSnapJob = null
    }

    fun launchDragSnapLoopIfNeeded() {
        if (dragSnapJob?.isActive == true) return
        dragSnapJob = scope.launch {
            while (isActive) {
                val target = pendingDragTarget ?: break
                pendingDragTarget = null
                sheetOffset.snapTo(target)
                withFrameNanos { }
            }
            dragSnapJob = null
        }
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (isVisible) 0.45f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "scrimAlpha"
    )

    LaunchedEffect(sheetHeightPx) {
        if (sheetHeightPx == 0f) return@LaunchedEffect
        hiddenOffsetPx.floatValue = sheetHeightPx

        if (!isVisible) {
            sheetOffset.snapTo(sheetHeightPx)
            // Once we are snapped to the hidden position, make content visible (alpha 1)
            // so we can see it slide in.
            contentAlpha.snapTo(1f)
            isVisible = true
            onExpansionChanged(1f)
            pendingOpenAnimation = true
        }

        if (!isDismissing && sheetOffset.value > 0.5f) {
            resetDragPipeline()
            if (pendingOpenAnimation) {
                withFrameNanos { }
                pendingOpenAnimation = false
            }
            val hidden = hiddenOffsetPx.floatValue
            val travelFraction = if (hidden > 0f) {
                (abs(sheetOffset.value) / hidden).coerceIn(0f, 1f)
            } else {
                1f
            }
            val durationMillis = (220f + (130f * travelFraction)).toInt()
            sheetOffset.animateTo(0f, tween(durationMillis = durationMillis, easing = FastOutSlowInEasing))
        }
    }

    suspend fun animateToRest() {
        val hidden = hiddenOffsetPx.floatValue
        val travelFraction = if (hidden > 0f) {
            (abs(sheetOffset.value) / hidden).coerceIn(0f, 1f)
        } else {
            1f
        }
        val durationMillis = (170f + (120f * travelFraction)).toInt()
        sheetOffset.animateTo(0f, tween(durationMillis = durationMillis, easing = FastOutSlowInEasing))
    }

    fun dismissSheet(velocity: Float = 0f) {
        if (isDismissing) return
        isDismissing = true
        resetDragPipeline()
        val targetOffset = when {
            hiddenOffsetPx.floatValue > 0f -> hiddenOffsetPx.floatValue
            sheetHeightPx > 0f -> sheetHeightPx
            else -> sheetOffset.value + 1f // Ensure a movement path exists
        }
        scope.launch {
            isVisible = false
            onExpansionChanged(0f)
            try {
                sheetOffset.animateTo(
                    targetValue = targetOffset,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    initialVelocity = velocity
                )
            } finally {
                onDismiss()
            }
        }
    }

    val dragThreshold = with(density) { 72.dp.toPx() }

    // Shared logic for manual dragging (from header or nested scroll)
    fun onDrag(dragAmount: Float) {
        if (isDismissing) return
        val current = dragOffsetCache ?: sheetOffset.value
        val target = (current + dragAmount).coerceIn(0f, hiddenOffsetPx.floatValue)
        dragOffsetCache = target
        pendingDragTarget = target
        launchDragSnapLoopIfNeeded()
    }

    fun onDragEnd(velocity: Float) {
        if (isDismissing) return
        val settledOffset = pendingDragTarget ?: dragOffsetCache ?: sheetOffset.value
        resetDragPipeline()
        if (settledOffset > dragThreshold || velocity > 1400f) {
            dismissSheet(velocity)
        } else {
            scope.launch { animateToRest() }
        }
    }

    // Drag modifier for non-scrollable areas (e.g. Header)
    val sheetDragModifier = Modifier.pointerInput(dragThreshold, hiddenOffsetPx.floatValue) {
        val velocityTracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = { velocityTracker.resetTracking() },
            onVerticalDrag = { change, dragAmount ->
                change.consume()
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                onDrag(dragAmount)
            },
            onDragEnd = {
                val velocity = velocityTracker.calculateVelocity().y
                onDragEnd(velocity)
            },
            onDragCancel = {
                resetDragPipeline()
                scope.launch { animateToRest() }
            }
        )
    }

    // Nested scroll connection for the list area
    val nestedScrollConnection = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                if (sheetOffset.value > 0f) {
                    // Sheet is moving (dragging up/down while partially open).
                    // We consume all vertical delta to move the sheet.
                    val delta = available.y
                    // Dragging up (delta < 0) reduces offset (moves sheet up towards 0).
                    // Dragging down (delta > 0) increases offset (moves sheet down).
                    // Logic in onDrag handles addition correctly.
                    onDrag(delta)
                    return Offset(0f, delta)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                // If list reached top and user drags down (available.y > 0)
                if (available.y > 0f) {
                    onDrag(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (sheetOffset.value > 0f) {
                    onDragEnd(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    BackHandler(enabled = isVisible && !isDismissing) { dismissSheet() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = scrimAlpha))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { dismissSheet() }
        )

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .onGloballyPositioned {
                    val height = it.size.height.toFloat()
                    if (height != sheetHeightPx) sheetHeightPx = height
                }
                // Transform-only motion keeps frame budget predictable during open/close animations.
                .graphicsLayer {
                    translationY = sheetOffset.value
                    alpha = contentAlpha.value
                }
                .then(sheetDragModifier)
                .nestedScroll(nestedScrollConnection),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            tonalElevation = 12.dp,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Box(modifier = Modifier.padding(bottom = 18.dp)) {
                content()
            }
        }
    }

    // Cast overlay fraction is handled at state-level to avoid frame-by-frame parent recomposition.
}

@Composable
private fun CollapsibleCastTopBar(
    modifier: Modifier = Modifier,
    collapseFraction: Float,
    isScanning: Boolean,
    wifiOn: Boolean,
    wifiConnected: Boolean,
    wifiSsid: String?,
    onWifiClick: () -> Unit,
    isBluetoothEnabled: Boolean,
    bluetoothName: String?,
    onBluetoothClick: () -> Unit,
    maxHeight: Dp
) {
    val contentAlpha by animateFloatAsState(
        targetValue = 1f - collapseFraction,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "topBarAlpha"
    )
    val translationYOffset by animateDpAsState(
        targetValue = (-12).dp * collapseFraction,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "topBarTranslation"
    )
    val collapsedTitleAlpha by animateFloatAsState(
        targetValue = collapseFraction,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "collapsedTitle"
    )

    val density = LocalDensity.current

    Box(
        modifier = modifier
            .heightIn(min = 0.dp, max = maxHeight)
            .clipToBounds()
    ) {
        //Ch
//        Box(
//            modifier = Modifier
//                .align(Alignment.BottomStart)
//                .padding(bottom = 20.dp, start = 4.dp)
//                .graphicsLayer{
//                    alpha = (collapsedTitleAlpha)
//                }
//                .background(
//                    color = MaterialTheme.colorScheme.surfaceContainerLow,
//                    shape = CircleShape
//                )
//        ) {
//            Text(
//                text = stringResource(R.string.presentation_batch_g_cast_title_connect),
//                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
//                modifier = Modifier
//                    .align(Alignment.Center)
//                    .padding(horizontal = 10.dp, vertical = 6.dp)
//                    .graphicsLayer { alpha = (collapsedTitleAlpha) },
//                maxLines = 1
//            )
//        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(bottom = 12.dp)
                .graphicsLayer {
                    alpha = contentAlpha
                    translationY = with(density) { translationYOffset.toPx() }
                },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = CircleShape
                    )
            ) {
                Text(
                    modifier = Modifier.padding(start = 4.dp),
                    text = stringResource(R.string.presentation_batch_g_cast_title_connect),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            AnimatedVisibility(
                visible = isScanning,
                enter = fadeIn(animationSpec = tween(180)),
                exit = fadeOut(animationSpec = tween(160)),
                label = "scanningIndicator"
            ) {
                BadgeChip(
                    text = stringResource(R.string.presentation_batch_g_cast_scanning_nearby),
                    iconVector = Icons.Filled.Refresh,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            }

            QuickSettingsRow(
                wifiOn = wifiOn,
                wifiConnected = wifiConnected,
                wifiSsid = wifiSsid,
                onWifiClick = onWifiClick,
                bluetoothEnabled = isBluetoothEnabled,
                bluetoothName = bluetoothName,
                onBluetoothClick = onBluetoothClick
            )
        }
    }
}

@Composable
private fun DeviceSectionHeader(
    modifier: Modifier = Modifier,
    isSearching: Boolean,
    hasDevices: Boolean,
    onRefresh: () -> Unit
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.presentation_batch_g_cast_nearby_devices),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            // With nothing found the empty card below already says so; don't say it twice.
            val status = when {
                isSearching -> stringResource(R.string.presentation_batch_g_cast_searching)
                hasDevices -> stringResource(R.string.presentation_batch_g_cast_tap_to_connect)
                else -> null
            }
            if (status != null) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        IconButton(
            onClick = onRefresh,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.clip(RoundedCornerShape(16.dp))
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.presentation_batch_g_cast_cd_refresh_devices))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActiveDeviceHero(
    device: ActiveDeviceUi,
    onDisconnect: () -> Unit,
    onVolumeChange: (Float) -> Unit
) {
    var sliderValue by remember(device.id, device.volume) { mutableFloatStateOf(device.volume) }
    LaunchedEffect(device.volume) { sliderValue = device.volume }
    val haptics = LocalHapticFeedback.current

    val discreteSteps = remember(device.volumeRange) {
        val span = device.volumeRange.endInclusive - device.volumeRange.start
        if (span <= 1f) 20 else span.toInt().coerceAtLeast(0) - 1
    }.coerceAtLeast(0)
    var lastStep by remember(device.id) { mutableIntStateOf(-1) }

    val heroShape = AbsoluteSmoothCornerShape(
        cornerRadiusTL = 42.dp,
        cornerRadiusTR = 20.dp,
        cornerRadiusBL = 20.dp,
        cornerRadiusBR = 42.dp,
        smoothnessAsPercentTL = 70,
        smoothnessAsPercentTR = 70,
        smoothnessAsPercentBL = 70,
        smoothnessAsPercentBR = 70
    )

    Card(
        shape = heroShape,
        colors = CardDefaults.cardColors(
            containerColor = if (device.isRemote) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.tertiaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(62.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(
                                    alpha = if (device.isConnecting) 0.18f else 0.12f
                                ),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (device.isConnecting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(34.dp),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                trackColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.2f),
                                strokeWidth = 4.dp,
                                strokeCap = StrokeCap.Round
                            )
                        } else {
                            Icon(
                                imageVector = device.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                // La columna de texto dicta la altura de la Row
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = device.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 2
                    )

                    val statusText = buildString {
                        append(device.subtitle)
                        append(" • ")
                        append(device.connectionLabel)
                    }

                    Text(
                        text = if (device.isConnecting && device.isRemote) stringResource(R.string.presentation_batch_g_cast_connecting_ellipsis) else statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1
                    )
                    if (device.isRemote) {
                        // Stays enabled while connecting, where it cancels the attempt.
                        Button(
                            onClick = onDisconnect,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(
                                modifier = Modifier.size(22.dp),
                                painter = painterResource(R.drawable.rounded_mimo_disconnect_24),
                                contentDescription = null,
                            )
                            Spacer(
                                modifier = Modifier.width(6.dp)
                            )
                            Text(
                                if (device.isConnecting) {
                                    stringResource(R.string.presentation_batch_g_cast_cancel)
                                } else {
                                    stringResource(R.string.presentation_batch_g_cast_disconnect)
                                }
                            )
                        }
                    }
                }
            }

            if (!device.canAdjustVolume) {
                // Some Cast devices only take volume changes on the device itself.
                Text(
                    text = stringResource(R.string.presentation_batch_g_cast_volume_fixed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (device.isRemote) stringResource(R.string.presentation_batch_g_cast_volume_device) else stringResource(R.string.presentation_batch_g_cast_volume_phone),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = buildVolumeLabel(sliderValue, device.volumeRange.endInclusive),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                val interactionSource = remember { MutableInteractionSource() }
                val volumeSliderLabel = if (device.isRemote) stringResource(R.string.presentation_batch_g_cast_volume_device) else stringResource(R.string.presentation_batch_g_cast_volume_phone)
                Slider(
                    value = sliderValue.coerceIn(device.volumeRange.start, device.volumeRange.endInclusive),
                    onValueChange = { newValue ->
                        sliderValue = newValue
                        val quantized = if (device.volumeRange.endInclusive <= 1f) {
                            (newValue * 20).toInt()
                        } else {
                            newValue.toInt()
                        }
                        if (quantized != lastStep) {
                            lastStep = quantized
                            com.twilighty.lmusic.presentation.haptics.LMusicHaptics.get().volumeStep()
                        }
                        onVolumeChange(newValue)
                    },
                    valueRange = device.volumeRange,
                    track = { sliderState ->
                        SliderDefaults.Track(
                            sliderState = sliderState,
                            modifier = Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            colors = SliderDefaults.colors(
                                activeTrackColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                inactiveTrackColor = MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.2f),
                                thumbColor = MaterialTheme.colorScheme.onTertiary
                            )
                        )
                    },
                    thumb = { sliderState ->
                        SliderDefaults.Thumb(
                            modifier = Modifier
                                .height(36.dp),
                            interactionSource = interactionSource,
                            sliderState = sliderState,
                            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onTertiaryContainer)
                        )
                    },
                    colors = SliderDefaults.colors(
                        activeTrackColor = MaterialTheme.colorScheme.tertiary,
                        inactiveTrackColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                        thumbColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = volumeSliderLabel }
                )
            }
        }
    }
}

private fun buildVolumeLabel(value: Float, max: Float): String {
    return if (max <= 1f) {
        "${(value * 100).toInt()}%"
    } else {
        "${value.toInt()} / ${max.toInt()}"
    }
}

/** The scan is over and found nothing. Says so, and offers the next step. */
@Composable
private fun EmptyDeviceState(
    wifiConnected: Boolean,
    onSearchAgain: () -> Unit,
    onOpenWifiSettings: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Devices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(R.string.presentation_batch_g_cast_no_devices_found),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (wifiConnected) {
                    stringResource(R.string.presentation_batch_g_cast_searching_hint)
                } else {
                    stringResource(R.string.presentation_batch_g_cast_no_devices_wifi_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = if (wifiConnected) onSearchAgain else onOpenWifiSettings,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Text(
                    text = if (wifiConnected) {
                        stringResource(R.string.presentation_batch_g_cast_search_again)
                    } else {
                        stringResource(R.string.presentation_batch_g_cast_wifi_settings)
                    }
                )
            }
        }
    }
}

@Composable
private fun castDeviceKindLabel(device: CastDeviceUi): String = when (device.kind) {
    CastDeviceKind.PHONE -> stringResource(R.string.presentation_batch_g_cast_local_playback)
    CastDeviceKind.SPEAKER -> stringResource(R.string.presentation_batch_g_cast_kind_speaker)
    CastDeviceKind.TV -> stringResource(R.string.presentation_batch_g_cast_kind_tv)
    CastDeviceKind.HEADPHONES -> stringResource(R.string.presentation_batch_g_cast_kind_headphones)
    CastDeviceKind.WATCH -> stringResource(R.string.presentation_batch_g_cast_kind_watch)
    CastDeviceKind.CAR -> stringResource(R.string.presentation_batch_g_cast_kind_car)
    CastDeviceKind.CAST -> stringResource(R.string.presentation_batch_g_cast_kind_cast)
    CastDeviceKind.BLUETOOTH -> stringResource(R.string.presentation_batch_g_cast_kind_bluetooth)
}

@Composable
private fun castDeviceStatusText(device: CastDeviceUi): String = when {
    device.isCurrentOutput -> stringResource(R.string.presentation_batch_g_cast_status_current_output)
    device.state == CastRowState.CONNECTED -> stringResource(R.string.presentation_batch_g_cast_status_connected)
    device.state == CastRowState.CONNECTING -> stringResource(R.string.presentation_batch_g_cast_status_connecting)
    device.state == CastRowState.FAILED -> stringResource(R.string.presentation_batch_g_cast_status_failed)
    device.isBluetooth -> stringResource(R.string.presentation_batch_g_cast_status_available_connect)
    else -> stringResource(R.string.presentation_batch_g_cast_status_available)
}

/** What a tap on the row does, read out by TalkBack ("Double tap to …"). */
@Composable
private fun castDeviceClickLabel(device: CastDeviceUi): String = when {
    device.isPhone -> stringResource(R.string.presentation_batch_g_cast_action_play_on_phone)
    device.isBluetooth && device.state == CastRowState.CONNECTED ->
        stringResource(R.string.presentation_batch_g_cast_action_choose_output)
    device.isBluetooth -> stringResource(R.string.presentation_batch_g_cast_action_bluetooth_settings)
    device.state == CastRowState.CONNECTED -> stringResource(R.string.presentation_batch_g_cast_disconnect)
    device.state == CastRowState.CONNECTING -> stringResource(R.string.presentation_batch_g_cast_action_cancel_connecting)
    device.state == CastRowState.FAILED -> stringResource(R.string.presentation_batch_g_cast_action_retry)
    else -> stringResource(R.string.presentation_batch_g_cast_action_connect)
}

@Composable
private fun CastDeviceRow(
    device: CastDeviceUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val (containerColor, onContainer) = when {
        device.isCurrentOutput -> colors.primaryContainer to colors.onPrimaryContainer
        device.state == CastRowState.FAILED -> colors.errorContainer to colors.onErrorContainer
        else -> colors.surfaceContainerHigh to colors.onSurface
    }
    val rowShape = RoundedCornerShape(28.dp)
    val statusText = castDeviceStatusText(device)
    val clickLabel = castDeviceClickLabel(device)
    // The phone row does nothing while the phone is already the output.
    val isInert = device.isPhone && device.isCurrentOutput

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(rowShape)
            .then(
                if (isInert) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier.clickable(
                        onClickLabel = clickLabel,
                        role = Role.Button,
                        onClick = onClick
                    )
                }
            ),
        shape = rowShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                if (device.isCurrentOutput) {
                    CurrentOutputBadge(color = onContainer.copy(alpha = 0.12f))
                } else {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(color = onContainer.copy(alpha = 0.12f), shape = CircleShape)
                    )
                }

                Icon(
                    imageVector = castDeviceIcon(device.kind),
                    contentDescription = null,
                    tint = onContainer,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BadgeChip(
                        text = statusText,
                        icon = when {
                            device.isPhone -> null
                            device.isBluetooth -> R.drawable.rounded_bluetooth_24
                            else -> R.drawable.rounded_wifi_24
                        },
                        contentColor = onContainer
                    )
                    Text(
                        text = device.description ?: castDeviceKindLabel(device),
                        style = MaterialTheme.typography.bodySmall,
                        color = onContainer.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(end = 4.dp)
            ) {
                val batteryPercent = device.batteryPercent
                when {
                    device.state == CastRowState.CONNECTING -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = onContainer,
                            trackColor = onContainer.copy(alpha = 0.2f),
                            strokeWidth = 2.5.dp,
                            strokeCap = StrokeCap.Round
                        )
                    }
                    device.isBluetooth && batteryPercent != null && device.state == CastRowState.CONNECTED -> {
                        BluetoothBatteryIndicator(
                            batteryPercent = batteryPercent,
                            contentColor = onContainer
                        )
                    }
                    device.isCurrentOutput && device.hasVariableVolume && device.volumeMax > 0 -> {
                        Text(
                            text = stringResource(R.string.presentation_batch_h_cast_volume_levels, device.volume, device.volumeMax),
                            style = MaterialTheme.typography.labelSmall,
                            color = onContainer
                        )
                    }
                }
                if (device.isCurrentOutput) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = onContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * The slowly turning scalloped backdrop behind the current output's icon. Only that one row
 * composes it, and the angle is read while drawing, so the other rows are never recomposed.
 */
@Composable
private fun BoxScope.CurrentOutputBadge(color: Color) {
    val transition = rememberInfiniteTransition(label = "activeDeviceRotation")
    val rotation = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "deviceRotation"
    )
    val scallopShape = remember { RoundedStarShape(sides = 8, curve = 0.10, rotation = 0f) }
    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                rotationZ = rotation.value
                scaleX = 1.16f
                scaleY = 1.16f
            }
            .background(color = color, shape = scallopShape)
    )
}

@Composable
private fun BluetoothBatteryIndicator(
    batteryPercent: Int,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.BatteryFull,
            contentDescription = stringResource(R.string.presentation_batch_g_cast_cd_battery),
            tint = contentColor,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = stringResource(R.string.presentation_batch_g_sync_percent, batteryPercent.coerceIn(0, 100)),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor
        )
    }
}

@Composable
private fun BadgeChip(
    text: String,
    icon: Int? = null,
    iconVector: ImageVector? = null,
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(contentColor.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when {
            icon != null -> Icon(painterResource(id = icon), contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            iconVector != null -> Icon(iconVector, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
        }
        Text(
            text = text,
            maxLines = 1,
            style = MaterialTheme.typography.labelMedium,
            overflow = TextOverflow.Ellipsis,
            color = contentColor
        )
    }
}

@Composable
private fun QuickSettingsRow(
    wifiOn: Boolean,
    wifiConnected: Boolean,
    wifiSsid: String?,
    onWifiClick: () -> Unit,
    bluetoothEnabled: Boolean,
    bluetoothName: String?,
    onBluetoothClick: () -> Unit,
    bluetoothNeedsPermission: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        QuickSettingTile(
            label = if (wifiConnected && !wifiSsid.isNullOrEmpty()) wifiSsid else stringResource(R.string.presentation_batch_g_cast_wifi),
            subtitle = when {
                !wifiOn -> stringResource(R.string.presentation_batch_g_cast_wifi_off)
                wifiConnected -> stringResource(R.string.presentation_batch_g_cast_wifi_connected)
                else -> stringResource(R.string.presentation_batch_g_cast_wifi_on)
            },
            icon = if (wifiOn) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
            isActive = wifiOn,
            onClick = onWifiClick,
            modifier = Modifier.weight(1f)
        )
        QuickSettingTile(
            label = if (bluetoothEnabled && !bluetoothName.isNullOrEmpty()) bluetoothName else stringResource(R.string.presentation_batch_g_cast_bluetooth),
            subtitle = if (bluetoothNeedsPermission) {
                // Without the permission the app cannot tell whether Bluetooth is on, so it does not say "Off".
                stringResource(R.string.presentation_batch_g_cast_bt_needs_permission)
            } else if (bluetoothEnabled) {
                if (!bluetoothName.isNullOrEmpty()) stringResource(R.string.presentation_batch_g_cast_bt_connected) else stringResource(R.string.presentation_batch_g_cast_bt_on)
            } else stringResource(R.string.presentation_batch_g_cast_bt_off),
            icon = if (bluetoothEnabled) Icons.Rounded.Bluetooth else Icons.Rounded.BluetoothDisabled,
            isActive = bluetoothEnabled,
            onClick = onBluetoothClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickSettingTile(
    label: String,
    subtitle: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Definimos la forma específica para el estado activo
    val activeShape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = 18.dp,
            cornerRadiusTR = 18.dp,
            cornerRadiusBL = 18.dp,
            cornerRadiusBR = 18.dp,
            smoothnessAsPercentTL = 70,
            smoothnessAsPercentTR = 70,
            smoothnessAsPercentBL = 70,
            smoothnessAsPercentBR = 70
        )
    }

    // El fondo del Tile ahora siempre es surface, pero mantenemos una transición suave si quisieras cambiarlo levemente
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = MaterialTheme.colorScheme.onSurface

    // Colores dinámicos para el ICONO (Círculo interno)
    val iconBoxColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.primary else contentColor.copy(alpha = 0.1f),
        label = "iconBoxColor"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.onPrimary else contentColor,
        label = "iconTint"
    )

    Surface(
        modifier = modifier
            .height(72.dp)
            // Aquí alternamos la forma según el estado
            .clip(if (isActive) activeShape else CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // El contenedor del icono es el que lleva el color primario ahora
            Box(
                modifier = Modifier
                    .size(40.dp) // Un poco más grande para lucir la forma y el color
                    .clip(CircleShape)
                    .background(iconBoxColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = iconTint
                )
            }

            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f) // Asegura que el texto ocupe el espacio restante
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = contentColor.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun WifiOffIllustration(
    onTurnOnWifi: () -> Unit,
    onOpenBluetoothSettings: () -> Unit
) {
    val shape = AbsoluteSmoothCornerShape(
        cornerRadiusTL = 38.dp,
        cornerRadiusTR = 20.dp,
        cornerRadiusBL = 20.dp,
        cornerRadiusBR = 38.dp,
        smoothnessAsPercentTL = 70,
        smoothnessAsPercentTR = 70,
        smoothnessAsPercentBL = 70,
        smoothnessAsPercentBR = 70
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val prim1 = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            val prim2 = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            val prim3 = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.size(120.dp)) {
                drawCircle(color = prim1, radius = size.minDimension / 2)
                drawCircle(
                    color = prim2,
                    radius = size.minDimension / 3,
                    style = Stroke(width = 10.dp.toPx())
                )
                drawCircle(color = prim3, radius = size.minDimension / 6)
            }
            Text(
                text = stringResource(R.string.presentation_batch_g_cast_connections_off_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = stringResource(R.string.presentation_batch_g_cast_connections_off_body),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = onTurnOnWifi,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(stringResource(R.string.presentation_batch_g_cast_turn_on_wifi))
                }

                Button(
                    onClick = onOpenBluetoothSettings,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(stringResource(R.string.presentation_batch_g_cast_open_bluetooth))
                }
            }
        }
    }
}

@Composable
private fun ScanningPlaceholderList() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 28.dp,
                            topEnd = 4.dp,
                            bottomEnd = 28.dp,
                            bottomStart = 4.dp
                        )
                    )
            )
        }
    }
}

@Composable
private fun ScanningIndicator(isActive: Boolean) {
    val infinite = rememberInfiniteTransition(label = "scanPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = FastOutSlowInEasing)),
        label = "pulse"
    )
    val prim = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(18.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            drawCircle(
                color = prim,
                radius = (size.minDimension / 2) * if (isActive) pulse else 0.8f,
                alpha = if (isActive) 0.8f else 0.4f
            )
        }
    }
}

private fun previewPhoneRow(isCurrentOutput: Boolean) = CastDeviceUi(
    id = CAST_PHONE_DEVICE_ID,
    name = "This phone",
    kind = CastDeviceKind.PHONE,
    state = if (isCurrentOutput) CastRowState.CONNECTED else CastRowState.AVAILABLE,
    isCurrentOutput = isCurrentOutput
)

private fun previewPhoneHero(connectionLabel: String) = ActiveDeviceUi(
    id = CAST_PHONE_DEVICE_ID,
    title = "This phone",
    subtitle = "Local playback",
    isRemote = false,
    icon = Icons.Rounded.PhoneAndroid,
    isConnecting = false,
    volume = 0.4f,
    volumeRange = 0f..1f,
    connectionLabel = connectionLabel
)

@Composable
private fun CastSheetPreviewContent(state: CastSheetUiState) {
    CastSheetContent(
        state = state,
        onSelectDevice = {},
        onDisconnect = {},
        onVolumeChange = {},
        onTurnOnWifi = {},
        onOpenBluetoothSettings = {},
        onRefresh = {},
        onRequestPermission = {},
        onDismissFailure = {},
        startWithControls = false
    )
}

@Composable
@Preview(showBackground = true)
private fun CastSheetScanningPreview() {
    CastSheetPreviewContent(
        CastSheetUiState(
            wifiRadioOn = true,
            wifiEnabled = true,
            wifiSsid = "Home Wi-Fi",
            isSearching = true,
            devices = listOf(previewPhoneRow(isCurrentOutput = true)),
            activeDevice = previewPhoneHero("Playing"),
            isBluetoothEnabled = true
        )
    )
}

@Composable
@Preview(showBackground = true)
private fun CastSheetDevicesPreview() {
    val devices = listOf(
        CastDeviceUi(
            id = "1",
            name = "Living room TV",
            kind = CastDeviceKind.TV,
            state = CastRowState.CONNECTING,
            isCurrentOutput = false,
            description = "Chromecast"
        ),
        previewPhoneRow(isCurrentOutput = true),
        CastDeviceUi(
            id = "2",
            name = "Pixel Buds Pro",
            kind = CastDeviceKind.HEADPHONES,
            state = CastRowState.AVAILABLE,
            isCurrentOutput = false,
            isBluetooth = true
        ),
        CastDeviceUi(
            id = "3",
            name = "Kitchen speaker",
            kind = CastDeviceKind.SPEAKER,
            state = CastRowState.FAILED,
            isCurrentOutput = false
        )
    )
    CastSheetPreviewContent(
        CastSheetUiState(
            wifiRadioOn = true,
            wifiEnabled = true,
            wifiSsid = "Office 5G",
            isSearching = false,
            devices = devices,
            activeDevice = previewPhoneHero("Playing"),
            isBluetoothEnabled = true,
            failure = CastConnectionFailure(
                routeId = "3",
                routeName = "Kitchen speaker",
                reason = CastFailureReason.TIMEOUT
            )
        )
    )
}

@Composable
@Preview(showBackground = true)
private fun CastSheetWifiOffPreview() {
    CastSheetPreviewContent(
        CastSheetUiState(
            wifiRadioOn = false,
            wifiEnabled = false,
            isSearching = false,
            devices = listOf(previewPhoneRow(isCurrentOutput = true)),
            activeDevice = previewPhoneHero("Paused"),
            isBluetoothEnabled = false,
            bluetoothNeedsPermission = true
        )
    )
}
