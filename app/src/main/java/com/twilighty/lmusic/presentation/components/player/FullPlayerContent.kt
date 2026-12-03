package com.twilighty.lmusic.presentation.components.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import com.twilighty.lmusic.data.model.Lyrics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics
import com.twilighty.lmusic.presentation.haptics.LMusicHaptics
import com.twilighty.lmusic.presentation.components.TimerOptionsBottomSheet
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LoadingIndicator
// import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults // Removed
// import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState // Removed
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.Artist
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.preferences.AlbumArtQuality
import com.twilighty.lmusic.data.preferences.CarouselStyle
import com.twilighty.lmusic.data.preferences.FullPlayerLoadingTweaks
import com.twilighty.lmusic.presentation.components.AlbumCarouselSection
import com.twilighty.lmusic.presentation.components.SafeOriginalAlbumArtSize
import coil.size.Size as CoilSize
import com.twilighty.lmusic.presentation.components.AutoScrollingTextOnDemand
import com.twilighty.lmusic.presentation.components.LocalMaterialTheme
import com.twilighty.lmusic.presentation.components.LyricsSheet
import com.twilighty.lmusic.presentation.components.scoped.rememberSmoothProgress
import com.twilighty.lmusic.presentation.components.subcomps.FetchLyricsDialog
import com.twilighty.lmusic.presentation.viewmodel.LyricsSearchUiState
import com.twilighty.lmusic.presentation.viewmodel.PlayerSheetState
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.ui.theme.GoogleSansRounded
import com.twilighty.lmusic.utils.AudioMetaUtils.mimeTypeToFormat
import com.twilighty.lmusic.utils.LyricsImportFailureReason
import com.twilighty.lmusic.utils.LyricsImportSecurity
import com.twilighty.lmusic.utils.LyricsImportValidationResult
import com.twilighty.lmusic.utils.ValidatedLyricsImport
import com.twilighty.lmusic.utils.formatDuration
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import timber.log.Timber
import java.util.Locale
import kotlin.math.roundToLong
import com.twilighty.lmusic.presentation.components.WavySliderExpressive
import com.twilighty.lmusic.presentation.components.ToggleSegmentButton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

private const val PREVIOUS_TRACK_RESTART_THRESHOLD_MS = 10_000L
private const val SKIP_COMMAND_GUARD_MS = 96L
private const val DELAYED_CONTENT_CLOSE_SETTLE_MS = 400L

private enum class SkipDirection { PREVIOUS, NEXT }

private suspend fun validateLyricsImport(
    context: Context,
    uri: Uri
): LyricsImportValidationResult = withContext(Dispatchers.IO) {
    val contentResolver = context.contentResolver

    var fileName = ""
    var fileSize: Long? = null
    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            fileName = if (nameIndex != -1) cursor.getString(nameIndex) else ""
            fileSize = if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
                cursor.getLong(sizeIndex)
            } else {
                null
            }
        }
    }

    contentResolver.openInputStream(uri)?.use { inputStream ->
        LyricsImportSecurity.validateImportedLyricsFile(
            fileName = fileName,
            mimeType = contentResolver.getType(uri),
            inputStream = inputStream,
            reportedSizeBytes = fileSize
        )
    } ?: LyricsImportValidationResult.Invalid(LyricsImportFailureReason.EMPTY_CONTENT)
}

