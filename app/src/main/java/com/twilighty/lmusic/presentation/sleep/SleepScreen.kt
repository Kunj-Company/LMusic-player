package com.twilighty.lmusic.presentation.sleep

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.model.Song
import com.twilighty.lmusic.data.sleep.SleepSession
import com.twilighty.lmusic.data.sleep.SleepSource
import com.twilighty.lmusic.presentation.noise.NoiseSection
import com.twilighty.lmusic.presentation.screensaver.BedsideClock
import com.twilighty.lmusic.presentation.yuyu.Yuyu
import com.twilighty.lmusic.presentation.yuyu.YuyuButton
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonSize
import com.twilighty.lmusic.presentation.yuyu.YuyuButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuCallout
import com.twilighty.lmusic.presentation.yuyu.YuyuCard
import com.twilighty.lmusic.presentation.yuyu.YuyuChip
import com.twilighty.lmusic.presentation.yuyu.YuyuDialog
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButton
import com.twilighty.lmusic.presentation.yuyu.YuyuIconButtonStyle
import com.twilighty.lmusic.presentation.yuyu.YuyuOverline
import com.twilighty.lmusic.presentation.yuyu.YuyuSegmented
import com.twilighty.lmusic.presentation.yuyu.YuyuSettingRow
import com.twilighty.lmusic.presentation.yuyu.YuyuSwitch
import com.twilighty.lmusic.presentation.yuyu.YuyuTopBar
import com.twilighty.lmusic.presentation.yuyu.YuyuType
import kotlinx.coroutines.delay

private val TIMER_CHOICES = listOf(15, 30, 45, 60, 90)
private val FADE_CHOICES = listOf(5, 10, 15, 20)
private const val START_WAIT_MS = 30_000L

