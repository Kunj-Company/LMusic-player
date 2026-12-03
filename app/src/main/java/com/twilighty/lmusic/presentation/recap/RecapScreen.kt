package com.twilighty.lmusic.presentation.recap

import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.presentation.haptics.HapticPagerEffect
import com.twilighty.lmusic.presentation.haptics.LocalLMusicHaptics
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuButton
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonSize
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuChip
import com.twilighty.lmusic.presentation.yuyu.YuyuEmptyState
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuShapes
import com.twilighty.lmusic.presentation.yuyu.YuyuType
import java.io.File
import java.io.FileOutputStream
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** How long each story stays up before moving on. */
private const val STORY_PAGE_MS = 6_500

/** Plays [songs] starting at [start], under the queue name given. */
typealias RecapPlay = (songs: List<Song>, start: Song, queueName: String) -> Unit

// ---------------------------------------------------------------- Entry card on the Stats screen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecapEntryCard(onOpen: (RecapPeriod) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(YuyuShapes.xl)
            .background(Yuyu.tintPeach)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(stringResource(R.string.recap_story_entry_overline).uppercase(), style = YuyuType.overline, color = Yuyu.accentText)
        Text(stringResource(R.string.recap_story_entry_title), style = YuyuType.h3, color = Yuyu.text)
        Text(stringResource(R.string.recap_story_entry_body), style = YuyuType.meta, color = Yuyu.textMuted)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RecapPeriod.entries.forEach { period ->
                YuyuButton(
                    text = stringResource(currentPeriodLabel(period)),
                    onClick = { onOpen(period) },
                    style = if (period == RecapPeriod.WEEK) YuyuButtonStyle.Primary else YuyuButtonStyle.Secondary,
                    size = YuyuButtonSize.Small
                )
            }
        }
    }
}

private fun currentPeriodLabel(period: RecapPeriod): Int = when (period) {
    RecapPeriod.WEEK -> R.string.recap_story_this_week
    RecapPeriod.MONTH -> R.string.recap_story_this_month
    RecapPeriod.YEAR -> R.string.recap_story_this_year
    RecapPeriod.ALL -> R.string.recap_story_all_time
}

// ---------------------------------------------------------------- Full-screen recap

/**
 * The recap stories. [period] is only the starting period (the view model reads it from the route);
 * the user can change it inside. [onPlaySongs] defaults to the activity's [PlayerViewModel].
 */
@Composable
fun RecapScreen(
    period: RecapPeriod,
    onClose: () -> Unit,
    onPlaySongs: RecapPlay? = null,
    viewModel: RecapViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val artColors by viewModel.artColors.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val activity = remember(context) { context.findRecapActivity() }
    val playerViewModel: PlayerViewModel? = if (onPlaySongs == null && activity != null) {
        hiltViewModel<PlayerViewModel>(viewModelStoreOwner = activity)
    } else null
    val play: RecapPlay = remember(onPlaySongs, playerViewModel) {
        { songs, start, queueName ->
            if (onPlaySongs != null) onPlaySongs(songs, start, queueName)
            else playerViewModel?.playSongs(songs, start, queueName)
        }
    }

    var pickerOpen by remember { mutableStateOf(false) }
    val ready = (state as? RecapUiState.Ready)?.data

    Box(Modifier.fillMaxSize().background(StoryBase)) {
        when (val s = state) {
            RecapUiState.Loading -> RecapLoading(selection, onClose)
            RecapUiState.Failed -> RecapMessage(
                selection = selection,
                title = stringResource(R.string.recap_story_failed_title),
                body = stringResource(R.string.recap_story_failed_body),
                actionLabel = stringResource(R.string.recap_story_retry),
                onAction = viewModel::load,
                onClose = onClose,
                onOpenPicker = { pickerOpen = true },
            )
            is RecapUiState.Ready -> if (!s.data.hasListening) {
                val isAll = selection.period == RecapPeriod.ALL
                RecapMessage(
                    selection = selection,
                    title = stringResource(R.string.recap_story_empty_title),
                    body = if (isAll) stringResource(R.string.recap_story_empty_body_all)
                    else stringResource(R.string.recap_story_empty_body, periodTitle(selection, s.data.startDate).lowercase()),
                    actionLabel = if (isAll) null else stringResource(R.string.recap_story_try_all_time),
                    onAction = { viewModel.select(RecapPeriod.ALL) },
                    onClose = onClose,
                    onOpenPicker = { pickerOpen = true },
                )
            } else {
                key(s.data.selection) {
                    RecapStories(
                        data = s.data,
                        artColors = artColors,
                        paused = pickerOpen,
                        onClose = onClose,
                        onPlay = play,
                        onOpenPicker = { pickerOpen = true },
                    )
                }
            }
        }
    }

    if (pickerOpen) {
        RecapPeriodSheet(
            selection = selection,
            startDate = ready?.startDate,
            canGoEarlier = ready?.canGoEarlier ?: false,
            canGoLater = ready?.canGoLater ?: (selection.offset > 0),
            onSelect = viewModel::select,
            onEarlier = viewModel::earlier,
            onLater = viewModel::later,
            onDismiss = { pickerOpen = false },
        )
    }
}