@androidx.annotation.OptIn(UnstableApi::class)
@SuppressLint("StateFlowValueCalledInComposition")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FullPlayerContent(
    currentSong: Song?,
    currentPlaybackQueue: ImmutableList<Song>,
    currentQueueSourceName: String,
    currentMediaItemIndex: Int = -1,
    isShuffleEnabled: Boolean,
    shuffleTransitionInProgress: Boolean,
    repeatMode: Int,
    /**
     * Read where it is needed (progress sampling, wavy slider), so crossing the "fully open"
     * threshold at the end of the expand animation does not recompose the whole full player.
     */
    allowRealtimeUpdatesProvider: () -> Boolean = { true },
    expansionFractionProvider: () -> Float,
    /**
     * The sheet state, read where it is needed. Passed as a value it recomposed this composable and
     * all four sections on the frame the sheet state flipped: the first frame of a tap-to-open, and
     * the frame right after the finger lifts on a drag.
     */
    currentSheetStateProvider: () -> PlayerSheetState,
    carouselStyle: String,
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActiveProvider: () -> Boolean = { false },
    /** Told when a full-screen overlay of the player (the lyrics sheet) opens or closes. */
    onOverlayOpenChanged: (Boolean) -> Unit = {},
    playerViewModel: PlayerViewModel, // For stable state like totalDuration and lyrics
    // State Providers
    currentPositionProvider: () -> Long,
    isPlayingProvider: () -> Boolean,
    playWhenReadyProvider: () -> Boolean,
    isFavoriteProvider: () -> Boolean,
    repeatModeProvider: () -> Int,
    isShuffleEnabledProvider: () -> Boolean,
    totalDurationProvider: () -> Long,
    lyricsProvider: () -> Lyrics? = { null }, 
    // State
    isCastConnecting: Boolean = false,
    // Event Handlers
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onCollapse: () -> Unit,
    onShowQueueClicked: () -> Unit,
    onQueueDragStart: () -> Unit,
    onQueueDrag: (Float) -> Unit,
    onQueueRelease: (Float, Float) -> Unit,
    onShowCastClicked: () -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onShowSongOptions: (Song) -> Unit = {}
) {
    var retainedSong by remember { mutableStateOf(currentSong) }
    LaunchedEffect(currentSong?.id) {
        if (currentSong != null) {
            retainedSong = currentSong
        }
    }

    val song = currentSong ?: retainedSong ?: return // Keep the player visible while transitioning
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showArtistPicker by rememberSaveable { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    val latestOnOverlayOpenChanged by rememberUpdatedState(onOverlayOpenChanged)
    LaunchedEffect(showLyricsSheet) { latestOnOverlayOpenChanged(showLyricsSheet) }
    // Low-RAM devices keep the old behaviour: the sections are composed when they are first shown.
    val precomposeContext = LocalContext.current
    val precomposeSections = remember(precomposeContext) { !isLowRamDevice(precomposeContext) }
    
    val lyricsSearchUiState by playerViewModel.lyricsSearchUiState.collectAsStateWithLifecycle()

    // Single subscription — replaces 11 independent collectAsStateWithLifecycle calls.
    // distinctUntilChanged in the ViewModel ensures this only emits when something
    // actually changed, batching multiple rapid updates into one recomposition.
    val fullPlayerSlice by playerViewModel.fullPlayerSlice.collectAsStateWithLifecycle()
    val currentSongArtists = fullPlayerSlice.currentSongArtists
    val lyricsSyncOffset = fullPlayerSlice.lyricsSyncOffset
    val albumArtQuality = fullPlayerSlice.albumArtQuality
    val playbackAudioMetadata = fullPlayerSlice.audioMetadata
    val showPlayerFileInfo = fullPlayerSlice.showPlayerFileInfo
    val immersiveLyricsEnabled = fullPlayerSlice.immersiveLyricsEnabled
    val immersiveLyricsTimeout = fullPlayerSlice.immersiveLyricsTimeout
    val isImmersiveTemporarilyDisabled = fullPlayerSlice.isImmersiveTemporarilyDisabled
    val isRemotePlaybackActive = fullPlayerSlice.isRemotePlaybackActive
    val selectedRouteName = fullPlayerSlice.selectedRouteName
    val isBluetoothEnabled = fullPlayerSlice.isBluetoothEnabled
    val bluetoothName = fullPlayerSlice.bluetoothName
    val navigationBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val queueGestureBottomExclusion = maxOf(20.dp, navigationBarBottomInset + 8.dp)
    val queueGestureBottomExclusionPx = with(LocalDensity.current) {
        queueGestureBottomExclusion.toPx()
    }

    var showFetchLyricsDialog by remember { mutableStateOf(false) }
    var totalDrag by remember { mutableStateOf(0f) }

    val context = LocalContext.current
    val fileImportScope = rememberCoroutineScope()
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            uri?.let {
                fileImportScope.launch {
                    try {
                        val validation = validateLyricsImport(context, it)
                        val validatedImport: ValidatedLyricsImport = when (validation) {
                            is LyricsImportValidationResult.Valid -> validation.value
                            is LyricsImportValidationResult.Invalid -> {
                                LMusicHaptics.get().error()
                                playerViewModel.sendToast(
                                    LyricsImportSecurity.messageFor(validation.reason)
                                )
                                return@launch
                            }
                        }

                        val currentSongId = currentSong?.id?.toLongOrNull()
                        if (currentSongId == null) {
                            playerViewModel.sendToast("No song selected for lyrics import.")
                            return@launch
                        }

                        playerViewModel.importLyricsFromFile(currentSongId, validatedImport)
                        showFetchLyricsDialog = false
                        showLyricsSheet = true
                    } catch (e: Exception) {
                        Timber.e(e, "Error reading imported lyrics file")
                        LMusicHaptics.get().error()
                        playerViewModel.sendToast("Error reading file.")
                    }
                }
            }
        }
    )

    // totalDurationValue is derived from stablePlayerState, so it's fine.
    // OPTIMIZATION: Use passed provider instead of collecting flow
    val totalDurationValue = totalDurationProvider()

    val playerOnBaseColor = LocalMaterialTheme.current.onPrimaryContainer
    val playerAccentColor = LocalMaterialTheme.current.primary
    val playerOnAccentColor = LocalMaterialTheme.current.onPrimary
    val transportPlayPauseColors = expressivePlayPauseButtonColors(LocalMaterialTheme.current)
    val transportSkipColors = expressiveSkipButtonColors(LocalMaterialTheme.current)
    val transportSkipButtonColors = TransportButtonColors(
        container = playerAccentColor,
        content = playerOnAccentColor
    )
    val progressActiveColor = playerOnBaseColor

    val placeholderColor = playerOnBaseColor.copy(alpha = 0.1f)
    val placeholderOnColor = playerOnBaseColor.copy(alpha = 0.2f)

    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE


    // Lógica para el botón de Lyrics en el reproductor expandido
    val onLyricsClick = {
        val lyrics = lyricsProvider()
        if (lyrics?.synced.isNullOrEmpty() && lyrics?.plain.isNullOrEmpty()) {
            // Si no hay letra, mostramos el diálogo para buscar
            showFetchLyricsDialog = true
        } else {
            // Si hay letra, mostramos el sheet directamente
            showLyricsSheet = true
        }
    }

    if (showFetchLyricsDialog) {
        MaterialTheme(
            colorScheme = LocalMaterialTheme.current,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            FetchLyricsDialog(
                uiState = lyricsSearchUiState,
                currentSong = song, // Use 'song' which is derived from args/retained
                onConfirm = { forcePick ->
                    // El usuario confirma, iniciamos la búsqueda
                    playerViewModel.fetchLyricsForCurrentSong(forcePick)
                },
                onPickResult = { result ->
                    playerViewModel.acceptLyricsSearchResultForCurrentSong(result)
                },
                onManualSearch = { title, artist ->
                    playerViewModel.searchLyricsManually(title, artist)
                },
                onDismiss = {
                    // El usuario cancela o cierra el diálogo
                    showFetchLyricsDialog = false
                    playerViewModel.resetLyricsSearchState()
                },
                onImport = {
                    filePickerLauncher.launch(com.twilighty.lmusic.utils.LyricsImportSecurity.pickerMimeTypes())
                }
            )
        }
    }

    // Observador para reaccionar al resultado de la búsqueda de letras
    LaunchedEffect(lyricsSearchUiState) {
        when (val state = lyricsSearchUiState) {
            is LyricsSearchUiState.Success -> {
                if (showFetchLyricsDialog) {
                    showFetchLyricsDialog = false
                    showLyricsSheet = true
                    playerViewModel.resetLyricsSearchState()
                }
            }
            is LyricsSearchUiState.Error -> {
            }
            else -> Unit
        }
    }

    val onAlbumSongSelected: (Song) -> Unit = { newSong ->
        playerViewModel.showAndPlaySong(
            song = newSong,
            contextSongs = currentPlaybackQueue,
            queueName = currentQueueSourceName
        )
    }

    val onSongMetadataQueueClick = {
        showSongInfoBottomSheet = true
        onShowQueueClicked()
    }

    val onSongMetadataArtistClick = {
        val resolvedArtistId = currentSongArtists.firstOrNull { it.id != 0L && it.id != -1L }?.id ?: song.artistId
        if (currentSongArtists.size > 1) {
            showArtistPicker = true
        } else {
            playerViewModel.triggerArtistNavigationFromPlayer(resolvedArtistId)
        }
    }

    var pendingCarouselIndex by remember { mutableStateOf<Int?>(null) }
    val currentQueueIndex = remember(song.id, currentMediaItemIndex, currentPlaybackQueue) {
        resolveQueueIndex(
            queue = currentPlaybackQueue,
            songId = song.id,
            currentMediaItemIndex = currentMediaItemIndex
        )
    }
    // Which way the last song change went in the queue (+1 next, -1 previous, 0 unknown): the
    // zoom-and-blur cover drifts that way. Worked out once per song.
    val lastQueueIndexForText = remember { intArrayOf(currentQueueIndex ?: -1) }
    val songChangeDirection = remember(song.id) {
        songChangeDirection(
            fromIndex = lastQueueIndexForText[0],
            toIndex = currentQueueIndex ?: -1,
            queueSize = currentPlaybackQueue.size
        )
    }
    SideEffect { lastQueueIndexForText[0] = currentQueueIndex ?: -1 }
    val skipRequests = remember {
        MutableSharedFlow<SkipDirection>(
            extraBufferCapacity = 16
        )
    }
    val latestQueue by rememberUpdatedState(currentPlaybackQueue)
    val latestSongId by rememberUpdatedState(song.id)
    val latestCurrentQueueIndex by rememberUpdatedState(currentQueueIndex)
    val latestRepeatMode by rememberUpdatedState(repeatMode)
    val latestIsRemotePlaybackActive by rememberUpdatedState(isRemotePlaybackActive)
    val latestCurrentPositionProvider by rememberUpdatedState(currentPositionProvider)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)

    LaunchedEffect(currentQueueIndex, pendingCarouselIndex) {
        if (pendingCarouselIndex == currentQueueIndex) {
            pendingCarouselIndex = null
        }
    }

    LaunchedEffect(pendingCarouselIndex, currentQueueIndex) {
        val targetIndex = pendingCarouselIndex ?: return@LaunchedEffect
        kotlinx.coroutines.delay(900)
        if (pendingCarouselIndex == targetIndex && currentQueueIndex != targetIndex) {
            pendingCarouselIndex = null
        }
    }

    LaunchedEffect(skipRequests) {
        skipRequests.collect { direction ->
            when (direction) {
                SkipDirection.NEXT -> latestOnNext()
                SkipDirection.PREVIOUS -> latestOnPrevious()
            }

            kotlinx.coroutines.delay(SKIP_COMMAND_GUARD_MS)
        }
    }

    fun predictSkipCarouselIndex(direction: SkipDirection): Int? {
        val queueSnapshot = latestQueue
        val baseIndex = pendingCarouselIndex
            ?: latestCurrentQueueIndex
            ?: queueSnapshot.indexOfFirst { it.id == latestSongId }.takeIf { it >= 0 }

        return when (direction) {
            SkipDirection.NEXT -> predictSkipNextCarouselIndex(
                currentIndex = baseIndex,
                queue = queueSnapshot,
                repeatMode = latestRepeatMode,
                isRemotePlaybackActive = latestIsRemotePlaybackActive
            )
            SkipDirection.PREVIOUS -> predictSkipPreviousCarouselIndex(
                currentIndex = baseIndex,
                queue = queueSnapshot,
                currentPositionMs = latestCurrentPositionProvider(),
                repeatMode = latestRepeatMode,
                isRemotePlaybackActive = latestIsRemotePlaybackActive
            )
        }
    }

    /** Returns true when a song change is expected (false: e.g. previous only restarts the song). */
    fun requestSkip(direction: SkipDirection): Boolean {
        val predictedTargetIndex = predictSkipCarouselIndex(direction)
        val sent = skipRequests.tryEmit(direction)
        if (sent && predictedTargetIndex != null) {
            pendingCarouselIndex = predictedTargetIndex
        }
        return sent && (predictedTargetIndex != null || latestIsRemotePlaybackActive)
    }

    val onNextWithOptimisticCarousel = {
        requestSkip(SkipDirection.NEXT)
        Unit
    }

    val onPreviousWithOptimisticCarousel = {
        requestSkip(SkipDirection.PREVIOUS)
        Unit
    }

    val albumCoverSection: @Composable (Modifier) -> Unit = { modifier ->
        FullPlayerAlbumCoverSection(
            song = song,
            currentPlaybackQueue = currentPlaybackQueue,
            currentMediaItemIndex = currentQueueIndex ?: currentMediaItemIndex,
            carouselStyle = carouselStyle,
            loadingTweaks = loadingTweaks,
            precomposeContent = precomposeSections,
            isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetStateProvider = currentSheetStateProvider,
            isPlayingProvider = isPlayingProvider,
            playWhenReadyProvider = playWhenReadyProvider,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            albumArtQuality = albumArtQuality,
            requestedScrollIndex = pendingCarouselIndex,
            onSongSelected = onAlbumSongSelected,
            onAlbumClick = { albumSong ->
                playerViewModel.triggerAlbumNavigationFromPlayer(albumSong.albumId)
            },
            isFavoriteProvider = isFavoriteProvider,
            onFavoriteToggle = onFavoriteToggle,
            modifier = modifier,
            songChangeDirection = songChangeDirection,
            onSwipe = { direction ->
                requestSkip(if (direction > 0) SkipDirection.NEXT else SkipDirection.PREVIOUS)
            }
        )
    }

    val playerProgressSection: @Composable () -> Unit = {
        FullPlayerProgressSection(
            song = song,
            playbackMetadataMediaId = playbackAudioMetadata.mediaId,
            playbackMetadataMimeType = playbackAudioMetadata.mimeType,
            playbackMetadataBitrate = playbackAudioMetadata.bitrate,
            playbackMetadataSampleRate = playbackAudioMetadata.sampleRate,
            currentPositionProvider = currentPositionProvider,
            totalDurationValue = totalDurationValue,
            showPlayerFileInfo = showPlayerFileInfo,
            onSeek = onSeek,
            expansionFractionProvider = expansionFractionProvider,
            isPlayingProvider = isPlayingProvider,
            currentSheetStateProvider = currentSheetStateProvider,
            progressActiveColor = progressActiveColor,
            playerOnBaseColor = playerOnBaseColor,
            allowRealtimeUpdatesProvider = allowRealtimeUpdatesProvider,
            isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
            loadingTweaks = loadingTweaks,
            precomposeContent = precomposeSections
        )
    }

    val controlsSection: @Composable () -> Unit = {
        FullPlayerControlsSection(
            loadingTweaks = loadingTweaks,
            precomposeContent = precomposeSections,
            isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetStateProvider = currentSheetStateProvider,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isPlayingProvider = isPlayingProvider,
            onPrevious = onPreviousWithOptimisticCarousel,
            onPlayPause = onPlayPause,
            onNext = onNextWithOptimisticCarousel,
            transportPlayPauseColors = transportPlayPauseColors,
            transportSkipColors = transportSkipButtonColors,
            isShuffleEnabledProvider = isShuffleEnabledProvider,
            shuffleTransitionInProgress = shuffleTransitionInProgress,
            repeatModeProvider = repeatModeProvider,
            isFavoriteProvider = isFavoriteProvider,
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onFavoriteToggle = onFavoriteToggle,
            sleepTimerSlot = { slotModifier ->
                PlayerSleepTimerSegment(
                    playerViewModel = playerViewModel,
                    onClick = { showSleepTimerSheet = true },
                    modifier = slotModifier
                )
            }
        )
    }

    val portraitSongMetadataSection: @Composable () -> Unit = {
        FullPlayerSongMetadataSection(
            song = song,
            currentSongArtists = currentSongArtists,
            loadingTweaks = loadingTweaks,
            precomposeContent = precomposeSections,
            isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetStateProvider = currentSheetStateProvider,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isLandscape = false,
            onLyricsClick = onLyricsClick,
            playerOnBaseColor = playerOnBaseColor,
            playerViewModel = playerViewModel,
            gradientEdgeColor = LocalMaterialTheme.current.primaryContainer,
            chipColor = playerOnAccentColor.copy(alpha = 0.8f),
            chipContentColor = playerAccentColor,
            onQueueClick = onSongMetadataQueueClick,
            onArtistClick = onSongMetadataArtistClick
        )
    }

    val landscapeSongMetadataSection: @Composable () -> Unit = {
        FullPlayerSongMetadataSection(
            song = song,
            currentSongArtists = currentSongArtists,
            loadingTweaks = loadingTweaks,
            precomposeContent = precomposeSections,
            isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetStateProvider = currentSheetStateProvider,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isLandscape = true,
            onLyricsClick = onLyricsClick,
            playerOnBaseColor = playerOnBaseColor,
            playerViewModel = playerViewModel,
            gradientEdgeColor = LocalMaterialTheme.current.primaryContainer,
            chipColor = playerOnAccentColor.copy(alpha = 0.8f),
            chipContentColor = playerAccentColor,
            onQueueClick = onSongMetadataQueueClick,
            onArtistClick = onSongMetadataArtistClick
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.pointerInput(currentSheetStateProvider, queueGestureBottomExclusionPx) {
            val queueDragActivationThresholdPx = 4.dp.toPx()
            val quickFlickVelocityThreshold = -520f

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // Check condition AFTER the down event occurs
                val isFullyExpanded = currentSheetStateProvider() == PlayerSheetState.EXPANDED && expansionFractionProvider() >= 0.99f

                if (!isFullyExpanded) {
                    return@awaitEachGesture
                }

                val bottomGestureBoundaryY =
                    (size.height.toFloat() - queueGestureBottomExclusionPx).coerceAtLeast(0f)
                if (down.position.y >= bottomGestureBoundaryY) {
                    // Let the system Home/back gesture win near the bottom edge.
                    return@awaitEachGesture
                }

                // Proceed with gesture logic
                var dragConsumedByQueue = false
                val velocityTracker = VelocityTracker()
                var totalDrag = 0f
                velocityTracker.addPosition(down.uptimeMillis, down.position)

                drag(down.id) { change ->
                    val dragAmount = change.positionChange().y
                    totalDrag += dragAmount
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val isDraggingUp = totalDrag < -queueDragActivationThresholdPx

                    if (isDraggingUp && !dragConsumedByQueue) {
                        dragConsumedByQueue = true
                        onQueueDragStart()
                    }

                    if (dragConsumedByQueue) {
                        change.consume()
                        onQueueDrag(dragAmount)
                    }
                }

                val velocity = velocityTracker.calculateVelocity().y
                if (dragConsumedByQueue) {
                    onQueueRelease(totalDrag, velocity)
                } else if (
                    totalDrag < -(queueDragActivationThresholdPx * 2f) &&
                    velocity < quickFlickVelocityThreshold
                ) {
                    // Treat short/fast upward flick as queue-open intent.
                    onQueueRelease(totalDrag, velocity)
                }
            }
        },
        topBar = {
            // MD3: TopAppBar 在竖屏时滑入，横屏时向上滑出淡出
            AnimatedVisibility(
                visible = !isLandscape,
                enter = fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            initialOffsetY = { -it / 2 },
                            animationSpec = tween(350, easing = FastOutSlowInEasing)
                        ),
                exit = fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                       slideOutVertically(
                           targetOffsetY = { -it / 2 },
                           animationSpec = tween(220, easing = FastOutSlowInEasing)
                       )
            ) {
                TopAppBar(
                    modifier = Modifier.graphicsLayer {
                        val fraction = expansionFractionProvider()
                        // TopBar should always fade in smoothly, ignoring delayAll to avoid empty UI
                        val startThreshold = 0f
                        val endThreshold = 1f
                        alpha = ((fraction - startThreshold) / (endThreshold - startThreshold)).coerceIn(0f, 1f)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = LocalMaterialTheme.current.onPrimaryContainer,
                    ),
                    title = {
                        if (!isCastConnecting) {
                            AnimatedVisibility(visible = (!isRemotePlaybackActive)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        modifier = Modifier.padding(start = 18.dp),
                                        text = stringResource(R.string.setcat_now_playing),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    if (currentSong != null && (currentSong.telegramChatId != null || currentSong.contentUriString.startsWith("telegram:"))) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Rounded.Cloud,
                                            contentDescription = stringResource(R.string.presentation_batch_g_player_cd_cloud_stream),
                                            tint = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(start = 8.dp).size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        Box(
                            modifier = Modifier
                                // Ancho total = 14dp de padding + 42dp del botón
                                .width(56.dp)
                                .height(42.dp),
                            // 2. Alinea el contenido (el botón) al final (derecha) y centrado verticalmente
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            // 3. Tu botón circular original, sin cambios
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(playerOnAccentColor.copy(alpha = 0.7f))
                                    .clickable(onClick = onCollapse),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_keyboard_arrow_down_24),
                                    contentDescription = stringResource(R.string.presentation_batch_g_player_cd_collapse),
                                    tint = playerAccentColor
                                )
                            }
                        }
                    },
                    actions = {
                        Row(
                            modifier = Modifier
                                .padding(end = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val showCastLabel = isCastConnecting || (isRemotePlaybackActive && selectedRouteName != null)
                            val isBluetoothActive =
                                isBluetoothEnabled && !bluetoothName.isNullOrEmpty() && !isRemotePlaybackActive && !isCastConnecting
                            val castIconPainter = when {
                                isCastConnecting || isRemotePlaybackActive -> painterResource(R.drawable.rounded_cast_24)
                                isBluetoothActive -> painterResource(R.drawable.rounded_bluetooth_24)
                                else -> painterResource(R.drawable.rounded_mobile_speaker_24)
                            }
                            val castCornersExpanded = 50.dp
                            val castCornersCompact = 6.dp
                            val castTopStart = castCornersExpanded
                            val castTopEnd by animateDpAsState(
                                targetValue = if (showCastLabel) castCornersExpanded else castCornersCompact,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                            )
                            val castBottomStart = castCornersExpanded
                            val castBottomEnd by animateDpAsState(
                                targetValue = if (showCastLabel) castCornersExpanded else castCornersCompact,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                            )
                            val castContainerColor = playerOnAccentColor.copy(alpha = 0.7f)
                            Box(
                                modifier = Modifier
                                    .height(42.dp)
                                    .align(Alignment.CenterVertically)
                                    .animateContentSize(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessLow
                                        )
                                    )
                                    .widthIn(
                                        min = 50.dp,
                                        max = if (showCastLabel) 190.dp else 58.dp
                                    )
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = castTopStart.coerceAtLeast(0.dp),
                                            topEnd = castTopEnd.coerceAtLeast(0.dp),
                                            bottomStart = castBottomStart.coerceAtLeast(0.dp),
                                            bottomEnd = castBottomEnd.coerceAtLeast(0.dp)
                                        )
                                    )
                                    .background(castContainerColor)
                                    .clickable { onShowCastClicked() },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier
                                        .padding(start = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    Icon(
                                        painter = castIconPainter,
                                        contentDescription = when {
                                            isCastConnecting || isRemotePlaybackActive -> stringResource(R.string.presentation_batch_g_player_cd_cast)
                                            isBluetoothActive -> stringResource(R.string.presentation_batch_g_player_cd_bluetooth)
                                            else -> stringResource(R.string.presentation_batch_g_player_cd_local_playback)
                                        },
                                        tint = playerAccentColor
                                    )
                                    AnimatedVisibility(visible = showCastLabel) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Spacer(Modifier.width(8.dp))
                                            AnimatedContent(
                                                targetState = when {
                                                    isCastConnecting -> stringResource(R.string.presentation_batch_g_player_connecting)
                                                    isRemotePlaybackActive && selectedRouteName != null -> selectedRouteName ?: ""
                                                    else -> ""
                                                },
                                                transitionSpec = {
                                                    fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(120))
                                                },
                                                label = "castButtonLabel"
                                            ) { label ->
                                                Row(
                                                    modifier = Modifier.padding(end = 16.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = playerAccentColor,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    AnimatedVisibility(visible = isCastConnecting) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier
                                                                .size(14.dp),
                                                            strokeWidth = 2.dp,
                                                            color = playerAccentColor
                                                        )
                                                    }
                                                    if (isRemotePlaybackActive && !isCastConnecting) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(LocalMaterialTheme.current.onTertiaryContainer)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Queue Button
                            Box(
                                modifier = Modifier
                                    .size(height = 42.dp, width = 50.dp)
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 6.dp,
                                            topEnd = 50.dp,
                                            bottomStart = 6.dp,
                                            bottomEnd = 50.dp
                                        )
                                    )
                                    .background(playerOnAccentColor.copy(alpha = 0.7f))
                                    .clickable {
                                        showSongInfoBottomSheet = true
                                        onShowQueueClicked()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_queue_music_24),
                                    contentDescription = stringResource(R.string.presentation_batch_g_player_cd_queue),
                                    tint = playerAccentColor
                                )
                            }

                            // Song options: the full song menu for the current song.
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(playerOnAccentColor.copy(alpha = 0.7f))
                                    .clickable { onShowSongOptions(song) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_more_vert_24),
                                    contentDescription = "Song options",
                                    tint = playerAccentColor
                                )
                            }
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        // MD3: 方向变化时先 alpha=0 再淡入新布局，避免双布局同时测量导致错位
        var contentVisible by remember(isLandscape) { mutableStateOf(false) }
        LaunchedEffect(isLandscape) { contentVisible = true }
        val contentAlpha by animateFloatAsState(
            targetValue = if (contentVisible) 1f else 0f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            label = "orientationAlpha"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha }
        ) {
            if (isLandscape) {
                FullPlayerLandscapeContent(
                    paddingValues = paddingValues,
                    albumCoverSection = albumCoverSection,
                    songMetadataSection = landscapeSongMetadataSection,
                    playerProgressSection = playerProgressSection,
                    controlsSection = controlsSection
                )
            } else {
                FullPlayerPortraitContent(
                    paddingValues = paddingValues,
                    albumCoverSection = albumCoverSection,
                    songMetadataSection = portraitSongMetadataSection,
                    playerProgressSection = playerProgressSection,
                    controlsSection = controlsSection
                )
            }
        }
    }
    AnimatedVisibility(
        visible = showLyricsSheet,
        enter = slideInVertically(
            initialOffsetY = { it / 5 },
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 160)),
        exit = slideOutVertically(
            targetOffsetY = { it / 6 },
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(durationMillis = 120))
    ) {
        LyricsSheet(
            stablePlayerStateFlow = playerViewModel.stablePlayerState,
            playbackPositionFlow = playerViewModel.currentPlaybackPosition,
            lyricsSearchUiState = lyricsSearchUiState,
            resetLyricsForCurrentSong = {
                showLyricsSheet = false
                playerViewModel.resetLyricsForCurrentSong()
            },
            onSearchLyrics = { forcePick -> playerViewModel.fetchLyricsForCurrentSong(forcePick) },
            onPickResult = { playerViewModel.acceptLyricsSearchResultForCurrentSong(it) },
            onManualSearch = { title, artist -> playerViewModel.searchLyricsManually(title, artist) },
            onImportLyrics = { filePickerLauncher.launch(com.twilighty.lmusic.utils.LyricsImportSecurity.pickerMimeTypes()) },
            onDismissLyricsSearch = { playerViewModel.resetLyricsSearchState() },
            lyricsSyncOffset = lyricsSyncOffset,
            onLyricsSyncOffsetChange = { currentSong?.id?.let { songId -> playerViewModel.setLyricsSyncOffset(songId, it) } },
            lyricsTextStyle = MaterialTheme.typography.titleLarge,
            colorScheme = LocalMaterialTheme.current,
            onBackClick = { showLyricsSheet = false },
            onSaveLyricsToFile = playerViewModel::saveLyricsToFile,
            onSeekTo = { playerViewModel.seekTo(it) },
            onPlayPause = {
                playerViewModel.playPause()
            },
            onNext = onNext,
            onPrev = onPrevious,
            immersiveLyricsEnabled = immersiveLyricsEnabled,
            immersiveLyricsTimeout = immersiveLyricsTimeout,
            isImmersiveTemporarilyDisabled = isImmersiveTemporarilyDisabled,
            onSetImmersiveTemporarilyDisabled = { playerViewModel.setImmersiveTemporarilyDisabled(it) },
            isShuffleEnabled = isShuffleEnabled,
            repeatMode = repeatMode,
            isFavoriteProvider = isFavoriteProvider,
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onFavoriteToggle = onFavoriteToggle
        )
    }

    if (showSleepTimerSheet) {
        MaterialTheme(
            colorScheme = LocalMaterialTheme.current,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            PlayerSleepTimerSheet(
                playerViewModel = playerViewModel,
                onDismiss = { showSleepTimerSheet = false }
            )
        }
    }

    val artistPickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    if (showArtistPicker && currentSongArtists.isNotEmpty()) {
        PlayerArtistPickerBottomSheet(
            song = song,
            artists = currentSongArtists,
            sheetState = artistPickerSheetState,
            onDismiss = { showArtistPicker = false },
            onArtistClick = { artist ->
                playerViewModel.triggerArtistNavigationFromPlayer(artist.id)
                showArtistPicker = false
            }
        )
    }
}


