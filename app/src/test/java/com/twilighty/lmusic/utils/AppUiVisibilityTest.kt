package com.twilighty.lmusic.utils

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppUiVisibilityTest {

    @AfterEach
    fun restoreVisibility() {
        AppUiVisibility.setVisible(true)
    }

    @Test
    fun `awaitVisible returns at once while visible`() = runTest {
        AppUiVisibility.setVisible(true)
        var returned = false
        launch { AppUiVisibility.awaitVisible(); returned = true }
        runCurrent()
        assertThat(returned).isTrue()
    }

    @Test
    fun `awaitVisible suspends until a screen is visible again`() = runTest {
        AppUiVisibility.setVisible(false)
        var returned = false
        launch { AppUiVisibility.awaitVisible(); returned = true }
        runCurrent()
        assertThat(returned).isFalse()

        AppUiVisibility.setVisible(true)
        runCurrent()
        assertThat(returned).isTrue()
    }
}