private tailrec fun Context.findRecapActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findRecapActivity()
    else -> null
}

// ---------------------------------------------------------------- Stories

@Composable
private fun RecapStories(
    data: RecapData,
    artColors: Map<String, RecapArtColors>,
    paused: Boolean,
    onClose: () -> Unit,
    onPlay: RecapPlay,
    onOpenPicker: () -> Unit,
) {
    val pages = remember(data) { pagesFor(data) }
    val pagerState = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val haptics = LocalLMusicHaptics.current
    HapticPagerEffect(
        pagerState = pagerState,
        onSettledPage = { page, h -> if (page == pages.lastIndex) h.celebration() }
    )

    // ---- Auto-advance: one progress value for the settled page, paused while held, dragged or picking.
    var holding by remember { mutableStateOf(false) }
    val dismissOffset = remember { Animatable(0f) }
    val dismissing by remember { derivedStateOf { dismissOffset.value > 1f } }
    val progress = remember { Animatable(0f) }
    var restartTick by remember { mutableIntStateOf(0) }
    val progressKey = remember { intArrayOf(-1) }
    val settled = pagerState.settledPage
    val isPaused = paused || holding || dismissing

    LaunchedEffect(settled, restartTick, isPaused) {
        val keyValue = settled * 10_000 + restartTick
        if (progressKey[0] != keyValue) {
            progress.snapTo(0f)
            progressKey[0] = keyValue
        }
        if (isPaused) return@LaunchedEffect
        val remaining = ((1f - progress.value) * STORY_PAGE_MS).roundToInt().coerceAtLeast(1)
        progress.animateTo(1f, tween(remaining, easing = LinearEasing))
        if (settled < pages.lastIndex) pagerState.animateScrollToPage(settled + 1, animationSpec = tween(450))
    }

    fun step(delta: Int) {
        val target = (pagerState.currentPage + delta).coerceIn(0, pages.lastIndex)
        if (target == pagerState.currentPage) {
            if (delta < 0) restartTick++
            return
        }
        scope.launch { pagerState.animateScrollToPage(target, animationSpec = tween(400)) }
    }

    val density = LocalDensity.current
    val dismissThreshold = with(density) { 140.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (dismissOffset.value > dismissThreshold) onClose()
                            else dismissOffset.animateTo(0f, spring())
                        }
                    },
                    onDragCancel = { scope.launch { dismissOffset.animateTo(0f, spring()) } },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        scope.launch { dismissOffset.snapTo((dismissOffset.value + dy).coerceAtLeast(0f)) }
                    }
                )
            }
            .graphicsLayer {
                val pull = (dismissOffset.value / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                translationY = dismissOffset.value
                scaleX = 1f - pull * 0.25f
                scaleY = 1f - pull * 0.25f
                alpha = 1f - pull * 0.6f
                if (pull > 0f) {
                    shape = YuyuShapes.xxl
                    clip = true
                }
            }
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { pages[it].name },
        ) { index ->
            val page = pages[index]
            val art = backgroundArt(page, data)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Cube-style turn between stories.
                        val offset = (pagerState.currentPage - index) + pagerState.currentPageOffsetFraction
                        val clamped = offset.coerceIn(-1f, 1f)
                        cameraDistance = 14f * this.density
                        transformOrigin = TransformOrigin(if (clamped > 0f) 1f else 0f, 0.5f)
                        rotationY = -clamped * 35f
                        alpha = 1f - clamped.absoluteValue * 0.35f
                    }
                    .pointerInput(pages.size) {
                        detectTapGestures(
                            onPress = {
                                holding = true
                                tryAwaitRelease()
                                holding = false
                            },
                            onLongPress = { haptics.longPress() },
                            onTap = { offset -> step(if (offset.x < size.width * 0.3f) -1 else 1) },
                        )
                    }
            ) {
                StoryBackground(page = page, art = art, colors = art?.let { artColors[it] })
                val reveal = rememberReveal(pagerState, index)
                RecapStoryPage(
                    page = page,
                    data = data,
                    reveal = reveal,
                    artColors = artColors,
                    onPlay = onPlay,
                    onReplay = {
                        scope.launch {
                            pagerState.scrollToPage(0)
                            restartTick++
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = 72.dp, start = 24.dp, end = 24.dp, bottom = 20.dp),
                )
            }
        }

        StoryTopBar(
            pageCount = pages.size,
            pagerState = pagerState,
            progress = { progress.value },
            progressPage = { progressKey[0] / 10_000 },
            selection = data.selection,
            startDate = data.startDate,
            showPaused = holding && !pagerState.isScrollInProgress,
            onClose = onClose,
            onOpenPicker = onOpenPicker,
        )
    }
}