@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun FullPlayerAlbumCoverSection(
    song: Song,
    currentPlaybackQueue: ImmutableList<Song>,
    currentMediaItemIndex: Int,
    carouselStyle: String,
    loadingTweaks: FullPlayerLoadingTweaks,
    precomposeContent: Boolean,
    isSheetDragGestureActiveProvider: () -> Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetStateProvider: () -> PlayerSheetState,
    isPlayingProvider: () -> Boolean,
    playWhenReadyProvider: () -> Boolean,
    placeholderColor: Color,
    placeholderOnColor: Color,
    albumArtQuality: AlbumArtQuality,
    requestedScrollIndex: Int?,
    onSongSelected: (Song) -> Unit,
    onAlbumClick: (Song) -> Unit,
    isFavoriteProvider: () -> Boolean,
    onFavoriteToggle: () -> Unit,
    modifier: Modifier = Modifier,
    songChangeDirection: Int = 0,
    onSwipe: (direction: Int) -> Boolean = { false }
) {
    val shouldDelay = loadingTweaks.delayAll || loadingTweaks.delayAlbumCarousel
    val shouldApplyPausedScale = !isPlayingProvider() && !playWhenReadyProvider()

    // Living artwork: breathes in time with the song's tempo while playing and expanded.
    val livingArtworkViewModel: LivingArtworkViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val livingArtworkEnabled by livingArtworkViewModel.enabled.collectAsStateWithLifecycle()
    val livingArtworkTempo by livingArtworkViewModel.tempoBpm.collectAsStateWithLifecycle()
    LaunchedEffect(song.id, livingArtworkEnabled) {
        if (livingArtworkEnabled) livingArtworkViewModel.loadTempo(song.id)
    }
    // Derived, so the sheet state flipping or a drag starting only recomposes this section when the
    // answer changes (never while living artwork is off).
    val livingArtworkActive by remember(
        livingArtworkEnabled,
        currentSheetStateProvider,
        isSheetDragGestureActiveProvider,
        isPlayingProvider,
        playWhenReadyProvider
    ) {
        derivedStateOf {
            livingArtworkEnabled &&
                currentSheetStateProvider() == PlayerSheetState.EXPANDED &&
                !isSheetDragGestureActiveProvider() &&
                (isPlayingProvider() || playWhenReadyProvider())
        }
    }
    val livingArtwork = rememberLivingArtworkState(
        active = livingArtworkActive,
        tempoBpm = livingArtworkTempo
    )

    // Double-tap the cover to like (Settings › Behavior › Gestures can turn it off).
    val gestureSettings: com.twilighty.lmusic.presentation.gestures.GestureSettingsViewModel =
        androidx.hilt.navigation.compose.hiltViewModel()
    val doubleTapToLike by gestureSettings.doubleTapToLike.collectAsStateWithLifecycle()
    val haptics = LocalLMusicHaptics.current
    val heartPop = rememberHeartPopState()
    val onCoverDoubleTap: (Song) -> Unit = {
        val nowLiked = !isFavoriteProvider()
        if (nowLiked) haptics.heartbeat() else haptics.like(false)
        heartPop.pop(liked = nowLiked)
        onFavoriteToggle()
    }
    val albumArtScale by animateFloatAsState(
        targetValue = if (shouldApplyPausedScale) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "AlbumArtScale"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        // Artwork: about 72-75% of a phone's width, never more than 300dp, and never taller
        // than the space available (landscape).
        val heightCap = if (constraints.hasBoundedHeight) maxHeight - 16.dp else MAX_ART_SIZE
        val artSize = minOf(maxWidth * 0.82f, MAX_ART_SIZE, heightCap).coerceAtLeast(120.dp)
        val carouselHeight = when (carouselStyle) {
            CarouselStyle.ZOOM_BLUR, CarouselStyle.NO_PEEK -> artSize
            CarouselStyle.ONE_PEEK -> minOf(maxWidth * 0.8f, artSize)
            CarouselStyle.TWO_PEEK -> minOf(maxWidth * 0.6f, artSize)
            else -> minOf(maxWidth * 0.8f, artSize)
        }
        // A no-peek carousel shows one square page, so it is as wide as it is tall and centred.
        // Zoom and blur shows one cover too.
        val carouselWidthModifier = if (
            carouselStyle == CarouselStyle.NO_PEEK ||
            carouselStyle == CarouselStyle.ZOOM_BLUR ||
            currentPlaybackQueue.size <= 1
        ) {
            Modifier.width(carouselHeight)
        } else {
            Modifier.fillMaxWidth()
        }

        DelayedContent(
            shouldDelay = shouldDelay,
            showPlaceholders = loadingTweaks.showPlaceholders,
            applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
            switchOnDragRelease = loadingTweaks.switchOnDragRelease,
            isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
            sharedBoundsModifier = Modifier.fillMaxWidth().height(carouselHeight),
            expansionFractionProvider = expansionFractionProvider,
            isExpandedProvider = { currentSheetStateProvider() == PlayerSheetState.EXPANDED },
            precomposeContent = precomposeContent,
            precomposeOrder = SECTION_ORDER_ALBUM,
            normalStartThreshold = 0.08f,
            delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
            delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
            placeholder = {
                if (loadingTweaks.transparentPlaceholders) {
                    Box(
                        Modifier
                            .height(carouselHeight)
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = albumArtScale
                                scaleY = albumArtScale
                            }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        AlbumPlaceholder(
                            height = carouselHeight,
                            color = placeholderColor,
                            onColor = placeholderOnColor,
                            modifier = carouselWidthModifier.graphicsLayer {
                                scaleX = albumArtScale
                                scaleY = albumArtScale
                            },
                            artworkModel = song.albumArtUriString
                        )
                    }
                }
            }
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (carouselStyle == CarouselStyle.ZOOM_BLUR) {
                val artTargetSize = remember(albumArtQuality) {
                    if (albumArtQuality.maxSize == 0) SafeOriginalAlbumArtSize
                    else CoilSize(albumArtQuality.maxSize, albumArtQuality.maxSize)
                }
                val neighbourCoverUris = remember(currentPlaybackQueue, currentMediaItemIndex) {
                    val size = currentPlaybackQueue.size
                    if (size <= 1 || currentMediaItemIndex !in 0 until size) {
                        emptyList()
                    } else {
                        listOf(
                            currentPlaybackQueue[(currentMediaItemIndex + 1) % size].albumArtUriString,
                            currentPlaybackQueue[(currentMediaItemIndex - 1 + size) % size].albumArtUriString
                        )
                    }
                }
                ZoomBlurArtwork(
                    song = song,
                    songChangeDirection = songChangeDirection,
                    targetSize = artTargetSize,
                    swipeEnabled = currentPlaybackQueue.size > 1,
                    onSwipe = onSwipe,
                    onAlbumClick = onAlbumClick,
                    onAlbumDoubleTap = if (doubleTapToLike) onCoverDoubleTap else null,
                    visibleProvider = {
                        currentSheetStateProvider() == PlayerSheetState.EXPANDED &&
                            expansionFractionProvider() >= 0.5f
                    },
                    prefetchActiveProvider = { expansionFractionProvider() > 0.08f },
                    prefetchUris = neighbourCoverUris,
                    modifier = Modifier
                        .then(carouselWidthModifier)
                        .height(carouselHeight)
                        .graphicsLayer {
                            livingArtwork.apply(this, albumArtScale)
                        }
                )
            } else {
            AlbumCarouselSection(
                currentSong = song,
                queue = currentPlaybackQueue,
                expansionFraction = 1f,
                currentMediaItemIndex = currentMediaItemIndex,
                requestedScrollIndex = requestedScrollIndex,
                onSongSelected = { newSong ->
                    if (newSong.id != song.id) {
                        onSongSelected(newSong)
                    }
                },
                onAlbumClick = onAlbumClick,
                onAlbumDoubleTap = if (doubleTapToLike) onCoverDoubleTap else null,
                carouselStyle = carouselStyle,
                modifier = Modifier
                    .then(carouselWidthModifier)
                    .height(carouselHeight)
                    .graphicsLayer {
                        livingArtwork.apply(this, albumArtScale)
                    },
                albumArtQuality = albumArtQuality,
                // Blur-dissolve to the new cover only while the full player is really on screen.
                dissolveVisibleProvider = {
                    currentSheetStateProvider() == PlayerSheetState.EXPANDED &&
                        expansionFractionProvider() >= 0.5f
                },
                // The cover of the current song is decoded ahead of time with the section; its
                // neighbours only once the player is really opening.
                prefetchNeighborsProvider = { expansionFractionProvider() > 0.08f }
            )
            }
            HeartPopOverlay(
                state = heartPop,
                modifier = Modifier.align(Alignment.Center)
            )
            }
        }
    }
}