/**
 * The Sleep space: noise, lofi or a calm mix with a sleep timer whose volume lowers slowly over
 * the last minutes. Starting it opens the bedside clock (a dim clock with the time left) when
 * "Bedside clock when sleep starts" is on; "Dim" opens it again. Playback carries on with the
 * screen off. [onPlaySongs] plays a list through the main player (calm mix).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepScreen(
    onBack: () -> Unit,
    onPlaySongs: (List<Song>) -> Unit,
    bottomInset: Dp = 0.dp,
    viewModel: SleepViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()
    var customOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh the countdown only while this screen shows a running timer (not while the bedside
    // clock or another app covers it).
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val endsAt = session?.endsAt
    LaunchedEffect(endsAt, lifecycleOwner) {
        if (endsAt == null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    // Start was tapped: open the bedside clock once the timer is really set (the calm mix and the
    // lofi service take a moment). It checks the setting and that this screen is still in front.
    var openBedsideWhenSet by remember { mutableStateOf(false) }
    LaunchedEffect(openBedsideWhenSet, endsAt != null) {
        if (!openBedsideWhenSet) return@LaunchedEffect
        if (endsAt != null) {
            openBedsideWhenSet = false
            BedsideClock.openIfEnabled(context)
        } else {
            // The start failed or was stopped before a timer was set: forget the request.
            delay(START_WAIT_MS)
            openBedsideWhenSet = false
        }
    }

    Box(Modifier.fillMaxSize().background(Yuyu.canvas)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = bottomInset + 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "top") {
                YuyuTopBar(
                    title = "Sleep",
                    kicker = if (session != null) "Winding down" else "Drift off slowly",
                    navigationIcon = {
                        YuyuIconButton(imageVector = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = onBack)
                    },
                )
            }
            notice?.let { text ->
                item(key = "notice") {
                    YuyuCallout(
                        boldText = "Heads up.",
                        text = text,
                        actionLabel = "OK",
                        onAction = viewModel::dismissNotice,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
            val running = session
            if (running != null) {
                item(key = "running") {
                    RunningCard(
                        session = running,
                        now = now,
                        fadeMinutes = settings.fadeMinutes,
                        preparing = preparing,
                        onDim = { BedsideClock.open(context) },
                        onExtend = { viewModel.extend(10) },
                        onStop = viewModel::stop,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                item(key = "setup") {
                    YuyuCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        YuyuOverline("Sound")
                        Spacer(Modifier.height(10.dp))
                        YuyuSegmented(
                            options = SleepSource.entries.map { it.label },
                            selectedIndex = settings.source.ordinal,
                            onSelect = { viewModel.setSource(SleepSource.entries[it]) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(settings.source.blurb, style = YuyuType.caption, color = Yuyu.textMuted)
                        Spacer(Modifier.height(16.dp))
                        YuyuOverline("Sleep timer")
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TIMER_CHOICES.forEach { m ->
                                YuyuChip(text = "$m min", selected = settings.minutes == m, onClick = { viewModel.setMinutes(m) })
                            }
                            val custom = settings.minutes !in TIMER_CHOICES
                            YuyuChip(text = if (custom) "${settings.minutes} min" else "Custom", selected = custom, onClick = { customOpen = true })
                        }
                        Spacer(Modifier.height(16.dp))
                        YuyuOverline("Lower the volume over the last")
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FADE_CHOICES.forEach { m ->
                                YuyuChip(text = "$m min", selected = settings.fadeMinutes == m, onClick = { viewModel.setFadeMinutes(m) })
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        YuyuButton(
                            text = "Start",
                            onClick = {
                                openBedsideWhenSet = true
                                viewModel.start(onPlaySongs)
                            },
                            style = YuyuButtonStyle.Accent,
                            size = YuyuButtonSize.Large,
                            icon = rememberVectorPainter(Icons.Rounded.PlayArrow),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            if (settings.source == SleepSource.Noise) {
                item(key = "noise") {
                    NoiseSection(showPlayButton = false, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            item(key = "bedside") {
                YuyuCard(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    YuyuSettingRow(
                        title = stringResource(R.string.bedside_setting_title),
                        subtitle = stringResource(R.string.bedside_setting_summary),
                        trailing = {
                            YuyuSwitch(checked = settings.bedsideClock, onCheckedChange = viewModel::setBedsideClock)
                        },
                        onClick = { viewModel.setBedsideClock(!settings.bedsideClock) },
                    )
                }
            }
            item(key = "tip") {
                Text(
                    stringResource(R.string.bedside_sleep_tip),
                    style = YuyuType.caption,
                    color = Yuyu.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                )
            }
        }
    }

    if (customOpen) {
        CustomTimerDialog(
            initial = settings.minutes,
            onDismiss = { customOpen = false },
            onSave = { viewModel.setMinutes(it); customOpen = false },
        )
    }
}

private fun remainingText(endsAt: Long?, now: Long): String {
    if (endsAt == null) return "Starting…"
    val ms = (endsAt - now).coerceAtLeast(0L)
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun RunningCard(
    session: SleepSession,
    now: Long,
    fadeMinutes: Int,
    preparing: Boolean,
    onDim: () -> Unit,
    onExtend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val endsAt = session.endsAt
    val fading = endsAt != null && endsAt - now <= fadeMinutes * 60_000L
    YuyuCard(modifier = modifier.fillMaxWidth()) {
        YuyuOverline(session.source.label)
        Spacer(Modifier.height(6.dp))
        val clock = if (preparing) "Finding calm songs…" else remainingText(endsAt, now)
        Text(
            clock,
            style = YuyuType.display(if (clock.length > 7) 32.sp else 56.sp).copy(fontFeatureSettings = "tnum"),
            color = Yuyu.text,
            maxLines = 1,
            modifier = Modifier.semantics { contentDescription = "$clock left" }
        )
        Text(
            when {
                endsAt == null -> "Setting the timer"
                fading -> "Getting quieter…"
                else -> "Then the volume lowers over $fadeMinutes min"
            },
            style = YuyuType.meta,
            color = Yuyu.textMuted
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            YuyuButton(
                text = "Dim",
                onClick = onDim,
                style = YuyuButtonStyle.Primary,
                icon = rememberVectorPainter(Icons.Rounded.Bedtime),
                modifier = Modifier.weight(1f)
            )
            YuyuButton(text = "+10 min", onClick = onExtend, style = YuyuButtonStyle.Secondary, enabled = endsAt != null)
            YuyuIconButton(
                imageVector = Icons.Rounded.Close, contentDescription = "Stop", onClick = onStop,
                style = YuyuIconButtonStyle.Outline, size = 44.dp
            )
        }
    }
}

@Composable
private fun CustomTimerDialog(initial: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var minutes by remember { mutableFloatStateOf(initial.toFloat().coerceIn(5f, 180f)) }
    YuyuDialog(
        onDismissRequest = onDismiss,
        title = "Sleep timer",
        actions = {
            YuyuButton(text = "Cancel", onClick = onDismiss, style = YuyuButtonStyle.Quiet)
            YuyuButton(text = "Save", onClick = { onSave(minutes.toInt()) })
        }
    ) {
        Text("${minutes.toInt()} min", style = YuyuType.h2, color = Yuyu.text)
        Slider(
            value = minutes,
            onValueChange = { minutes = it },
            valueRange = 5f..180f,
            steps = 34,
            colors = SliderDefaults.colors(
                thumbColor = Yuyu.ink,
                activeTrackColor = Yuyu.ink,
                inactiveTrackColor = Yuyu.emphasis,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            )
        )
    }
}
