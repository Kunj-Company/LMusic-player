package com.twilighty.lmusic.presentation.screensaver

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.twilighty.lmusic.data.lofi.LofiController
import com.twilighty.lmusic.data.lofi.LofiSource
import com.twilighty.lmusic.data.screensaver.Bedside
import com.twilighty.lmusic.data.screensaver.ScreensaverMode
import com.twilighty.lmusic.data.sleep.SleepController
import com.twilighty.lmusic.data.sleep.SleepSource
import com.twilighty.lmusic.presentation.viewmodel.SleepTimerStateHolder
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Who owns the running sleep timer, so "+10" and "End" go to the right place. */
enum class BedsideOwner {
    NONE,

    /** The Sleep space (noise, lofi or calm mix with its slow fade). */
    SLEEP_SPACE,

    /** The lofi / noise service's own sleep timer (Lofi screen). */
    LOFI,

    /** The player's sleep timer (timer sheet). */
    PLAYER,
}

enum class BedsideSound { MUSIC, NOISE, LOFI, RADIO }

/** The sleep timer as the bedside clock sees it. */
data class BedsideTimer(
    /** Wall-clock end, or null when no timer is set (yet). */
    val endsAt: Long? = null,
    val owner: BedsideOwner = BedsideOwner.NONE,
    val sound: BedsideSound = BedsideSound.MUSIC,
    /** For noise, lofi and radio: whether it is playing. Null when the main player is the sound. */
    val lofiPlaying: Boolean? = null,
    /** Radio station name, when the sound is radio. */
    val stationName: String? = null,
)

data class BedsideUiState(
    val phase: Bedside.Phase = Bedside.Phase.WAITING,
    val timer: BedsideTimer = BedsideTimer(),
    val nowMs: Long = System.currentTimeMillis(),
    /** When the bedside clock first saw a running timer (start of the progress line). */
    val firstSeenAt: Long? = null,
)

/**
 * One view over the three sleep timers (Sleep space, lofi service, player) for the bedside clock.
 * It owns no timer: it only reads them and forwards "+10 min" and "End" to the owner.
 */
class BedsideController @Inject constructor(
    private val sleep: SleepController,
    private val lofi: LofiController,
    private val sleepTimer: SleepTimerStateHolder,
) {
    val timer: Flow<BedsideTimer> =
        combine(sleep.session, lofi.state, sleepTimer.sleepTimerEndTimeMillis) { session, lofiState, playerEndsAt ->
            val lofiEndsAt = lofiState.sleepTimerEndsAt
            val lofiSound = when (lofiState.source) {
                LofiSource.Noise -> BedsideSound.NOISE
                LofiSource.Generator -> BedsideSound.LOFI
                LofiSource.Radio -> BedsideSound.RADIO
                null -> null
            }
            val sound = when {
                session != null -> when (session.source) {
                    SleepSource.Noise -> BedsideSound.NOISE
                    SleepSource.Lofi -> BedsideSound.LOFI
                    SleepSource.Music -> BedsideSound.MUSIC
                }
                lofiEndsAt != null && lofiSound != null -> lofiSound
                else -> BedsideSound.MUSIC
            }
            BedsideTimer(
                endsAt = if (session != null) session.endsAt else listOfNotNull(lofiEndsAt, playerEndsAt).maxOrNull(),
                owner = when {
                    session != null -> BedsideOwner.SLEEP_SPACE
                    lofiEndsAt != null -> BedsideOwner.LOFI
                    playerEndsAt != null -> BedsideOwner.PLAYER
                    else -> BedsideOwner.NONE
                },
                sound = sound,
                lofiPlaying = if (sound != BedsideSound.MUSIC) lofiState.isPlaying else null,
                stationName = if (sound == BedsideSound.RADIO) lofiState.station?.name else null,
            )
        }.distinctUntilChanged()

    /** Adds 10 minutes to what is left. */
    fun extend(timer: BedsideTimer) {
        val endsAt = timer.endsAt ?: return
        val now = System.currentTimeMillis()
        when (timer.owner) {
            BedsideOwner.SLEEP_SPACE -> sleep.extend(Bedside.EXTEND_MINUTES, endsAt)
            BedsideOwner.LOFI -> lofi.setSleepTimer(Bedside.extendedMinutes(endsAt, now))
            BedsideOwner.PLAYER -> sleepTimer.setSleepTimer(Bedside.extendedMinutes(endsAt, now))
            BedsideOwner.NONE -> Unit
        }
    }

    /** Stops the sound and the timer now. [pauseMusic] pauses the main player. */
    fun endNow(timer: BedsideTimer, pauseMusic: () -> Unit) {
        when (timer.owner) {
            BedsideOwner.SLEEP_SPACE -> sleep.stop()
            BedsideOwner.LOFI -> {
                lofi.setSleepTimer(null)
                lofi.stopWithFade(END_FADE_MS)
            }
            BedsideOwner.PLAYER -> {
                sleepTimer.cancelSleepTimer(suppressDefaultToast = true)
                pauseMusic()
            }
            BedsideOwner.NONE -> Unit
        }
    }

    /** Play / pause for noise, lofi and radio. The main player is handled by the media session. */
    fun toggleLofi() = lofi.togglePlayPause()

    private companion object {
        const val END_FADE_MS = 2_000L
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BedsideEntryPoint {
    fun sleepController(): SleepController
}

/** Opens the bedside clock (the sleep variant of [ScreensaverActivity]). */
object BedsideClock {

    /** Opens it now. Call from a screen the user is looking at. */
    fun open(context: Context) {
        runCatching {
            val intent = Intent(context, ScreensaverActivity::class.java)
                .putExtra(ScreensaverMode.EXTRA, ScreensaverMode.BEDSIDE.extraValue)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (context.findComponentActivity() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /**
     * A sleep timer was just started from this screen: opens the bedside clock when
     * "Bedside clock when sleep starts" is on and the screen is still in front.
     * Does nothing without a visible activity, so it never opens from the background.
     */
    fun openIfEnabled(context: Context) {
        val activity = context.findComponentActivity() ?: return
        activity.lifecycleScope.launch {
            val settingOn = runCatching {
                EntryPointAccessors
                    .fromApplication(activity.applicationContext, BedsideEntryPoint::class.java)
                    .sleepController()
                    .bedsideClockEnabled()
            }.getOrDefault(false)
            val foreground = activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (Bedside.shouldOpen(settingOn, foreground, alreadyOpen = ScreensaverState.bedside)) open(activity)
        }
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