@Composable
private fun FullPlayerControlsSection(
    loadingTweaks: FullPlayerLoadingTweaks,
    precomposeContent: Boolean,
    isSheetDragGestureActiveProvider: () -> Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetStateProvider: () -> PlayerSheetState,
    placeholderColor: Color,
    placeholderOnColor: Color,
    isPlayingProvider: () -> Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    transportPlayPauseColors: TransportButtonColors,
    transportSkipColors: TransportButtonColors,
    isShuffleEnabledProvider: () -> Boolean,
    shuffleTransitionInProgress: Boolean,
    repeatModeProvider: () -> Int,
    isFavoriteProvider: () -> Boolean,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    sleepTimerSlot: @Composable (Modifier) -> Unit
) {
    val shouldDelay = loadingTweaks.delayAll || loadingTweaks.delayControls

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks.showPlaceholders,
        applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
        switchOnDragRelease = loadingTweaks.switchOnDragRelease,
        isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
        sharedBoundsModifier = Modifier.fillMaxWidth().height(CONTROLS_SECTION_HEIGHT),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedProvider = { currentSheetStateProvider() == PlayerSheetState.EXPANDED },
        precomposeContent = precomposeContent,
        precomposeOrder = SECTION_ORDER_CONTROLS,
        normalStartThreshold = 0.42f,
        delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
        delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
        placeholder = {
            if (loadingTweaks.transparentPlaceholders) {
                Box(Modifier.fillMaxWidth().height(CONTROLS_SECTION_HEIGHT))
            } else {
                ControlsPlaceholder(placeholderColor, placeholderOnColor)
            }
        }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Compact transport: 48dp prev / next, 64dp play-pause.
            CompactPlaybackControls(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                isPlayingProvider = isPlayingProvider,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                playSize = 64.dp,
                skipSize = 48.dp,
                colorPlayPause = transportPlayPauseColors.container,
                tintPlayPauseIcon = transportPlayPauseColors.content,
                colorSkip = transportSkipColors.container,
                tintSkipIcon = transportSkipColors.content
            )

            Spacer(modifier = Modifier.height(14.dp))

            BottomToggleRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TOGGLE_ROW_HEIGHT)
                    .padding(horizontal = 26.dp, vertical = 0.dp),
                sleepTimerSlot = sleepTimerSlot,
                isShuffleEnabled = isShuffleEnabledProvider(),
                isShuffleTransitionInProgress = shuffleTransitionInProgress,
                repeatMode = repeatModeProvider(),
                isFavoriteProvider = isFavoriteProvider,
                onShuffleToggle = onShuffleToggle,
                onRepeatToggle = onRepeatToggle,
                onFavoriteToggle = onFavoriteToggle
            )
        }
    }
}

@Composable
private fun FullPlayerProgressSection(
    song: Song,
    playbackMetadataMediaId: String?,
    playbackMetadataMimeType: String?,
    playbackMetadataBitrate: Int?,
    playbackMetadataSampleRate: Int?,
    currentPositionProvider: () -> Long,
    totalDurationValue: Long,
    showPlayerFileInfo: Boolean,
    onSeek: (Long) -> Unit,
    expansionFractionProvider: () -> Float,
    isPlayingProvider: () -> Boolean,
    currentSheetStateProvider: () -> PlayerSheetState,
    progressActiveColor: Color,
    playerOnBaseColor: Color,
    allowRealtimeUpdatesProvider: () -> Boolean,
    isSheetDragGestureActiveProvider: () -> Boolean,
    loadingTweaks: FullPlayerLoadingTweaks,
    precomposeContent: Boolean
) {
    val isMetadataForCurrentSong = playbackMetadataMediaId == song.id
    val audioMimeType = if (isMetadataForCurrentSong) {
        playbackMetadataMimeType ?: song.mimeType
    } else {
        song.mimeType
    }
    val audioBitrate = if (isMetadataForCurrentSong) {
        playbackMetadataBitrate ?: song.bitrate
    } else {
        song.bitrate
    }
    val audioSampleRate = if (isMetadataForCurrentSong) {
        playbackMetadataSampleRate ?: song.sampleRate
    } else {
        song.sampleRate
    }

    PlayerProgressBarSection(
        songId = song.id,
        currentPositionProvider = currentPositionProvider,
        totalDurationValue = totalDurationValue,
        songDurationHintMs = song.duration,
        audioMimeType = audioMimeType,
        audioBitrate = audioBitrate,
        audioSampleRate = audioSampleRate,
        showAudioFileInfo = showPlayerFileInfo,
        onSeek = onSeek,
        expansionFractionProvider = expansionFractionProvider,
        isPlayingProvider = isPlayingProvider,
        currentSheetStateProvider = currentSheetStateProvider,
        activeTrackColor = progressActiveColor,
        inactiveTrackColor = playerOnBaseColor.copy(alpha = 0.2f),
        thumbColor = progressActiveColor,
        timeTextColor = playerOnBaseColor,
        allowRealtimeUpdatesProvider = allowRealtimeUpdatesProvider,
        isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
        loadingTweaks = loadingTweaks,
        precomposeContent = precomposeContent
    )
}