/** 0 → 1 as a story becomes the settled page, so its content can rise in. */
@Composable
private fun rememberReveal(pagerState: PagerState, index: Int): () -> Float {
    val reveal = remember { Animatable(0f) }
    val isCurrent = pagerState.settledPage == index
    LaunchedEffect(isCurrent) {
        if (isCurrent) reveal.animateTo(1f, tween(900)) else reveal.snapTo(0f)
    }
    return { reveal.value }
}

@Composable
private fun StoryTopBar(
    pageCount: Int,
    pagerState: PagerState,
    progress: () -> Float,
    progressPage: () -> Int,
    selection: RecapSelection,
    startDate: java.time.LocalDate,
    showPaused: Boolean,
    onClose: () -> Unit,
    onOpenPicker: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp)
    ) {
        // Segments are drawn, not composed, so the progress only redraws them.
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .drawBehind {
                    val gap = 4.dp.toPx()
                    val segment = (size.width - gap * (pageCount - 1)) / pageCount
                    val current = pagerState.currentPage
                    val radius = CornerRadius(size.height / 2, size.height / 2)
                    for (i in 0 until pageCount) {
                        val x = i * (segment + gap)
                        drawRoundRect(StoryText.copy(alpha = 0.3f), Offset(x, 0f), Size(segment, size.height), radius)
                        val fill = when {
                            i < current -> 1f
                            i == current && progressPage() == current -> progress()
                            else -> 0f
                        }
                        if (fill > 0f) drawRoundRect(StoryText, Offset(x, 0f), Size(segment * fill, size.height), radius)
                    }
                }
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .clip(YuyuShapes.pill)
                    .background(StoryText.copy(alpha = 0.16f))
                    .clickable(onClick = onOpenPicker)
                    .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(periodTitle(selection, startDate), style = YuyuType.label, color = StoryText, maxLines = 1)
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.recap_story_change_period), tint = StoryText, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            if (showPaused) {
                Icon(Icons.Rounded.Pause, contentDescription = stringResource(R.string.recap_story_paused), tint = StoryText, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
            }
            YuyuIconButton(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.recap_story_close),
                onClick = onClose,
                tint = StoryText
            )
        }
    }
}

// ---------------------------------------------------------------- Loading, empty and failed

