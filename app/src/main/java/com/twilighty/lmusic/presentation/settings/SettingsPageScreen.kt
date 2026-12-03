package com.twilighty.lmusic.presentation.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.twilighty.lmusic.presentation.components.CollapsibleCommonTopBar
import com.twilighty.lmusic.presentation.components.MiniPlayerHeight
import com.twilighty.lmusic.presentation.navigation.TRANSITION_DURATION
import com.twilighty.lmusic.presentation.navigation.navigateSafely
import com.twilighty.lmusic.presentation.settings.pages.AboutSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.AiSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.AppearanceNavBarSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.AppearancePlayerSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.AppearanceScreensaverSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.AppearanceSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.AudioSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.ControlsSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.DataSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.ExperimentalSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.LibrarySettingsPage
import com.twilighty.lmusic.presentation.settings.pages.LyricsSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.PlaybackSettingsPage
import com.twilighty.lmusic.presentation.settings.pages.ServicesSettingsPage
import com.twilighty.lmusic.presentation.viewmodel.PlayerViewModel
import com.twilighty.lmusic.presentation.viewmodel.SettingsUiState
import com.twilighty.lmusic.presentation.viewmodel.SettingsViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * # How a settings page is written (read this before filling in a page file)
 *
 * Every page is ONE plain composable in its own file under `presentation/settings/pages/`:
 *
 * ```
 * @Composable
 * fun PlaybackSettingsPage(ctx: SettingsPageContext)
 * ```
 *
 * [SettingsPageScreen] supplies everything around it: the collapsible top bar with the page
 * title, the scrolling container (a `verticalScroll` Column with 16 dp side padding, the top-bar
 * inset and the mini-player / navigation-bar bottom space), and the scroll-to-row highlight.
 * The page function is called INSIDE that Column, so it just emits groups one after another.
 * It must not add its own scrolling container, top bar, side padding or bottom spacer, and it
 * must not use `LazyColumn` (pages are at most ~15 rows; nothing here is lazy).
 *
 * Because it is a normal composable, the page owns its state directly: `remember` /
 * `rememberSaveable` for dialog flags and slider drafts, `rememberLauncherForActivityResult`,
 * `LaunchedEffect`, and `hiltViewModel()` for any other view model. Dialogs and bottom sheets
 * are emitted from the page function too (they are separate windows, so where they are emitted
 * does not matter).
 *
 * ## Rules
 * - Rows go in a [SettingsGroup] (optional header, 24 dp group, 2 dp between rows). A page's
 *   first group usually has no header.
 * - EVERY row is tagged with a row id: `Modifier.settingsRow(ctx, id)` on rows that take a
 *   modifier (all rows in SettingsParts.kt), or wrapped in `SettingsRow(ctx, id) { … }` for kit
 *   rows and existing self-contained composables that take none. Ids: lower-case letters, digits
 *   and underscores, unique on the page, the preference key when there is one. Ids listed in
 *   [SettingsRowIds] are fixed: other files link to them.
 * - Every tagged row has an entry in the page file's `…SearchEntries` list with the SAME row id.
 * - Booleans are [SettingsSwitchRow] (or the kit's `SwitchSettingItem`) and apply at once.
 *   Choices are [SettingsChoiceRow] (or the kit's `ThemeSelectorItem`). Rows that open a screen
 *   are [SettingsValueRow] and show the current value.
 * - A dependent row sits directly under its parent, `enabled = parentIsOn`, and says why it is
 *   off (`disabledReason` on switches, the subtitle on other rows).
 * - Costs go at the end of the subtitle through [costNote].
 * - Three or more advanced rows go in ONE [SettingsAdvancedFold] at the bottom, which is its own
 *   group. Destructive actions come last and confirm with [SettingsConfirmDialog].
 * - Read settings through `ctx.uiState` (it is snapshot-backed: reading a field recomposes when
 *   it changes) and write through `ctx.settingsViewModel`. Navigate with `ctx.openPage(…)` for
 *   settings pages and `ctx.openRoute(…)` for every other screen.
 * - Labels are sentence case and start with the key noun. Strings go in
 *   `res/values/strings_settings_v2.xml`, inside your own marked block.
 *
 * ## Worked example
 *
 * ```
 * // pages/PlaybackSettingsPage.kt
 * private const val ROW_CROSSFADE_LENGTH = "crossfade_duration"
 * private const val ROW_SHUFFLE_STYLE = "shuffle_style"
 * private const val ROW_GAPLESS = "gapless"
 * private const val ROW_BUFFER = "buffer_size"
 * private const val ROW_DECODER = "decoder"
 * private const val ROW_RESET_QUEUE = "reset_queue"
 *
 * val playbackSearchEntries: List<SettingsSearchEntry> = listOf(
 *     SettingsSearchEntry(
 *         rowId = SettingsRowIds.CROSSFADE, pageId = "playback", title = "Crossfade",
 *         keywords = listOf("fade", "blend", "smooth transition"), section = "Transitions",
 *     ),
 *     SettingsSearchEntry(
 *         rowId = ROW_CROSSFADE_LENGTH, pageId = "playback", title = "Crossfade length",
 *         keywords = listOf("crossfade duration", "seconds"), section = "Transitions",
 *     ),
 *     SettingsSearchEntry(
 *         rowId = ROW_BUFFER, pageId = "playback", title = "Buffer size",
 *         keywords = listOf("stutter"), section = "Advanced",
 *     ),
 *     // … one entry per tagged row. `path` is filled in for you from the page and `section`.
 * )
 *
 * @Composable
 * fun PlaybackSettingsPage(ctx: SettingsPageContext) {
 *     val uiState = ctx.uiState
 *     var showResetDialog by remember { mutableStateOf(false) }
 *     // Slider draft: move freely, save once when the finger lifts.
 *     var lengthDraft by remember(uiState.crossfadeDuration) {
 *         mutableStateOf(uiState.crossfadeDuration.toFloat())
 *     }
 *
 *     SettingsGroup(title = stringResource(R.string.settings2_playback_transitions)) {
 *         // A switch row. Applies at once.
 *         SettingsSwitchRow(
 *             title = stringResource(R.string.settings2_playback_crossfade),
 *             subtitle = stringResource(R.string.settings2_playback_crossfade_desc),
 *             checked = uiState.isCrossfadeEnabled,
 *             onCheckedChange = ctx.settingsViewModel::setCrossfadeEnabled,
 *             leadingIcon = { SettingsLeadingIcon(Icons.Rounded.Tune) },
 *             modifier = Modifier.settingsRow(ctx, SettingsRowIds.CROSSFADE),
 *         )
 *         // A dependent row: directly under its parent. A kit row takes no modifier, so it is
 *         // wrapped; the wrapper is what search scrolls to.
 *         SettingsRow(ctx, ROW_CROSSFADE_LENGTH) {
 *             AnimatedVisibility(visible = uiState.isCrossfadeEnabled) {
 *                 SliderSettingsItem(
 *                     label = stringResource(R.string.settings2_playback_crossfade_length),
 *                     value = lengthDraft,
 *                     valueRange = 1000f..12000f,
 *                     steps = 10,
 *                     onValueChange = { lengthDraft = it },
 *                     onValueChangeFinished = {
 *                         ctx.settingsViewModel.setCrossfadeDuration(lengthDraft.toInt())
 *                     },
 *                     valueText = { "${(it / 1000).roundToInt()} s" },
 *                 )
 *             }
 *         }
 *         // A dependent switch that stays visible and explains itself while it is off.
 *         SettingsSwitchRow(
 *             title = stringResource(R.string.settings2_playback_gapless),
 *             checked = gapless,
 *             onCheckedChange = viewModel::setGapless,
 *             enabled = uiState.isCrossfadeEnabled,
 *             disabledReason = stringResource(R.string.settings2_playback_needs_crossfade),
 *             modifier = Modifier.settingsRow(ctx, ROW_GAPLESS),
 *         )
 *     }
 *
 *     SettingsGroup(title = stringResource(R.string.settings2_playback_shuffle_queue)) {
 *         // A value row that opens a choice sheet. The row shows the selected label.
 *         SettingsChoiceRow(
 *             title = stringResource(R.string.settings2_playback_shuffle_style),
 *             options = mapOf(
 *                 "smart" to stringResource(R.string.settings2_playback_shuffle_smart),
 *                 "plain" to stringResource(R.string.settings2_playback_shuffle_plain),
 *             ),
 *             selected = shuffleStyle,
 *             onSelected = viewModel::setShuffleStyle,
 *             modifier = Modifier.settingsRow(ctx, ROW_SHUFFLE_STYLE),
 *         )
 *         // A value row that opens another screen and shows the current value.
 *         SettingsValueRow(
 *             title = stringResource(R.string.settings2_audio_equalizer),
 *             value = if (equalizerOn) stringResource(R.string.settings2_value_on)
 *                     else stringResource(R.string.settings2_value_off),
 *             onClick = { ctx.openRoute(Screen.Equalizer.route) },
 *             modifier = Modifier.settingsRow(ctx, SettingsRowIds.EQUALIZER),
 *         )
 *         // A row that opens another settings page, optionally at one row.
 *         SettingsValueRow(
 *             title = stringResource(R.string.settings2_services_quality),
 *             value = null,
 *             onClick = {
 *                 ctx.openPage(SettingsPage.AUDIO, SettingsRowIds.STREAM_QUALITY_YTMUSIC)
 *             },
 *             modifier = Modifier.settingsRow(ctx, "ytmusic_quality_link"),
 *         )
 *     }
 *
 *     // The Advanced fold: its own group, three or more rows, every id listed.
 *     SettingsAdvancedFold(
 *         ctx = ctx,
 *         summary = stringResource(R.string.settings2_playback_advanced_summary),
 *         rowIds = listOf(ROW_BUFFER, ROW_DECODER, ROW_RESET_QUEUE),
 *     ) {
 *         SettingsSwitchRow(
 *             title = stringResource(R.string.settings2_playback_buffer),
 *             // A cost, in plain words, at the end of the subtitle.
 *             subtitle = costNote(
 *                 stringResource(R.string.settings2_playback_buffer_desc),
 *                 SettingsCost.MOBILE_DATA,
 *             ),
 *             checked = bigBuffer,
 *             onCheckedChange = viewModel::setBigBuffer,
 *             modifier = Modifier.settingsRow(ctx, ROW_BUFFER),
 *         )
 *         SettingsRow(ctx, ROW_DECODER) { SomeExistingSelfContainedSetting() }
 *         // A destructive action: last, and it asks first.
 *         SettingsValueRow(
 *             title = stringResource(R.string.settings2_playback_reset_queue),
 *             value = null,
 *             onClick = { showResetDialog = true },
 *             showChevron = false,
 *             modifier = Modifier.settingsRow(ctx, ROW_RESET_QUEUE),
 *         )
 *     }
 *
 *     if (showResetDialog) {
 *         SettingsConfirmDialog(
 *             title = stringResource(R.string.settings2_playback_reset_queue_title),
 *             text = stringResource(R.string.settings2_playback_reset_queue_text),
 *             confirmLabel = stringResource(R.string.settings2_playback_reset_queue_confirm),
 *             onConfirm = {
 *                 showResetDialog = false
 *                 ctx.playerViewModel.clearQueue()
 *                 ctx.showToast(context.getString(R.string.settings2_playback_queue_reset))
 *             },
 *             onDismiss = { showResetDialog = false },
 *         )
 *     }
 * }
 * ```
 *
 * (The example's `viewModel`, `gapless`, `clearQueue` … are made up; the shapes are real.)
 *
 * ## How highlight works
 * A search result or deep link opens `settings_page/{pageId}?highlight={rowId}`. The scaffold
 * waits for the row tagged with that id to be laid out, collapses the top bar, scrolls the row
 * to just under it and lights the row once (fade in, hold, fade out; nothing keeps animating).
 * It happens once per visit: it is not repeated after rotation or when coming back to the page.
 * A [SettingsAdvancedFold] whose `rowIds` contain the id starts expanded. A row that is not
 * composed (hidden by a condition) simply is not highlighted, so tag a wrapper that is always
 * there when a row can disappear, as the example does for the slider.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    onBackClick: () -> Unit,
    highlightRowId: String? = null,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState = settingsViewModel.uiState.collectAsStateWithLifecycle()
    val appContext = LocalContext.current.applicationContext
    val highlight = remember { SettingsHighlightState() }
    val cleanHighlightRowId = highlightRowId?.takeIf { it.isNotBlank() }
    val ctx = remember(page, navController, settingsViewModel, playerViewModel, cleanHighlightRowId) {
        SettingsPageContext(
            page = page,
            navController = navController,
            settingsViewModel = settingsViewModel,
            playerViewModel = playerViewModel,
            highlightRowId = cleanHighlightRowId,
            uiStateSource = uiState,
            appContext = appContext,
            highlight = highlight,
        )
    }

    SettingsScaffold(
        title = stringResource(page.titleRes),
        onBackClick = onBackClick,
        highlight = if (cleanHighlightRowId != null) highlight else null,
    ) {
        SettingsPageContent(ctx)
    }
}

/**
 * Everything a page needs from its surroundings. One instance per page visit; it is stable, so
 * passing it down never causes recomposition by itself.
 */
@Stable
class SettingsPageContext internal constructor(
    /** The page being shown. */
    val page: SettingsPage,
    val navController: NavController,
    /** The page's SettingsViewModel (scoped to this page's back stack entry). */
    val settingsViewModel: SettingsViewModel,
    /** The activity-wide player view model, for rows that act on the player or library. */
    val playerViewModel: PlayerViewModel,
    /** The row to scroll to and light up, or null. See [settingsRow]. */
    val highlightRowId: String?,
    private val uiStateSource: State<SettingsUiState>,
    private val appContext: Context,
    internal val highlight: SettingsHighlightState,
) {
    /**
     * The current settings. Snapshot-backed: a composable that reads `ctx.uiState.someField`
     * recomposes when the state changes, exactly like a `val uiState by collectAsState()`.
     */
    val uiState: SettingsUiState
        get() = uiStateSource.value

    /** Opens another settings page, optionally scrolling to and highlighting [highlightRowId]. */
    fun openPage(page: SettingsPage, highlightRowId: String? = null) {
        navController.openSettingsPage(page, highlightRowId)
    }

    /** [openPage] for a page id string (`SettingsPage.id`). Unknown ids do nothing. */
    fun openPage(pageId: String, highlight: String? = null) {
        navController.openSettingsPage(pageId, highlight)
    }

    /** Opens any other screen: `ctx.openRoute(Screen.Equalizer.route)`. */
    fun openRoute(route: String) {
        navController.navigateSafely(route)
    }

    /** Leaves the page. */
    fun back() {
        navController.popBackStack()
    }

    /** A short toast, as the old settings screens used for "done" messages. */
    fun showToast(message: String) {
        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
    }
}

/** The one place that maps a page to its content function. */
@Composable
private fun SettingsPageContent(ctx: SettingsPageContext) {
    when (ctx.page) {
        SettingsPage.LIBRARY -> LibrarySettingsPage(ctx)
        SettingsPage.PLAYBACK -> PlaybackSettingsPage(ctx)
        SettingsPage.AUDIO -> AudioSettingsPage(ctx)
        SettingsPage.APPEARANCE -> AppearanceSettingsPage(ctx)
        SettingsPage.APPEARANCE_PLAYER -> AppearancePlayerSettingsPage(ctx)
        SettingsPage.APPEARANCE_NAVBAR -> AppearanceNavBarSettingsPage(ctx)
        SettingsPage.APPEARANCE_SCREENSAVER -> AppearanceScreensaverSettingsPage(ctx)
        SettingsPage.LYRICS -> LyricsSettingsPage(ctx)
        SettingsPage.CONTROLS -> ControlsSettingsPage(ctx)
        SettingsPage.SERVICES -> ServicesSettingsPage(ctx)
        SettingsPage.DATA -> DataSettingsPage(ctx)
        SettingsPage.AI -> AiSettingsPage(ctx)
        SettingsPage.EXPERIMENTAL -> ExperimentalSettingsPage(ctx)
        SettingsPage.ABOUT -> AboutSettingsPage(ctx)
    }
}

/**
 * The frame shared by the Settings home and every page: collapsible top bar, one scrolling
 * Column, bottom space for the mini player, and the scroll-to-row highlight.
 *
 * @param highlight the page's highlight state when a row should be scrolled to, else null.
 */
@Composable
internal fun SettingsScaffold(
    title: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    highlight: SettingsHighlightState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    val isLongTitle = title.length > 13
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeightPx = with(density) { (64.dp + statusBarHeight).toPx() }
    val maxTopBarHeightPx = with(density) { (if (isLongTitle) 200.dp else 180.dp).toPx() }
    val topBarHeight = remember(maxTopBarHeightPx) { Animatable(maxTopBarHeightPx) }

    val nestedScrollConnection = remember(scrollState, topBarHeight, minTopBarHeightPx, maxTopBarHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0
                if (!isScrollingDown && scrollState.value > 0) {
                    return Offset.Zero
                }
                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight
                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }
                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    // Settle the bar fully open or fully closed when a scroll ends.
    LaunchedEffect(scrollState.isScrollInProgress, topBarHeight) {
        if (!scrollState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand = scrollState.value == 0
            val target = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != target) {
                topBarHeight.animateTo(target, spring(stiffness = Spring.StiffnessMedium))
            }
        }
    }

    if (highlight != null) {
        highlight.color = MaterialTheme.colorScheme.primary
        highlight.cornerRadiusPx = with(density) { 10.dp.toPx() }
        // Once per visit: survives rotation and coming back to the page.
        var highlightDone by rememberSaveable { mutableStateOf(false) }
        val rowTopMarginPx = with(density) { 16.dp.toPx() }
        LaunchedEffect(highlight, topBarHeight) {
            if (highlightDone) return@LaunchedEffect
            // Let the page slide in before anything moves.
            delay(TRANSITION_DURATION.toLong())
            val rowOffset = withTimeoutOrNull(2_500L) {
                snapshotFlow { highlight.rowOffsetPx() }.filterNotNull().first()
            }
            highlightDone = true
            if (rowOffset == null) return@LaunchedEffect
            val target = (rowOffset - rowTopMarginPx).roundToInt()
            if (target > 0) {
                topBarHeight.animateTo(minTopBarHeightPx, tween(durationMillis = 200))
                scrollState.animateScrollTo(target)
            }
            highlight.pulse.animateTo(1f, tween(durationMillis = 250))
            delay(1_100L)
            highlight.pulse.animateTo(0f, tween(durationMillis = 600))
        }
    }

    Box(
        modifier = modifier
            .nestedScroll(nestedScrollConnection)
            .fillMaxSize()
    ) {
        val topGapPx = with(density) { 8.dp.roundToPx() }
        val bottomSpace = MiniPlayerHeight +
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
        ) {
            // The space under the top bar. Its height is read during layout, so the bar
            // collapsing relayouts this spacer without recomposing the page.
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val height = topBarHeight.value.roundToInt() + topGapPx
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = height, maxHeight = height)
                        )
                        layout(placeable.width, height) { placeable.place(0, 0) }
                    }
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates -> highlight?.container = coordinates },
                content = content
            )
            Spacer(modifier = Modifier.height(bottomSpace))
        }

        SettingsTopBar(
            title = title,
            topBarHeight = topBarHeight,
            minHeightPx = minTopBarHeightPx,
            maxHeightPx = maxTopBarHeightPx,
            maxLines = if (isLongTitle) 2 else 1,
            onBackClick = onBackClick,
        )

        // Ignore touches while the screen is still sliding in.
        var isTransitioning by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            delay(TRANSITION_DURATION.toLong())
            isTransitioning = false
        }
        if (isTransitioning) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    }
            )
        }
    }
}

/** Reads the animated height here so only the bar recomposes while it collapses. */
@Composable
private fun SettingsTopBar(
    title: String,
    topBarHeight: Animatable<Float, AnimationVector1D>,
    minHeightPx: Float,
    maxHeightPx: Float,
    maxLines: Int,
    onBackClick: () -> Unit,
) {
    val heightPx = topBarHeight.value
    val range = (maxHeightPx - minHeightPx).coerceAtLeast(1f)
    val collapseFraction = 1f - ((heightPx - minHeightPx) / range).coerceIn(0f, 1f)
    CollapsibleCommonTopBar(
        title = title,
        collapseFraction = collapseFraction,
        headerHeight = with(LocalDensity.current) { heightPx.toDp() },
        onBackClick = onBackClick,
        maxLines = maxLines,
    )
}