private fun resolveQueueIndex(
    queue: ImmutableList<Song>,
    songId: String,
    currentMediaItemIndex: Int
): Int? {
    if (currentMediaItemIndex in queue.indices && queue[currentMediaItemIndex].id == songId) {
        return currentMediaItemIndex
    }
    return queue.indexOfFirst { it.id == songId }.takeIf { it >= 0 }
}

private fun predictSkipNextCarouselIndex(
    currentIndex: Int?,
    queue: ImmutableList<Song>,
    repeatMode: Int,
    isRemotePlaybackActive: Boolean
): Int? {
    if (isRemotePlaybackActive || queue.size <= 1) return null
    val safeCurrentIndex = currentIndex?.takeIf { it in queue.indices } ?: return null

    return when {
        safeCurrentIndex < queue.lastIndex -> safeCurrentIndex + 1
        repeatMode == Player.REPEAT_MODE_ALL -> 0
        else -> null
    }
}

private fun predictSkipPreviousCarouselIndex(
    currentIndex: Int?,
    queue: ImmutableList<Song>,
    currentPositionMs: Long,
    repeatMode: Int,
    isRemotePlaybackActive: Boolean
): Int? {
    if (isRemotePlaybackActive || queue.size <= 1) return null
    if (currentPositionMs > PREVIOUS_TRACK_RESTART_THRESHOLD_MS) return null
    val safeCurrentIndex = currentIndex?.takeIf { it in queue.indices } ?: return null

    return when {
        safeCurrentIndex > 0 -> safeCurrentIndex - 1
        repeatMode == Player.REPEAT_MODE_ALL -> queue.lastIndex
        else -> null
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FullPlayerSongMetadataSection(
    song: Song,
    currentSongArtists: List<Artist>,
    loadingTweaks: FullPlayerLoadingTweaks,
    precomposeContent: Boolean,
    isSheetDragGestureActiveProvider: () -> Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetStateProvider: () -> PlayerSheetState,
    placeholderColor: Color,
    placeholderOnColor: Color,
    isLandscape: Boolean,
    onLyricsClick: () -> Unit,
    playerOnBaseColor: Color,
    playerViewModel: PlayerViewModel,
    gradientEdgeColor: Color,
    chipColor: Color,
    chipContentColor: Color,
    onQueueClick: () -> Unit,
    onArtistClick: () -> Unit
) {
    val shouldDelay = loadingTweaks.delayAll || loadingTweaks.delaySongMetadata

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks.showPlaceholders,
        applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
        switchOnDragRelease = loadingTweaks.switchOnDragRelease,
        isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
        sharedBoundsModifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedProvider = { currentSheetStateProvider() == PlayerSheetState.EXPANDED },
        precomposeContent = precomposeContent,
        precomposeOrder = SECTION_ORDER_METADATA,
        normalStartThreshold = 0.20f,
        delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
        delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
        placeholder = {
            if (loadingTweaks.transparentPlaceholders) {
                Box(Modifier.fillMaxWidth().height(70.dp))
            } else {
                MetadataPlaceholder(
                    expansionFractionProvider = expansionFractionProvider,
                    color = placeholderColor,
                    onColor = placeholderOnColor,
                    showQueueButtons = isLandscape
                )
            }
        }
    ) {
        SongMetadataDisplaySection(
            modifier = Modifier
                .padding(start = 0.dp),
            onClickLyrics = onLyricsClick,
            song = song,
            currentSongArtists = currentSongArtists,
            expansionFractionProvider = expansionFractionProvider,
            textColor = playerOnBaseColor,
            artistTextColor = playerOnBaseColor.copy(alpha = 0.7f),
            playerViewModel = playerViewModel,
            gradientEdgeColor = gradientEdgeColor,
            chipColor = chipColor,
            chipContentColor = chipContentColor,
            showQueueButton = isLandscape,
            onClickQueue = onQueueClick,
            onClickArtist = onArtistClick
        )
    }
}

@Composable
private fun FullPlayerPortraitContent(
    paddingValues: PaddingValues,
    albumCoverSection: @Composable (Modifier) -> Unit,
    songMetadataSection: @Composable () -> Unit,
    playerProgressSection: @Composable () -> Unit,
    controlsSection: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(
                horizontal = 24.dp,
                vertical = 0.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceAround
    ) {
        albumCoverSection(Modifier)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(Modifier.align(Alignment.Start)) {
                songMetadataSection()
            }
            playerProgressSection()
        }

        controlsSection()
    }
}

@Composable
private fun FullPlayerLandscapeContent(
    paddingValues: PaddingValues,
    albumCoverSection: @Composable (Modifier) -> Unit,
    songMetadataSection: @Composable () -> Unit,
    playerProgressSection: @Composable () -> Unit,
    controlsSection: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(
                horizontal = 24.dp,
                vertical = 0.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        albumCoverSection(
            Modifier
                .fillMaxHeight()
                .weight(1f)
        )
        Spacer(Modifier.width(9.dp))
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(1f)
                .padding(
                    horizontal = 0.dp,
                    vertical = 0.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            songMetadataSection()
            playerProgressSection()
            controlsSection()
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SongMetadataDisplaySection(
    song: Song?,
    currentSongArtists: List<Artist>,
    expansionFractionProvider: () -> Float,
    textColor: Color,
    artistTextColor: Color,
    gradientEdgeColor: Color,
    playerViewModel: PlayerViewModel,
    chipColor: Color,
    chipContentColor: Color,
    onClickLyrics: () -> Unit,
    showQueueButton: Boolean,
    onClickQueue: () -> Unit,
    onClickArtist: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        song?.let { currentSong ->
            PlayerSongInfo(
                title = currentSong.title,
                artist = currentSong.displayArtist,
                artistId = currentSong.artistId,
                artists = currentSongArtists,
                expansionFractionProvider = expansionFractionProvider,
                textColor = textColor,
                artistTextColor = artistTextColor,
                gradientEdgeColor = gradientEdgeColor,
                playerViewModel = playerViewModel,
                onClickArtist = onClickArtist,
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically)
            )
        }
        
        val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
        val isBuffering = stablePlayerState.isBuffering


        AnimatedVisibility(
            visible = isBuffering,
            enter = scaleIn(
                initialScale = 0.85f,
                animationSpec = tween(
                    durationMillis = 400,
                    delayMillis = 80,
                    easing = FastOutSlowInEasing
                )
            ) + fadeIn(
                animationSpec = tween(
                    durationMillis = 300,
                    delayMillis = 80
                )
            ),
            exit = scaleOut(
                targetScale = 0.85f,
                animationSpec = tween(
                    durationMillis = 300,
                    easing = FastOutSlowInEasing
                )
            ) + fadeOut(
                animationSpec = tween(
                    durationMillis = 200
                )
            )
        ) {
            Surface(
                shape = CircleShape,
                color = chipColor,
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier.padding(10.dp), 
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator(
                        modifier = Modifier.size(28.dp),
                        color = chipContentColor
                    )
                }
            }
        }

        // YouTube and JioSaavn songs only: save a tagged copy under Music/LMusic.
        song?.let { currentSong ->
            com.twilighty.lmusic.presentation.ytmusic.YouTubeMusicDownloadButton(
                song = currentSong,
                containerColor = chipColor,
                contentColor = chipContentColor,
            )
            com.twilighty.lmusic.presentation.jiosaavn.JioSaavnDownloadButton(
                song = currentSong,
                containerColor = chipColor,
                contentColor = chipContentColor,
            )
        }

        if (showQueueButton) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 50.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 50.dp,
                                topEnd = 6.dp,
                                bottomStart = 50.dp,
                                bottomEnd = 6.dp
                            )
                        )
                        .background(chipColor)
                        .clickable { onClickLyrics() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_lyrics_24),
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_lyrics),
                        tint = chipContentColor
                    )
                }
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 50.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 6.dp,
                                topEnd = 50.dp,
                                bottomStart = 6.dp,
                                bottomEnd = 50.dp
                            )
                        )
                        .background(chipColor)
                        .clickable { onClickQueue() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_queue_music_24),
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_queue),
                        tint = chipContentColor
                    )
                }
            }
        } else {
            // Portrait Mode: Just the Lyrics button (Queue is in TopBar)
            FilledIconButton(
                modifier = Modifier
                    .size(width = 48.dp, height = 48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = chipColor,
                    contentColor = chipContentColor
                ),
                onClick = onClickLyrics,
            ) {
                Icon(
                    painter = painterResource(R.drawable.rounded_lyrics_24),
                    contentDescription = stringResource(R.string.presentation_batch_g_player_cd_lyrics)
                )
            }
        }
    }
}

private fun formatAudioMetaLabel(mimeType: String?, bitrate: Int?, sampleRate: Int?): String? {
    val formatLabel = mimeTypeToFormat(mimeType)
        .takeIf { it != "-" }
        ?.uppercase(Locale.getDefault())

    val parts = buildList {
        sampleRate?.takeIf { it > 0 }?.let { add(String.format(Locale.US, "%.1f kHz", it / 1000.0)) }
        bitrate?.takeIf { it > 0 }?.let { bitrateValue ->
            val kbpsLabel = "${bitrateValue / 1000} kbps"
            if (formatLabel != null) {
                add("$kbpsLabel \u2022 $formatLabel")
            } else {
                add(kbpsLabel)
            }
        } ?: formatLabel?.let { add(it) }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" \u2022 ")
}

