package com.twilighty.lmusic.presentation.screensaver

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.twilighty.lmusic.R
import com.twilighty.lmusic.data.screensaver.Bedside
import com.twilighty.lmusic.data.screensaver.BedsideRemaining
import com.twilighty.lmusic.data.screensaver.BurnIn
import com.twilighty.lmusic.data.screensaver.DriftOffset
import com.twilighty.lmusic.ui.theme.YuyuBody
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

// Bedside palette: pure black canvas, warm red-shifted text only (kinder to dark-adapted eyes).
// Every other pixel stays off, so an OLED panel lights only the text.
private val Black = Color(0xFF000000)
private val ClockEmber = Color(0xFFB4492C)
private val TextEmber = Color(0xFF8A3A26)
private val DimEmber = Color(0xFF5E2A1D)
private val TrackEmber = Color(0xFF24100B)

/**
 * The bedside clock shown while a sleep timer runs: a large dim clock, the time left, the current
 * song and three quiet controls. State comes from [ScreensaverActivity], which redraws it once a
 * minute; the only motion here is the burn-in shift and the controls fading after a tap.
 *
 * Tapping anywhere wakes the controls for a few seconds. While they rest, a tap on a control only
 * wakes them, so nothing is pressed by accident in the dark.
 */
@Composable
fun BedsideRoot(
    ui: BedsideUiState,
    nowPlaying: ScreensaverNowPlaying?,
    shiftIntervalSec: Int,
    showBatteryHint: Boolean,
    onPlayPause: () -> Unit,
    onExtend: () -> Unit,
    onEndNow: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val reduceMotion = remember { animationsOff(context) }

    // Burn-in protection: the same slow pixel shift as the standby screen.
    var drift by remember { mutableStateOf(DriftOffset(0f, 0f)) }
    val random = remember { Random(System.nanoTime()) }
    LaunchedEffect(shiftIntervalSec) {
        while (true) {
            delay(shiftIntervalSec.coerceAtLeast(10) * 1_000L)
            drift = BurnIn.nextDrift(drift, random)
        }
    }
    val driftSpec = if (reduceMotion) snap<Float>() else tween<Float>(durationMillis = 4_000)
    val dx by animateFloatAsState(drift.x, driftSpec, label = "bedsideDriftX")
    val dy by animateFloatAsState(drift.y, driftSpec, label = "bedsideDriftY")

    // Controls: awake when opened and after each tap, then back to near-invisible.
    var wakeCount by remember { mutableIntStateOf(0) }
    var awake by remember { mutableStateOf(true) }
    LaunchedEffect(wakeCount) {
        awake = true
        delay(Bedside.CONTROLS_AWAKE_MS)
        awake = false
    }
    val wake: () -> Unit = { wakeCount += 1 }
    val controlsAlpha by animateFloatAsState(
        targetValue = if (awake) 1f else Bedside.CONTROLS_RESTING_ALPHA,
        animationSpec = if (reduceMotion) snap() else tween(if (awake) 200 else 900),
        label = "bedsideControls",
    )
    /** A control press counts only while the controls are awake; otherwise it just wakes them. */
    fun guarded(action: () -> Unit): () -> Unit = {
        if (awake) action()
        wake()
    }

    BackHandler { onExit() }

    val ended = ui.phase == Bedside.Phase.ENDED
    val is24h = remember { android.text.format.DateFormat.is24HourFormat(context) }
    val timeText = remember(ui.nowMs / 60_000L, is24h) {
        SimpleDateFormat(if (is24h) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(ui.nowMs))
    }
    val countdown = countdownText(ui)
    val fraction = if (ended) 0f else Bedside.remainingFraction(ui.firstSeenAt, ui.timer.endsAt, ui.nowMs)
    val playing = ui.timer.lofiPlaying ?: (nowPlaying?.isPlaying == true)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.bedside_clock_description),
                // After the timer has ended a tap means the user is up: leave.
                onClick = { if (ended) onExit() else wake() },
            )
    ) {
        val landscape = maxWidth > maxHeight
        val density = LocalDensity.current
        // Sized from the screen (not the font scale) so the time always fits on one line.
        val clockDp: Dp = if (landscape) (maxHeight * 0.44f).coerceAtMost(132.dp) else (maxWidth * 0.27f).coerceAtMost(120.dp)
        val clockSp = with(density) { clockDp.toSp() }
        val shift = Modifier.graphicsLayer {
            translationX = dx * this.density
            translationY = dy * this.density
        }

        val clock: @Composable (Alignment.Horizontal) -> Unit = { align ->
            Column(horizontalAlignment = align) {
                Text(
                    text = timeText,
                    style = TextStyle(
                        fontFamily = ThinDisplay,
                        fontWeight = FontWeight.ExtraLight,
                        fontSize = clockSp,
                        lineHeight = clockSp,
                        letterSpacing = (-0.02).em,
                    ),
                    color = ClockEmber,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = countdown,
                    style = TextStyle(fontFamily = YuyuBody, fontWeight = FontWeight.Normal, fontSize = 18.sp),
                    color = TextEmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                // Thin line that shortens as the timer runs down.
                Box(Modifier.width(168.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(TrackEmber)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(DimEmber))
                }
            }
        }
        val song: @Composable (Alignment.Horizontal) -> Unit = { align ->
            Column(
                modifier = Modifier.widthIn(max = 320.dp),
                horizontalAlignment = align,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val (title, subtitle) = soundLines(ui.timer, nowPlaying, playing)
                val textAlign = if (align == Alignment.CenterHorizontally) TextAlign.Center else TextAlign.Start
                Text(
                    title,
                    style = TextStyle(fontFamily = YuyuBody, fontWeight = FontWeight.Medium, fontSize = 15.sp),
                    color = TextEmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = textAlign,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = TextStyle(fontFamily = YuyuBody, fontWeight = FontWeight.Normal, fontSize = 13.sp),
                        color = DimEmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = textAlign,
                    )
                }
                if (showBatteryHint && !ended) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.bedside_battery_hint),
                        style = TextStyle(fontFamily = YuyuBody, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
                        color = DimEmber,
                        textAlign = textAlign,
                    )
                }
            }
        }
        val controls: @Composable () -> Unit = {
            if (!ended) {
                Row(
                    modifier = Modifier.graphicsLayer { alpha = controlsAlpha },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    BedsideButton(
                        description = stringResource(if (playing) R.string.bedside_pause else R.string.bedside_play),
                        onClick = guarded(onPlayPause),
                    ) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = TextEmber,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    BedsideButton(
                        description = stringResource(R.string.bedside_add_ten_description),
                        onClick = guarded(onExtend),
                    ) {
                        Text(
                            stringResource(R.string.bedside_add_ten),
                            style = TextStyle(fontFamily = YuyuBody, fontWeight = FontWeight.Medium, fontSize = 20.sp),
                            color = TextEmber,
                            maxLines = 1,
                        )
                    }
                    BedsideButton(
                        description = stringResource(R.string.bedside_end_now_description),
                        onClick = guarded(onEndNow),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = TextEmber, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }

        if (landscape) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 28.dp).then(shift),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(40.dp),
            ) {
                Box(Modifier.weight(1.2f), contentAlignment = Alignment.CenterStart) { clock(Alignment.Start) }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    song(Alignment.Start)
                    controls()
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 48.dp).then(shift),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(1f))
                clock(Alignment.CenterHorizontally)
                Spacer(Modifier.height(36.dp))
                song(Alignment.CenterHorizontally)
                Spacer(Modifier.weight(1f))
                controls()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun countdownText(ui: BedsideUiState): String {
    if (ui.phase == Bedside.Phase.ENDED) return stringResource(R.string.bedside_ended)
    val subject = stringResource(
        when (ui.timer.sound) {
            BedsideSound.NOISE -> R.string.bedside_sound_noise
            BedsideSound.LOFI -> R.string.bedside_sound_lofi
            BedsideSound.MUSIC, BedsideSound.RADIO -> R.string.bedside_sound_music
        }
    )
    return when (val left = Bedside.remaining(ui.timer.endsAt, ui.nowMs)) {
        BedsideRemaining.Starting -> stringResource(R.string.bedside_starting)
        BedsideRemaining.LessThanMinute -> stringResource(R.string.bedside_stops_soon, subject)
        is BedsideRemaining.Minutes -> stringResource(R.string.bedside_stops_in_minutes, subject, left.minutes)
        is BedsideRemaining.HoursMinutes ->
            if (left.minutes == 0) stringResource(R.string.bedside_stops_in_hours, subject, left.hours)
            else stringResource(R.string.bedside_stops_in_hours_minutes, subject, left.hours, left.minutes)
        BedsideRemaining.Ended -> stringResource(R.string.bedside_ended)
    }
}

/** Title and second line for what is playing. */
@Composable
private fun soundLines(timer: BedsideTimer, nowPlaying: ScreensaverNowPlaying?, playing: Boolean): Pair<String, String> {
    val paused = stringResource(R.string.bedside_paused)
    return when (timer.sound) {
        BedsideSound.NOISE -> stringResource(R.string.bedside_sound_noise) to (if (playing) "" else paused)
        BedsideSound.LOFI -> stringResource(R.string.bedside_sound_lofi) to (if (playing) "" else paused)
        BedsideSound.RADIO ->
            (timer.stationName ?: stringResource(R.string.bedside_sound_radio)) to (if (playing) "" else paused)
        BedsideSound.MUSIC ->
            if (nowPlaying == null) stringResource(R.string.bedside_nothing_playing) to ""
            else nowPlaying.title to (if (playing) nowPlaying.artist else paused)
    }
}

/** A large, quiet touch target: a thin ring, no fill. */
@Composable
private fun BedsideButton(description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .border(1.dp, DimEmber, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