@Composable
private fun RecapLoading(selection: RecapSelection, onClose: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "recapShimmer")
    val shimmer by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "recapShimmerAlpha"
    )
    Box(Modifier.fillMaxSize().background(fallbackGradient(0))) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(3.dp).clip(YuyuShapes.pill).background(StoryText.copy(alpha = shimmer)))
                Spacer(Modifier.width(8.dp))
                YuyuIconButton(imageVector = Icons.Rounded.Close, contentDescription = stringResource(R.string.recap_story_close), onClick = onClose, tint = StoryText)
            }
            Spacer(Modifier.height(48.dp))
            Box(Modifier.width(140.dp).height(14.dp).clip(YuyuShapes.pill).background(StoryText.copy(alpha = shimmer)))
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth(0.8f).height(40.dp).clip(YuyuShapes.md).background(StoryText.copy(alpha = shimmer)))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(0.55f).height(40.dp).clip(YuyuShapes.md).background(StoryText.copy(alpha = shimmer)))
            Spacer(Modifier.height(32.dp))
            Box(Modifier.fillMaxWidth().weight(1f).clip(YuyuShapes.xxl).background(StoryText.copy(alpha = shimmer * 0.7f)))
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.recap_story_loading),
                style = YuyuType.meta,
                color = StoryMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun RecapMessage(
    selection: RecapSelection,
    title: String,
    body: String,
    actionLabel: String?,
    onAction: () -> Unit,
    onClose: () -> Unit,
    onOpenPicker: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Yuyu.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            YuyuIconButton(imageVector = Icons.Rounded.Close, contentDescription = stringResource(R.string.recap_story_close), onClick = onClose)
        }
        Spacer(Modifier.weight(1f))
        YuyuEmptyState(title = title, body = body) {
            YuyuButton(
                text = stringResource(R.string.recap_story_change_period),
                onClick = onOpenPicker,
                style = YuyuButtonStyle.Secondary,
                size = YuyuButtonSize.Small
            )
            if (actionLabel != null) {
                YuyuButton(text = actionLabel, onClick = onAction, style = YuyuButtonStyle.Primary, size = YuyuButtonSize.Small)
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

// ---------------------------------------------------------------- Period picker

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecapPeriodSheet(
    selection: RecapSelection,
    startDate: java.time.LocalDate?,
    canGoEarlier: Boolean,
    canGoLater: Boolean,
    onSelect: (RecapPeriod) -> Unit,
    onEarlier: () -> Unit,
    onLater: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Yuyu.canvas) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.recap_story_picker_title), style = YuyuType.h3, color = Yuyu.text)
                Text(stringResource(R.string.recap_story_picker_body), style = YuyuType.meta, color = Yuyu.textMuted)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RecapPeriod.entries.forEach { period ->
                    YuyuChip(
                        text = stringResource(kindLabel(period)),
                        selected = selection.period == period,
                        onClick = { onSelect(period) }
                    )
                }
            }
            if (selection.period != RecapPeriod.ALL) {
                Row(
                    Modifier.fillMaxWidth().clip(YuyuShapes.lg).background(Yuyu.muted).padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YuyuIconButton(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = stringResource(R.string.recap_story_earlier),
                        onClick = onEarlier,
                        enabled = canGoEarlier
                    )
                    Text(
                        if (startDate != null) periodTitle(selection, startDate) else "…",
                        style = YuyuType.title,
                        color = Yuyu.text,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    YuyuIconButton(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = stringResource(R.string.recap_story_later),
                        onClick = onLater,
                        enabled = canGoLater
                    )
                }
            }
            YuyuButton(
                text = stringResource(R.string.recap_story_show_recap),
                onClick = onDismiss,
                style = YuyuButtonStyle.Primary,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun kindLabel(period: RecapPeriod): Int = when (period) {
    RecapPeriod.WEEK -> R.string.recap_story_kind_week
    RecapPeriod.MONTH -> R.string.recap_story_kind_month
    RecapPeriod.YEAR -> R.string.recap_story_kind_year
    RecapPeriod.ALL -> R.string.recap_story_kind_all
}

// ---------------------------------------------------------------- Sharing

/** Writes the recorded card to the cache and opens the share sheet (FileProvider `${applicationId}.provider`). */
internal suspend fun shareRecapLayer(context: Context, layer: GraphicsLayer, name: String, chooserTitle: String, failedMessage: String) {
    runCatching {
        val bitmap = layer.toImageBitmap().asAndroidBitmap()
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "recaps").apply { mkdirs() }
            File(dir, "$name.png").also { out ->
                FileOutputStream(out).use { stream ->
                    // Hardware bitmaps can't be compressed directly.
                    val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
                    soft.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        Timber.w(it, "Recap: share failed")
        Toast.makeText(context, failedMessage, Toast.LENGTH_SHORT).show()
    }
}