@Composable
private fun PlayerProgressBarSection(
    songId: String,
    currentPositionProvider: () -> Long,
    totalDurationValue: Long,
    songDurationHintMs: Long,
    audioMimeType: String?,
    audioBitrate: Int?,
    audioSampleRate: Int?,
    showAudioFileInfo: Boolean,
    onSeek: (Long) -> Unit,
    expansionFractionProvider: () -> Float,
    isPlayingProvider: () -> Boolean,
    currentSheetStateProvider: () -> PlayerSheetState,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color,
    timeTextColor: Color,
    allowRealtimeUpdatesProvider: () -> Boolean = { true },
    isSheetDragGestureActiveProvider: () -> Boolean = { false },
    loadingTweaks: FullPlayerLoadingTweaks? = null,
    precomposeContent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val progressSectionHorizontalInset = 0.dp
    // These three flip while the sheet moves (at 1 %, 98.5 % and 99.5 % expanded). They are kept as
    // State and read by the leaves that need them (sampling effect, slider, time labels), so the
    // flips no longer recompose this whole section in the middle of the animation.
    val isVisibleState = remember(expansionFractionProvider) {
        derivedStateOf { expansionFractionProvider() > 0.01f }
    }
    val isExpandedState = remember(currentSheetStateProvider, expansionFractionProvider) {
        derivedStateOf {
            currentSheetStateProvider() == PlayerSheetState.EXPANDED && expansionFractionProvider() >= 0.995f
        }
    }
    val shouldRunRealtimeUpdatesState = remember(allowRealtimeUpdatesProvider, isVisibleState) {
        derivedStateOf { allowRealtimeUpdatesProvider() && isVisibleState.value }
    }

    val reportedDuration = totalDurationValue.coerceAtLeast(0L)
    val hintDuration = songDurationHintMs.coerceAtLeast(0L)
    val displayDurationValue = when {
        reportedDuration <= 0L && hintDuration <= 0L -> 0L
        reportedDuration <= 0L -> hintDuration
        hintDuration <= 0L -> reportedDuration
        kotlin.math.abs(reportedDuration - hintDuration) <= 1500L -> reportedDuration
        else -> minOf(reportedDuration, hintDuration)
    }
    val audioMetaLabel = remember(showAudioFileInfo, audioMimeType, audioBitrate, audioSampleRate) {
        if (showAudioFileInfo) {
            formatAudioMetaLabel(
                mimeType = audioMimeType,
                bitrate = audioBitrate,
                sampleRate = audioSampleRate
            )
        } else {
            null
        }
    }
    var displayAudioMetaLabel by remember(songId) { mutableStateOf<String?>(null) }
    LaunchedEffect(songId, audioMetaLabel, showAudioFileInfo) {
        if (!showAudioFileInfo) {
            displayAudioMetaLabel = null
        } else if (!audioMetaLabel.isNullOrBlank()) {
            displayAudioMetaLabel = audioMetaLabel
        } else {
            kotlinx.coroutines.delay(500)
            displayAudioMetaLabel = null
        }
    }
    val durationForCalc = displayDurationValue.coerceAtLeast(1L)
    
    // Pass isVisible to rememberSmoothProgress
    val (smoothProgressState, _) = rememberSmoothProgress(
        isPlayingProvider = isPlayingProvider,
        currentPositionProvider = currentPositionProvider,
        totalDuration = displayDurationValue,
        sampleWhilePlayingMsProvider = { if (isExpandedState.value) 180L else 320L },
        sampleWhilePausedMs = 800L,
        isVisibleProvider = { shouldRunRealtimeUpdatesState.value }
    )

    var sliderDragValue by remember { mutableStateOf<Float?>(null) }
    // Optimistic Seek: Holds the target position immediately after seek to prevent snap-back
    var optimisticPosition by remember { mutableStateOf<Long?>(null) }

    // Reset seek state on song change to avoid stale position from previous song
    LaunchedEffect(songId) {
        sliderDragValue = null
        optimisticPosition = null
    }

    // Clear optimistic position ONLY when the SMOOTH (visual) progress catches up
    // using raw position causes a jump because smooth progress might lag behind raw.
    LaunchedEffect(optimisticPosition) {
        val target = optimisticPosition
        if (target != null) {
            val start = System.currentTimeMillis()
            
            while (optimisticPosition != null) {
                // Check if the current VISUAL progress (smoothState) corresponds to the target
                // We use the derived state value which falls back to smoothProgressState
                val currentVisual = smoothProgressState.value
                val currentVisualMs = (currentVisual * durationForCalc).toLong()
                
                // If visual is close enough (within 500ms visual distance)
                if (kotlin.math.abs(currentVisualMs - target) < 500 || (System.currentTimeMillis() - start) > 2000) {
                     optimisticPosition = null
                }
                kotlinx.coroutines.delay(50)
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val shouldAnimateWavyProgressState = remember(shouldRunRealtimeUpdatesState, isPlayingProvider) {
        derivedStateOf { shouldRunRealtimeUpdatesState.value && isPlayingProvider() }
    }

    // Always drive the thumb from smoothed progress to avoid visual jumps from 500ms raw ticks.
    val animatedProgressState = remember(
        sliderDragValue,
        optimisticPosition,
        smoothProgressState,
        durationForCalc
    ) {
        derivedStateOf {
             if (sliderDragValue != null) {
                 sliderDragValue!!
             } else if (optimisticPosition != null) {
                 (optimisticPosition!!.toFloat() / durationForCalc.toFloat()).coerceIn(0f, 1f)
             } else {
                 smoothProgressState.value
             }
        }
    }

    // No LaunchedEffect/snapshotFlow needed anymore. 
    // smoothProgressState is already 60fps animated.

    val effectivePositionState = remember(durationForCalc, animatedProgressState, displayDurationValue) {
        derivedStateOf {
             val progress = animatedProgressState.value
             (progress * durationForCalc).roundToLong().coerceIn(0L, displayDurationValue)
        }
    }

    val shouldDelay = loadingTweaks?.let { it.delayAll || it.delayProgressBar } ?: false

    val placeholderColor = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.25f)
    val placeholderOnColor = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.2f)

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks?.showPlaceholders ?: false,
        applyPlaceholderDelayOnClose = loadingTweaks?.applyPlaceholdersOnClose ?: true,
        switchOnDragRelease = loadingTweaks?.switchOnDragRelease ?: false,
        isSheetDragGestureActiveProvider = isSheetDragGestureActiveProvider,
        sharedBoundsModifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedProvider = { currentSheetStateProvider() == PlayerSheetState.EXPANDED },
        precomposeContent = precomposeContent,
        precomposeOrder = SECTION_ORDER_PROGRESS,
        normalStartThreshold = 0.08f,
        delayAppearThreshold = (loadingTweaks?.contentAppearThresholdPercent ?: 0) / 100f,
        delayCloseThreshold = 1f - ((loadingTweaks?.contentCloseThresholdPercent ?: 0) / 100f),
        placeholder = {
             if (loadingTweaks?.transparentPlaceholders == true) {
                 Box(Modifier.fillMaxWidth().heightIn(min = 70.dp))
             } else {
                 ProgressPlaceholder(
                     color = placeholderColor,
                     onColor = placeholderOnColor,
                     showAudioMetaChip = showAudioFileInfo && !displayAudioMetaLabel.isNullOrBlank()
                 )
             }
        }
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 70.dp)
        ) {
            // Isolated Slider Component
            // Wrapped in a Box with detectVerticalDragGestures to prevent the outer
            // playerSheetVerticalDragGesture from intercepting slider touches. If the
            // user's drag has a vertical component, the inner handler absorbs it (consuming
            // the events) so the sheet-collapse gesture never activates in this area.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(onVerticalDrag = { _, _ -> })
                    }
            ) {
                EfficientSlider(
                    valueState = animatedProgressState,
                    onValueChange = { sliderDragValue = it },
                    onValueChangeFinished = {
                        sliderDragValue?.let { finalValue ->
                            val targetMs = (finalValue * durationForCalc).roundToLong()
                            optimisticPosition = targetMs
                            onSeek(targetMs)
                        }
                        sliderDragValue = null
                    },
                    thumbColor = thumbColor,
                    activeTrackColor = activeTrackColor,
                    inactiveTrackColor = inactiveTrackColor,
                    interactionSource = interactionSource,
                    isPlayingState = shouldAnimateWavyProgressState,
                    trackEdgePadding = progressSectionHorizontalInset,
                    durationMs = durationForCalc
                )
            }

            // Isolated Time Labels
            EfficientTimeLabels(
                positionState = effectivePositionState,
                duration = displayDurationValue,
                isVisibleState = isVisibleState,
                textColor = timeTextColor,
                audioMetaLabel = displayAudioMetaLabel,
                horizontalTrackInset = progressSectionHorizontalInset
            )
        }
    }
}

@Composable
private fun EfficientSlider(
    valueState: androidx.compose.runtime.State<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    thumbColor: Color,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    interactionSource: MutableInteractionSource,
    isPlayingState: androidx.compose.runtime.State<Boolean>,
    trackEdgePadding: Dp,
    durationMs: Long
) {
    val haptics = LocalLMusicHaptics.current
    val currentOnValueChange = rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished = rememberUpdatedState(onValueChangeFinished)
    val currentDuration = rememberUpdatedState(durationMs)
    // [0] = last 10-second bucket, [1] = scrubbing (0/1), [2] = edge state (-1 start, 1 end, 0 none)
    val scrubState = remember { intArrayOf(-1, 0, 0) }
    val onValueChangeWithHaptics = remember(haptics) {
        { newValue: Float ->
            val clamped = newValue.coerceIn(0f, 1f)
            if (scrubState[1] == 0) {
                scrubState[1] = 1
                haptics.scrubStart()
            }
            val bucket = ((clamped * currentDuration.value) / SEEK_TICK_INTERVAL_MS).toInt()
            val edge = when {
                clamped <= 0.001f -> -1
                clamped >= 0.999f -> 1
                else -> 0
            }
            if (edge != 0 && edge != scrubState[2]) {
                haptics.seekEdge()
            } else if (scrubState[0] != -1 && bucket != scrubState[0] && edge == 0) {
                haptics.seekTick()
            }
            scrubState[0] = bucket
            scrubState[2] = edge
            currentOnValueChange.value(newValue)
        }
    }
    val onValueChangeFinishedWithHaptics = remember(haptics) {
        {
            if (scrubState[1] == 1) haptics.scrubEnd()
            scrubState[0] = -1
            scrubState[1] = 0
            scrubState[2] = 0
            currentOnValueChangeFinished.value()
        }
    }

    WavySliderExpressive(
        value = valueState.value,
        onValueChange = onValueChangeWithHaptics,
        onValueChangeFinished = onValueChangeFinishedWithHaptics,
        interactionSource = interactionSource,
        activeTrackColor = activeTrackColor,
        inactiveTrackColor = inactiveTrackColor,
        thumbColor = thumbColor,
        isPlaying = isPlayingState.value,
        trackEdgePadding = trackEdgePadding,
        semanticsLabel = "Playback position",
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 0.dp)
    )
}

