package com.twilighty.lmusic.presentation.components

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class SheetScrollTest {

    @Test
    fun `content that fits has nothing to scroll`() {
        assertThat(scrollRangeOverflows(0)).isFalse()
    }

    @Test
    fun `content taller than its space scrolls`() {
        assertThat(scrollRangeOverflows(1)).isTrue()
        assertThat(scrollRangeOverflows(480)).isTrue()
    }

    @Test
    fun `the not-measured-yet value does not count as overflow`() {
        assertThat(scrollRangeOverflows(Int.MAX_VALUE)).isFalse()
    }
}
