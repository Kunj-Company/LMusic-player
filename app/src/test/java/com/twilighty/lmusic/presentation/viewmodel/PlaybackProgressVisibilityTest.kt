package com.twilighty.lmusic.presentation.viewmodel

import android.content.Context
import android.os.PowerManager
import androidx.media3.session.MediaController
import com.google.android.gms.cast.framework.CastSession
import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.MainCoroutineExtension
import com.twilighty.lmusic.data.preferences.UserPreferencesRepository
import com.twilighty.lmusic.data.service.player.DualPlayerEngine
import com.twilighty.lmusic.utils.AppUiVisibility
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

/** The position ticker only feeds the UI, so it must not run while no screen is visible. */
@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainCoroutineExtension::class)
class PlaybackProgressVisibilityTest {

    private val userPreferencesRepository: UserPreferencesRepository = mockk(relaxed = true)
    private val castStateHolder: CastStateHolder = mockk(relaxed = true)
    private val appContext: Context = mockk(relaxed = true)
    private val powerManager: PowerManager = mockk(relaxed = true)
    private val controller: MediaController = mockk(relaxed = true)
    private var playerPositionMs = 5_000L

    init {
        every { appContext.getSystemService(Context.POWER_SERVICE) } returns powerManager
        every { powerManager.isInteractive } returns true
        every { castStateHolder.castSession } returns MutableStateFlow<CastSession?>(null)
        coEvery { userPreferencesRepository.getPlaybackQueueSnapshotOnce() } returns null
        every { controller.isPlaying } returns true
        every { controller.currentMediaItem } returns null
        every { controller.duration } returns 200_000L
        every { controller.currentPosition } answers { playerPositionMs }
    }

    private fun createHolder() = PlaybackStateHolder(
        dualPlayerEngine = mockk<DualPlayerEngine>(relaxed = true),
        userPreferencesRepository = userPreferencesRepository,
        castStateHolder = castStateHolder,
        queueStateHolder = mockk(relaxed = true),
        appContext = appContext
    )

    @AfterEach
    fun restoreVisibility() {
        AppUiVisibility.setVisible(true)
    }

    @Test
    fun `ticks follow the player while a screen is visible`() = runTest {
        val holder = createHolder()
        holder.initialize(backgroundScope)
        holder.setMediaController(controller)

        holder.startProgressUpdates()
        runCurrent()
        assertThat(holder.currentPosition.value).isEqualTo(5_000L)

        playerPositionMs = 6_000L
        advanceTimeBy(1_100L)
        assertThat(holder.currentPosition.value).isEqualTo(6_000L)
        holder.stopProgressUpdates()
    }

    @Test
    fun `ticks wait while no screen is visible and catch up at once when one returns`() = runTest {
        val holder = createHolder()
        holder.initialize(backgroundScope)
        holder.setMediaController(controller)
        AppUiVisibility.setVisible(false)

        holder.startProgressUpdates()
        advanceTimeBy(10_000L)
        assertThat(holder.currentPosition.value).isEqualTo(0L)

        playerPositionMs = 15_000L
        AppUiVisibility.setVisible(true)
        runCurrent()
        assertThat(holder.currentPosition.value).isEqualTo(15_000L)
        holder.stopProgressUpdates()
    }
}