@Composable
private fun EfficientTimeLabels(
    positionState: androidx.compose.runtime.State<Long>,
    duration: Long,
    isVisibleState: androidx.compose.runtime.State<Boolean>,
    textColor: Color,
    audioMetaLabel: String?,
    horizontalTrackInset: Dp
) {
    val coarsePositionMsState = remember(isVisibleState, positionState) {
        derivedStateOf {
            if (!isVisibleState.value) 0L
            else (positionState.value.coerceAtLeast(0L) / 1000L) * 1000L
        }
    }
    val posStr by remember(isVisibleState, coarsePositionMsState) {
        derivedStateOf {
            if (isVisibleState.value) formatDuration(coarsePositionMsState.value) else "--:--"
        }
    }
    val durStr by remember(isVisibleState, duration) {
        derivedStateOf {
            if (isVisibleState.value) formatDuration(duration.coerceAtLeast(0L)) else "--:--"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalTrackInset)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                posStr,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
            Text(
                durStr,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        }

        if (!audioMetaLabel.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 58.dp),
                shape = RoundedCornerShape(999.dp),
                color = textColor.copy(alpha = 0.14f),
                contentColor = textColor.copy(alpha = 0.96f)
            ) {
                Text(
                    text = audioMetaLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/**
 * One full player section behind its placeholder.
 *
 * The gate ([nextThresholdGateOpen], or the drag-release rule) decides when the real [content] is
 * **shown**. Whether it is **composed** is a separate matter (see FullPlayerSectionGate.kt): with
 * [precomposeContent] it is composed once while the sheet rests collapsed and then kept, hidden and
 * out of reach of touches, so opening the gate during the expand animation only starts a fade.
 *
 * The sheet state, the drag flag and the expansion are all read through providers inside effects or
 * the layout/draw phases: none of them recomposes the section's content.
 */
@Composable
private fun DelayedContent(
    shouldDelay: Boolean,
    showPlaceholders: Boolean,
    applyPlaceholderDelayOnClose: Boolean,
    switchOnDragRelease: Boolean,
    isSheetDragGestureActiveProvider: () -> Boolean,
    sharedBoundsModifier: Modifier = Modifier,
    expansionFractionProvider: () -> Float,
    isExpandedProvider: () -> Boolean = { false },
    precomposeContent: Boolean = false,
    precomposeOrder: Int = 0,
    normalStartThreshold: Float,
    delayAppearThreshold: Float,
    delayCloseThreshold: Float,
    placeholder: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val appearThreshold = delayAppearThreshold.coerceIn(0f, 1f)
    val closeThreshold = delayCloseThreshold.coerceIn(0f, 1f)
    var isDelayGateOpen by remember(shouldDelay) { mutableStateOf(!shouldDelay) }
    var isContentPrecomposed by remember { mutableStateOf(false) }
    // The providers are not effect keys: a caller handing in a new lambda must not restart the gate.
    val latestIsSheetDragGestureActiveProvider by rememberUpdatedState(isSheetDragGestureActiveProvider)
    val latestIsExpandedProvider by rememberUpdatedState(isExpandedProvider)
    val latestExpansionFractionProvider by rememberUpdatedState(expansionFractionProvider)

    LaunchedEffect(
        shouldDelay,
        appearThreshold,
        closeThreshold,
        applyPlaceholderDelayOnClose,
        switchOnDragRelease
    ) {
        if (!shouldDelay) {
            isDelayGateOpen = true
            return@LaunchedEffect
        }

        if (switchOnDragRelease) {
            // collectLatest: a drag starting or the sheet state flipping abandons a pending close.
            snapshotFlow { latestIsSheetDragGestureActiveProvider() to latestIsExpandedProvider() }
                .collectLatest { (isSheetDragGestureActive, isExpanded) ->
                    if (isSheetDragGestureActive) return@collectLatest

                    if (isExpanded) {
                        isDelayGateOpen = true
                    } else {
                        snapshotFlow { latestExpansionFractionProvider().coerceIn(0f, 1f) }
                            .first { fraction -> fraction <= 0.001f }
                        // The full player is invisible from here on. Swapping its content for the
                        // placeholders is work, so wait until the mini player has finished landing.
                        kotlinx.coroutines.delay(DELAYED_CONTENT_CLOSE_SETTLE_MS)
                        isDelayGateOpen = false
                    }
                }
            return@LaunchedEffect
        }

        var previousExpansionFraction = latestExpansionFractionProvider().coerceIn(0f, 1f)

        snapshotFlow {
            DelayedContentFrame(
                rawExpansionFraction = latestExpansionFractionProvider().coerceIn(0f, 1f),
                isExpanded = latestIsExpandedProvider()
            )
        }.collect { frame ->
            isDelayGateOpen = nextThresholdGateOpen(
                isOpen = isDelayGateOpen,
                fraction = frame.rawExpansionFraction,
                previousFraction = previousExpansionFraction,
                isSheetExpanded = frame.isExpanded,
                appearThreshold = appearThreshold,
                closeThreshold = closeThreshold,
                applyPlaceholderDelayOnClose = applyPlaceholderDelayOnClose
            )
            previousExpansionFraction = frame.rawExpansionFraction
        }
    }

    // Compose the real content ahead of time, while the sheet rests collapsed. Each section waits
    // its turn so the work is spread over several frames, and it is done once: from then on the
    // content stays composed (hidden while the gate is closed).
    LaunchedEffect(
        shouldDelay,
        precomposeContent,
        precomposeOrder
    ) {
        if (!shouldDelay || !precomposeContent || isContentPrecomposed) return@LaunchedEffect
        val sheetAtRest = {
            canPrecomposeSection(
                expansionFraction = latestExpansionFractionProvider(),
                isSheetExpanded = latestIsExpandedProvider(),
                isSheetDragActive = latestIsSheetDragGestureActiveProvider()
            )
        }
        while (true) {
            snapshotFlow { sheetAtRest() }.first { it }
            kotlinx.coroutines.delay(sectionPrecomposeDelayMs(precomposeOrder))
            if (sheetAtRest()) break
        }
        isContentPrecomposed = true
    }

    val baseAlphaProvider = remember(normalStartThreshold, expansionFractionProvider) {
        {
            ((expansionFractionProvider().coerceIn(0f, 1f) - normalStartThreshold) /
                (1f - normalStartThreshold).coerceAtLeast(0.001f))
                .coerceIn(0f, 1f)
        }
    }
    val contentBlendAlphaState = animateFloatAsState(
        targetValue = if (isDelayGateOpen) 1f else 0f,
        animationSpec = if (isDelayGateOpen) {
            tween(durationMillis = 260, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 140, easing = FastOutSlowInEasing)
        },
        label = "DelayedContentBlendAlpha"
    )
    val placeholderBlendAlphaState = animateFloatAsState(
        targetValue = if (isDelayGateOpen) 0f else 1f,
        animationSpec = if (isDelayGateOpen) {
            tween(durationMillis = 360, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 140, easing = FastOutSlowInEasing)
        },
        label = "DelayedPlaceholderBlendAlpha"
    )
    // Derived: reading the animated alpha here recomposed this section on every frame of the blend.
    val isPlaceholderLayerNeeded by remember(placeholderBlendAlphaState) {
        derivedStateOf { placeholderBlendAlphaState.value > 0.001f }
    }

    if (shouldDelay) {
        Box(modifier = sharedBoundsModifier) {
            val shouldComposeContent = shouldComposeSectionContent(
                isGateOpen = isDelayGateOpen,
                isPrecomposed = isContentPrecomposed
            )

            if (shouldComposeContent) {
                // While the gate is closed (and its fade-out has finished) the content is composed
                // but must not be there for the user: it is placed far outside the section, so it
                // takes no touches, and its layer has alpha 0. Read in the placement block, so the
                // gate opening only moves it back.
                val isContentParked by remember(shouldDelay, contentBlendAlphaState) {
                    derivedStateOf { !isDelayGateOpen && contentBlendAlphaState.value <= 0.001f }
                }
                Box(
                    modifier = Modifier
                        .offset {
                            if (isContentParked) IntOffset(0, HIDDEN_SECTION_CONTENT_OFFSET_PX)
                            else IntOffset.Zero
                        }
                        .graphicsLayer {
                            alpha = contentBlendAlphaState.value * baseAlphaProvider()
                        }
                ) {
                    content()
                }
            }
            if (showPlaceholders && isPlaceholderLayerNeeded) {
                Box(
                    modifier = Modifier.graphicsLayer { alpha = placeholderBlendAlphaState.value }
                ) {
                    placeholder()
                }
            }
        }
    } else {
        Box(
            modifier = sharedBoundsModifier.graphicsLayer { alpha = baseAlphaProvider() }
        ) {
            content()
        }
    }
}

/** Far enough to be outside any screen; see [DelayedContent]. */
private const val HIDDEN_SECTION_CONTENT_OFFSET_PX = 100_000

private data class DelayedContentFrame(
    val rawExpansionFraction: Float,
    val isExpanded: Boolean
)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSongInfo(
    title: String,
    artist: String,
    artistId: Long,
    artists: List<Artist>,
    expansionFractionProvider: () -> Float,
    textColor: Color,
    artistTextColor: Color,
    gradientEdgeColor: Color,
    playerViewModel: PlayerViewModel,
    onClickArtist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var isNavigatingToArtist by remember { mutableStateOf(false) }
    val resolvedArtistId by remember(artists, artistId) {
        derivedStateOf { artists.firstOrNull { it.id != 0L && it.id != -1L }?.id ?: artistId }
    }
    // Yuyu now-playing title: Bricolage ExtraBold, artist in Figtree.
    val titleStyle = com.twilighty.lmusic.presentation.yuyu.YuyuType.h1.copy(
        fontSize = 28.sp,
        lineHeight = 32.sp,
        color = textColor
    )

    val artistStyle = com.twilighty.lmusic.presentation.yuyu.YuyuType.bodyLarge.copy(
        letterSpacing = 0.sp,
        color = artistTextColor
    )

    Column(
        horizontalAlignment = Alignment.Start,
            modifier = modifier
                .padding(vertical = 4.dp)
                .fillMaxWidth()
            .graphicsLayer {
                val fraction = expansionFractionProvider()
                alpha = fraction // Or apply specific fade logic if desired
                translationY = (1f - fraction) * 24f
                // Two lines of text that do not overlap: fade them directly instead of through
                // an offscreen buffer on every frame of the transition.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
    ) {
        // On a song change the title and artist zoom and blur with the cover (only for that
        // change; nothing runs while a song plays).
        val context = LocalContext.current
        AnimatedContent(
            targetState = PlayerSongText(title, artist),
            transitionSpec = {
                playerSongTextTransition(reduceMotion = isSystemAnimationOff(context))
            },
            label = "PlayerSongText"
        ) { text ->
        // Blurred while it leaves or arrives; no render effect once it has settled.
        val textBlurDp = transition.animateFloat(
            transitionSpec = { tween(ZoomBlurSpec.OUT_MS) },
            label = "PlayerSongTextBlur"
        ) { state -> if (state == EnterExitState.Visible) 0f else ZoomBlurSpec.TEXT_MAX_BLUR_DP }
        Column(Modifier.fillMaxWidth().graphicsLayer { applyBlur(textBlurDp.value) }) {
        AutoScrollingTextOnDemand(
            text.title,
            titleStyle,
            gradientEdgeColor,
            expansionFractionProvider,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(2.dp))

        AutoScrollingTextOnDemand(
            text = text.artist,
            style = artistStyle,
            gradientEdgeColor = gradientEdgeColor,
            expansionFractionProvider = expansionFractionProvider,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (isNavigatingToArtist) return@combinedClickable
                        coroutineScope.launch {
                            isNavigatingToArtist = true
                            try {
                                onClickArtist()
                            } finally {
                                isNavigatingToArtist = false
                            }
                        }
                    },

                onLongClick = {
                    if (isNavigatingToArtist) return@combinedClickable
                    coroutineScope.launch {
                        isNavigatingToArtist = true
                        try {
                            playerViewModel.triggerArtistNavigationFromPlayer(resolvedArtistId)
                        } finally {
                            isNavigatingToArtist = false
                        }
                    }
                }
            )
        )
        }
        }
    }
}

/** What the title/artist transition animates between. */
private data class PlayerSongText(val title: String, val artist: String)

/**
 * Title and artist change with the cover: the old text shrinks a little and fades, the new one
 * grows in (the blur is added in the content, see PlayerSongInfo). Only on a song change.
 */
private fun AnimatedContentTransitionScope<PlayerSongText>.playerSongTextTransition(
    reduceMotion: Boolean
): ContentTransform {
    if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
    val enter = fadeIn(tween(ZoomBlurSpec.IN_MS, delayMillis = ZoomBlurSpec.IN_DELAY_MS)) +
        scaleIn(
            tween(ZoomBlurSpec.IN_MS, delayMillis = ZoomBlurSpec.IN_DELAY_MS, easing = LinearOutSlowInEasing),
            initialScale = ZoomBlurSpec.TEXT_IN_SCALE
        )
    val exit = fadeOut(tween(ZoomBlurSpec.OUT_MS)) +
        scaleOut(tween(ZoomBlurSpec.OUT_MS, easing = FastOutSlowInEasing), targetScale = ZoomBlurSpec.TEXT_OUT_SCALE)
    // The block keeps its size; the texts never clip each other while they pass.
    return enter togetherWith exit using SizeTransform(clip = false)
}

@Composable
private fun PlaceholderBox(
    modifier: Modifier,
    cornerRadius: Dp = 12.dp,
    color: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = color,
        tonalElevation = 0.dp
    ) {}
}

@Composable
private fun AlbumPlaceholder(
    height: Dp,
    color: Color,
    onColor: Color,
    modifier: Modifier = Modifier,
    artworkModel: String? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(20.dp),
        color = color,
        tonalElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                modifier = Modifier.size(86.dp),
                painter = painterResource(R.drawable.lmusic_icon_monochrome),
                contentDescription = null,
                tint = onColor
            )
            // The mini player's copy of the art, already in memory, covers the mark.
            MiniPlayerArtworkSnapshot(model = artworkModel)
        }
    }
}

@Composable
private fun MetadataPlaceholder(
    expansionFractionProvider: () -> Float,
    color: Color,
    onColor: Color,
    showQueueButtons: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp)
            .graphicsLayer {
                val expansionFraction = expansionFractionProvider().coerceIn(0f, 1f)
                alpha = expansionFraction.coerceIn(0f, 1f)
                translationY = (1f - expansionFraction.coerceIn(0f, 1f)) * 24f
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically),
            verticalArrangement = Arrangement.spacedBy(6.dp) //2.dp
        ) {
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(27.dp), //30.dp
                cornerRadius = 8.dp,
                color = color
            )
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.46f)
                    .height(17.dp), //20.dp
                cornerRadius = 8.dp,
                color = onColor
            )
        }

        if (showQueueButtons) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(height = 42.dp, width = 50.dp),
                    shape = RoundedCornerShape(
                        topStart = 50.dp,
                        topEnd = 6.dp,
                        bottomStart = 50.dp,
                        bottomEnd = 6.dp
                    ),
                    color = onColor,
                    tonalElevation = 0.dp
                ) {}
                Surface(
                    modifier = Modifier.size(height = 42.dp, width = 50.dp),
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 50.dp,
                        bottomStart = 6.dp,
                        bottomEnd = 50.dp
                    ),
                    color = onColor,
                    tonalElevation = 0.dp
                ) {}
            }
        } else {
            PlaceholderBox(
                modifier = Modifier.size(width = 48.dp, height = 48.dp),
                cornerRadius = 24.dp,
                color = onColor
            )
        }
    }
}

@Composable
private fun ProgressPlaceholder(
    color: Color,
    onColor: Color,
    showAudioMetaChip: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                cornerRadius = 3.dp,
                color = onColor.copy(alpha = 0.15f)
            )
            // Keep active segment in the layout tree but invisible to avoid visual noise.
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.34f)
                    .height(6.dp)
                    .graphicsLayer { alpha = 0f },
                cornerRadius = 3.dp,
                color = color
            )
            // Keep thumb slot aligned but fully transparent.
            PlaceholderBox(
                modifier = Modifier
                    .padding(start = 92.dp)
                    .size(14.dp)
                    .graphicsLayer { alpha = 0f },
                cornerRadius = 7.dp,
                color = onColor
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 0.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaceholderBox(
                    modifier = Modifier
                        .width(34.dp)
                        .height(12.dp),
                    cornerRadius = 2.dp,
                    color = onColor
                )
                PlaceholderBox(
                    modifier = Modifier
                        .width(34.dp)
                        .height(12.dp),
                    cornerRadius = 2.dp,
                    color = onColor
                )
            }

            if (showAudioMetaChip) {
                PlaceholderBox(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(min = 96.dp, max = 180.dp)
                        .height(18.dp),
                    cornerRadius = 999.dp,
                    color = onColor.copy(alpha = 0.15f)
                )
            }
        }
    }
}

@Composable
private fun ControlsPlaceholder(color: Color, onColor: Color) {
    val rowCorners = 60.dp

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(64.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaceholderBox(
                    modifier = Modifier.size(48.dp),
                    cornerRadius = 60.dp,
                    color = onColor
                )
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = AbsoluteSmoothCornerShape(
                        cornerRadiusTL = rowCorners,
                        smoothnessAsPercentTR = 60,
                        cornerRadiusBL = rowCorners,
                        smoothnessAsPercentTL = 60,
                        cornerRadiusTR = rowCorners,
                        smoothnessAsPercentBL = 60,
                        cornerRadiusBR = rowCorners,
                        smoothnessAsPercentBR = 60
                    ),
                    color = color,
                    tonalElevation = 0.dp
                ) {}
                PlaceholderBox(
                    modifier = Modifier.size(48.dp),
                    cornerRadius = 60.dp,
                    color = onColor
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TOGGLE_ROW_HEIGHT)
                .padding(horizontal = 26.dp)
                .background(
                    color = onColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(rowCorners)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) {
                    PlaceholderBox(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        cornerRadius = rowCorners,
                        color = onColor.copy(alpha = 0.1f)
                    )
                }
            }
        }
    }
}

private data class TransportButtonColors(
    val container: Color,
    val content: Color
)

private fun expressivePlayPauseButtonColors(colorScheme: ColorScheme): TransportButtonColors {
    return TransportButtonColors(
        container = colorScheme.tertiaryFixedDim,
        content = colorScheme.onTertiaryFixed
    )
}

private fun expressiveSkipButtonColors(colorScheme: ColorScheme): TransportButtonColors {
    return TransportButtonColors(
        container = colorScheme.secondaryFixedDim,
        content = colorScheme.onSecondaryFixed
    )
}

private val CONTROLS_SECTION_HEIGHT = 156.dp
private val MAX_ART_SIZE = 300.dp
private const val SEEK_TICK_INTERVAL_MS = 10_000L
private val TOGGLE_ROW_HEIGHT = 58.dp

@Composable
private fun BottomToggleRow(
    modifier: Modifier,
    isShuffleEnabled: Boolean,
    isShuffleTransitionInProgress: Boolean,
    repeatMode: Int,
    isFavoriteProvider: () -> Boolean,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    sleepTimerSlot: @Composable (Modifier) -> Unit
) {
    val isFavorite = isFavoriteProvider()
    val haptics = LocalLMusicHaptics.current
    val rowCorners = 60.dp
    val inactiveBg = LocalMaterialTheme.current.onSurface.copy(alpha = 0.07f)
    val inactiveContentColor = LocalMaterialTheme.current.onSurface
    val rowShape = AbsoluteSmoothCornerShape(
        cornerRadiusBL = rowCorners,
        smoothnessAsPercentTR = 60,
        cornerRadiusBR = rowCorners,
        smoothnessAsPercentBL = 60,
        cornerRadiusTL = rowCorners,
        smoothnessAsPercentBR = 60,
        cornerRadiusTR = rowCorners,
        smoothnessAsPercentTL = 60
    )

    Box(
        modifier = modifier.background(
            color = LocalMaterialTheme.current.surfaceContainerLowest.copy(alpha = 0.7f),
            shape = rowShape
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
                .clip(rowShape)
                .background(Color.Transparent),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val commonModifier = Modifier.weight(1f)

            ToggleSegmentButton(
                modifier = commonModifier,
                active = isShuffleEnabled,
                enabled = !isShuffleTransitionInProgress,
                activeColor = LocalMaterialTheme.current.primaryFixed,
                activeCornerRadius = rowCorners,
                activeContentColor = LocalMaterialTheme.current.onPrimaryFixed,
                inactiveColor = inactiveBg,
                inactiveContentColor = inactiveContentColor,
                onClick = {
                    haptics.toggle(!isShuffleEnabled)
                    onShuffleToggle()
                },
                iconId = R.drawable.rounded_shuffle_24,
                contentDesc = "Shuffle"
            )
            val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
            val repeatIcon = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> R.drawable.rounded_repeat_one_24
                Player.REPEAT_MODE_ALL -> R.drawable.rounded_repeat_24
                else -> R.drawable.rounded_repeat_24
            }
            ToggleSegmentButton(
                modifier = commonModifier,
                active = repeatActive,
                activeColor = LocalMaterialTheme.current.secondaryFixed,
                activeCornerRadius = rowCorners,
                activeContentColor = LocalMaterialTheme.current.onSecondaryFixed,
                inactiveColor = inactiveBg,
                inactiveContentColor = inactiveContentColor,
                onClick = {
                    // Off -> all -> one -> off
                    when (repeatMode) {
                        Player.REPEAT_MODE_OFF -> haptics.toggleOn()
                        Player.REPEAT_MODE_ALL -> haptics.selection()
                        else -> haptics.toggleOff()
                    }
                    onRepeatToggle()
                },
                iconId = repeatIcon,
                contentDesc = "Repeat"
            )
            ToggleSegmentButton(
                modifier = commonModifier,
                active = isFavorite,
                activeColor = LocalMaterialTheme.current.tertiaryFixed,
                activeCornerRadius = rowCorners,
                activeContentColor = LocalMaterialTheme.current.onTertiaryFixed,
                inactiveColor = inactiveBg,
                inactiveContentColor = inactiveContentColor,
                onClick = {
                    haptics.like(!isFavorite)
                    onFavoriteToggle()
                },
                iconId = if (isFavorite) R.drawable.round_favorite_24 else R.drawable.rounded_favorite_24,
                contentDesc = if (isFavorite) "Unlike" else "Like"
            )
            sleepTimerSlot(commonModifier)
        }
    }
}

/**
 * Sleep timer segment for the now playing toggle row. Shows the moon icon; when a timer is
 * running it takes the accent fill and a small "24m" / "End" / "×3" label.
 * Only this small composable observes the timer flows.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSleepTimerSegment(
    playerViewModel: PlayerViewModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalLMusicHaptics.current
    val timerDisplay by playerViewModel.activeTimerValueDisplay.collectAsStateWithLifecycle()
    val endTimeMillis by playerViewModel.sleepTimerEndTimeMillis.collectAsStateWithLifecycle()
    val isEndOfTrack by playerViewModel.isEndOfTrackTimerActive.collectAsStateWithLifecycle()
    val playCount by playerViewModel.playCount.collectAsStateWithLifecycle()
    val isCounterActive = playCount > 1f
    val isActive = timerDisplay != null || isCounterActive

    // Remaining minutes: recomputed once per minute only while a duration timer is running
    // and this segment is on screen.
    var remainingMinutes by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(endTimeMillis) {
        val end = endTimeMillis
        if (end == null) {
            remainingMinutes = null
            return@LaunchedEffect
        }
        while (true) {
            val remainingMs = end - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                remainingMinutes = null
                break
            }
            remainingMinutes = (remainingMs + 59_999L) / 60_000L
            kotlinx.coroutines.delay((remainingMs % 60_000L).coerceAtLeast(1_000L))
        }
    }

    val label: String? = when {
        isEndOfTrack -> "End"
        remainingMinutes != null -> "${remainingMinutes}m"
        isCounterActive -> "×${playCount.toInt()}"
        else -> null
    }

    val activeColor = LocalMaterialTheme.current.tertiary
    val activeContentColor = LocalMaterialTheme.current.onTertiary
    val inactiveBg = LocalMaterialTheme.current.onSurface.copy(alpha = 0.07f)
    val inactiveContentColor = LocalMaterialTheme.current.onSurface
    val bgColor by animateColorAsState(
        targetValue = if (isActive) activeColor else inactiveBg,
        animationSpec = tween(durationMillis = 250),
        label = "sleepSegmentBg"
    )
    val corner by animateDpAsState(
        targetValue = if (isActive) 60.dp else 8.dp,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "sleepSegmentCorner"
    )
    val contentColor = if (isActive) activeContentColor else inactiveContentColor

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(corner))
            .background(bgColor)
            .clickable {
                haptics.selection()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Rounded.Bedtime,
                contentDescription = if (isActive) "Sleep timer on" else "Sleep timer",
                tint = contentColor,
                modifier = Modifier.size(if (label != null) 18.dp else 22.dp)
            )
            if (label != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/** The existing sleep timer sheet, wired to the player view model. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSleepTimerSheet(
    playerViewModel: PlayerViewModel,
    onDismiss: () -> Unit
) {
    val timerDisplay by playerViewModel.activeTimerValueDisplay.collectAsStateWithLifecycle()
    val durationMinutes by playerViewModel.activeTimerDurationMinutes.collectAsStateWithLifecycle()
    val playCount by playerViewModel.playCount.collectAsStateWithLifecycle()
    val isEndOfTrack by playerViewModel.isEndOfTrackTimerActive.collectAsStateWithLifecycle()

    TimerOptionsBottomSheet(
        onPlayCounter = playerViewModel::playCounted,
        activeTimerValueDisplay = timerDisplay,
        activeTimerDurationMinutes = durationMinutes,
        playCount = playCount,
        isEndOfTrackTimerActive = isEndOfTrack,
        onDismiss = onDismiss,
        onCancelCountedPlay = playerViewModel::cancelCountedPlay,
        onSetPredefinedTimer = { minutes -> playerViewModel.setSleepTimer(minutes) },
        onSetEndOfTrackTimer = { enable -> playerViewModel.setEndOfTrackTimer(enable) },
        onOpenCustomTimePicker = {},
        onCancelTimer = { playerViewModel.cancelSleepTimer() }
    )
}
